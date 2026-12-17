package com.novaai.app.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.novaai.app.core.SmartScene
import com.novaai.app.core.WeatherLogic
import com.novaai.app.ui.MainActivity
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

object ReminderScheduler {
    const val CHANNEL_ID = "nova_reminders"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Pengingat Jovi Mate", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Pengingat lokal yang kamu buat di Jovi Mate" }
            )
        }
    }

    /** Jadwalkan pengingat lokal. Mengembalikan waktu target (epoch ms). */
    fun scheduleInMinutes(context: Context, minutes: Int, text: String): Long {
        val at = System.currentTimeMillis() + minutes * 60_000L
        scheduleAt(context, at, text)
        return at
    }

    fun scheduleAtTime(context: Context, hour: Int, minute: Int, text: String): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        scheduleAt(context, cal.timeInMillis, text)
        return cal.timeInMillis
    }

    private fun scheduleAt(context: Context, atMillis: Long, text: String) {
        ensureChannel(context)
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("text", text)
            putExtra("id", (atMillis % Int.MAX_VALUE).toInt())
        }
        val pi = PendingIntent.getBroadcast(
            context, (atMillis % Int.MAX_VALUE).toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val am = context.getSystemService(AlarmManager::class.java)
        // Inexact agar tidak butuh izin exact-alarm khusus; cukup untuk pengingat pribadi.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderScheduler.ensureChannel(context)
        val text = intent.getStringExtra("text") ?: "Pengingat"
        val id = intent.getIntExtra("id", 1001)
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Pengingat Jovi Mate")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, notif)
    }
}

object AppLauncher {
    private val aliases = mapOf(
        "wa" to "whatsapp", "whatsapp" to "whatsapp", "tele" to "telegram", "telegram" to "telegram",
        "ig" to "instagram", "instagram" to "instagram", "fb" to "facebook", "facebook" to "facebook",
        "yt" to "youtube", "youtube" to "youtube", "tiktok" to "tiktok", "chrome" to "chrome",
        "gmail" to "gmail", "maps" to "maps", "peta" to "maps", "kamera" to "camera", "camera" to "camera",
        "pengaturan" to "settings", "settings" to "settings", "galeri" to "gallery", "gallery" to "gallery",
        "spotify" to "spotify", "threads" to "threads", "shopee" to "shopee", "gopay" to "gopay",
    )

    /** Cari aplikasi terpasang berdasarkan nama label; kembalikan nama yang dibuka atau null. */
    fun openByName(context: Context, rawName: String): String? {
        val query = aliases[rawName.trim().lowercase()] ?: rawName.trim().lowercase()
        if (query == "settings") {
            context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Pengaturan"
        }
        if (query == "camera") {
            val i = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (i.resolveActivity(context.packageManager) != null) { context.startActivity(i); return "Kamera" }
        }
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val match = apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == query }
            ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(query) }
            ?: apps.firstOrNull { it.activityInfo.packageName.lowercase().contains(query.replace(" ", "")) }
            ?: return null
        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName) ?: return null
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return match.loadLabel(pm).toString()
    }
}

object PdfText {
    /** Ekstraksi teks PDF sederhana (string Tj/TJ tak terkompresi & FlateDecode dasar). Bukan parser PDF penuh. */
    fun extract(bytes: ByteArray): String {
        val raw = String(bytes, Charsets.ISO_8859_1)
        val out = StringBuilder()
        // String literal dalam operator Tj dan array TJ
        val literal = Regex("""\((?:\\.|[^()\\])*\)\s*Tj""")
        literal.findAll(raw).forEach { m ->
            out.append(unescape(m.value.substring(1, m.value.lastIndexOf(')')))).append(' ')
        }
        if (out.isBlank()) {
            // Coba inflate stream FlateDecode lalu cari lagi
            val streamRegex = Regex("""stream\r?\n""")
            for (m in streamRegex.findAll(raw)) {
                val start = m.range.last + 1
                val end = raw.indexOf("endstream", start)
                if (end <= start) continue
                val chunk = bytes.copyOfRange(start, end)
                try {
                    val inflated = java.util.zip.InflaterInputStream(java.io.ByteArrayInputStream(chunk)).readBytes()
                    val text = String(inflated, Charsets.ISO_8859_1)
                    literal.findAll(text).forEach { mm ->
                        out.append(unescape(mm.value.substring(1, mm.value.lastIndexOf(')')))).append(' ')
                    }
                    Regex("""\((?:\\.|[^()\\])*\)""").findAll(text).forEach { mm ->
                        val inner = unescape(mm.value.substring(1, mm.value.length - 1))
                        if (inner.length > 2 && inner.any { it.isLetter() }) out.append(inner).append(' ')
                    }
                } catch (e: Exception) { /* stream bukan flate, lewati */ }
            }
        }
        return out.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun unescape(s: String): String = s
        .replace("\\(", "(").replace("\\)", ")").replace("\\\\", "\\")
        .replace("\\n", " ").replace("\\r", " ")
}


/** Cuaca Open-Meteo: tanpa API key, hanya nama kota yang diisi user (tanpa lokasi). */
object WeatherClient {
    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 12_000; conn.readTimeout = 12_000
        conn.setRequestProperty("Accept", "application/json")
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) throw IllegalStateException("Layanan cuaca HTTP $code")
        return body
    }

    fun fetch(city: String): String {
        val geo = WeatherLogic.parseGeocode(get(WeatherLogic.geocodeUrl(city)))
            ?: throw IllegalStateException("Kota \"$city\" tidak ditemukan. Coba nama kota lain.")
        return WeatherLogic.parseForecast(geo.first, get(WeatherLogic.forecastUrl(geo.second, geo.third)))
            ?: throw IllegalStateException("Data cuaca kosong untuk ${geo.first}.")
    }
}

object DailyReportScheduler {
    /** Laporan harian lokal via AlarmManager (inexact, dijadwal ulang tiap bunyi). */
    fun schedule(context: Context, hour: Int) {
        ReminderScheduler.ensureChannel(context)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val pi = PendingIntent.getBroadcast(
            context, 777001, Intent(context, DailyReportReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
    }

    fun cancel(context: Context) {
        val pi = PendingIntent.getBroadcast(
            context, 777001, Intent(context, DailyReportReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java).cancel(pi)
    }
}

class DailyReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = AppPrefs(context)
        if (!prefs.dailyReportEnabled) return
        ReminderScheduler.ensureChannel(context)
        val pending = goAsync()
        Thread {
            try {
                val dao = NovaDatabase.get(context).dao()
                val now = System.currentTimeMillis()
                val reminders = dao.upcomingReminders(now).take(5)
                    .map { "${java.text.SimpleDateFormat("HH:mm", java.util.Locale("id","ID")).format(java.util.Date(it.atMillis))} ${it.text}" }
                val notes = dao.allNotes().filter { SmartScene.isSameDay(it.createdAt, now) }.map { it.text }
                val report = SmartScene.dailyReport(java.util.Date(), reminders, notes, dao.recentActivity().size)
                val open = PendingIntent.getActivity(
                    context, 777002, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notif = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Laporan harian Jovi Mate")
                    .setContentText(report.lineSequence().firstOrNull() ?: "Laporan harian")
                    .setStyle(NotificationCompat.BigTextStyle().bigText(report))
                    .setContentIntent(open).setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
                context.getSystemService(NotificationManager::class.java).notify(777002, notif)
            } catch (e: Exception) { /* laporan gagal diam-diam, jadwal ulang tetap */ }
            DailyReportScheduler.schedule(context, prefs.dailyReportHour)
            pending.finish()
        }.start()
    }
}
