package com.novaai.app.data

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.novaai.app.core.DeviceCommands
import com.novaai.app.core.DeviceFeature
import com.novaai.app.core.NotificationFilter
import com.novaai.app.core.ScreenText

/**
 * Ringkasan notifikasi pintar — HANYA berjalan bila Nanda mengaktifkan sendiri
 * "Akses notifikasi" untuk Jovi Mate di Pengaturan sistem. Penyaringan lokal,
 * OTP tidak disimpan, tidak ada yang dikirim ke cloud dari sini.
 */
class SmartNotificationService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn?.notification ?: return
        if (sbn.packageName == packageName) return
        val extras = n.extras
        val title = extras?.getCharSequence("android.title")?.toString().orEmpty()
        val text = (extras?.getCharSequence("android.bigText")
            ?: extras?.getCharSequence("android.text"))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        val appLabel = try {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (e: Exception) { sbn.packageName }
        val summary = NotificationFilter.classify(appLabel, title, text, sbn.postTime) ?: return
        val appPrefs = AppPrefs(applicationContext)
        if (!appPrefs.capabilityEnabled("notifikasi_ringkas")) return
        appPrefs.addNotifSummary(summary)
        // Simpan juga ke database lokal (thread terpisah, jangan blokir listener).
        val ctx = applicationContext
        Thread {
            try {
                NovaDatabase.get(ctx).dao().insertNotification(
                    NotificationEntity(
                        app = summary.app,
                        title = summary.title,
                        text = summary.text,
                        category = summary.category.name,
                        atMillis = summary.atMillis,
                    )
                )
            } catch (e: Exception) { /* database sibuk/gagal: ringkasan prefs tetap ada */ }
        }.start()
    }
}

/**
 * Baca layar — HANYA saat Nanda menekan tombol "Baca Layar Ini" di overlay.
 * onAccessibilityEvent sengaja kosong: tidak membaca/menyimpan diam-diam.
 * Teks hasil ditampilkan dulu ke Nanda; kirim ke provider hanya setelah persetujuan.
 */
class ScreenContextService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* sengaja kosong */ }
    override fun onInterrupt() {}
    override fun onServiceConnected() { instance = this }
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }

    fun captureScreenText(): String {
        val root = rootInActiveWindow ?: return ""
        val lines = mutableListOf<String>()
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 40 || lines.size > 400) return
            node.text?.toString()?.let { if (it.isNotBlank()) lines.add(it) }
            node.contentDescription?.toString()?.let { if (it.isNotBlank()) lines.add(it) }
            for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1)
        }
        walk(root, 0)
        return ScreenText.clean(lines)
    }

    /**
     * Ambil teks layar lalu simpan lokal: ke database (ScreenScanEntity) dan
     * ke prefs sebagai teks layar terakhir. Mengembalikan teksnya (bisa kosong).
     * Penyimpanan database di thread terpisah agar tidak memblokir pemanggil.
     */
    fun captureAndStore(source: String = "layar"): String {
        val text = captureScreenText()
        if (text.isBlank()) return text
        val now = System.currentTimeMillis()
        val ctx = applicationContext
        AppPrefs(ctx).saveLastScreenText(text, now)
        Thread {
            try {
                NovaDatabase.get(ctx).dao().insertScreenScan(
                    ScreenScanEntity(text = text, source = source, atMillis = now)
                )
            } catch (e: Exception) { /* teks terakhir di prefs tetap tersimpan */ }
        }.start()
        return text
    }

    companion object {
        @Volatile var instance: ScreenContextService? = null
        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val mine = ComponentName(context, ScreenContextService::class.java).flattenToString()
            return flat.split(':').any { it.equals(mine, ignoreCase = true) }
        }
    }
}

object PermissionChecks {
    fun notificationAccessEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val mine = ComponentName(context, SmartNotificationService::class.java).flattenToString()
        return flat.split(':').any { it.equals(mine, ignoreCase = true) }
    }
    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)
}

object DeviceControl {
    private var torchOn = false
    fun run(context: Context, feature: DeviceFeature): String {
        return try {
            when (feature) {
                DeviceFeature.SENTER_NYALA, DeviceFeature.SENTER_MATI -> {
                    val cm = context.getSystemService(CameraManager::class.java)
                    val camId = cm.cameraIdList.firstOrNull {
                        cm.getCameraCharacteristics(it)
                            .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                    } ?: return "HP ini tidak melaporkan lampu flash yang bisa dikontrol."
                    torchOn = feature == DeviceFeature.SENTER_NYALA
                    cm.setTorchMode(camId, torchOn)
                    if (torchOn) "Senter menyala. Bilang \"matikan senter\" untuk mematikan." else "Senter mati."
                }
                DeviceFeature.WIFI -> {
                    context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "Pengaturan Wi-Fi dibuka. Android tidak mengizinkan aplikasi menyalakan Wi-Fi langsung."
                }
                DeviceFeature.BLUETOOTH -> {
                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "Pengaturan Bluetooth dibuka."
                }
                DeviceFeature.ALARM -> {
                    val i = Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (i.resolveActivity(context.packageManager) != null) {
                        context.startActivity(i); "Alarm dibuka."
                    } else "Aplikasi alarm tidak ditemukan. Pakai \"ingatkan jam HH:MM …\" untuk pengingat Jovi Mate."
                }
            }
        } catch (e: Exception) {
            "${DeviceCommands.label(feature)} belum berhasil. Coba lagi ya."
        }
    }
}
