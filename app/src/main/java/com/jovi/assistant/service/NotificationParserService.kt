package com.jovi.assistant.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.jovi.assistant.data.model.NotificationCategory
import com.jovi.assistant.data.model.SmartNotificationItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

class NotificationParserService : NotificationListenerService() {
    companion object {
        private val mutableItems = MutableStateFlow<List<SmartNotificationItem>>(emptyList())
        val smartNotifications: StateFlow<List<SmartNotificationItem>> = mutableItems.asStateFlow()
        private val connected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = connected.asStateFlow()
        private val codeRegex = Regex("\\b(\\d{4,8})\\b")

        fun isPermissionGranted(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            return enabled.contains(
                ComponentName(context, NotificationParserService::class.java).flattenToString()
            )
        }

        fun dismissItem(id: String) {
            mutableItems.update { it.filterNot { item -> item.id == id } }
        }

        fun clearAll() { mutableItems.value = emptyList() }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected.value = true
        activeNotifications?.forEach(::parseNotification)
    }

    override fun onListenerDisconnected() {
        connected.value = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        parseNotification(sbn)
    }

    private fun parseNotification(sbn: StatusBarNotification) {
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val text = "$title $body"
        val normalized = text.lowercase(Locale.ROOT)
        val otp = if (listOf("otp", "kode verifikasi", "verification code").any(normalized::contains)) {
            codeRegex.find(text)?.value
        } else null
        val category = when {
            otp != null -> NotificationCategory.OTP
            listOf("paket", "kurir", "resi", "dikirim").any(normalized::contains) -> NotificationCategory.DELIVERY
            listOf("tagihan", "jatuh tempo", "pembayaran").any(normalized::contains) -> NotificationCategory.BILL
            listOf("flight", "penerbangan", "boarding", "tiket").any(normalized::contains) -> NotificationCategory.TRAVEL
            listOf("pengingat", "jadwal", "rapat").any(normalized::contains) -> NotificationCategory.REMINDER
            else -> return
        }
        val label = runCatching {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(sbn.packageName)

        val item = SmartNotificationItem(
            id = sbn.key,
            packageName = sbn.packageName,
            appName = label,
            category = category,
            title = title.ifBlank { label },
            summary = body.take(180),
            otpCode = otp,
            timestamp = sbn.postTime
        )
        mutableItems.update { current ->
            (listOf(item) + current.filterNot { it.id == item.id }).take(20)
        }
    }
}
