package com.novaai.app.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Logika murni v4 (tanpa Android) agar bisa di-unit-test. */

// ---------- Ringkasan notifikasi pintar (saring lokal) ----------
enum class NotifCategory(val label: String) {
    PAKET("Paket & pengiriman"), JADWAL("Jadwal & perjalanan"),
    TAGIHAN("Tagihan & pembayaran"), PESAN("Pesan penting"), LAIN("Lainnya")
}

data class NotifSummary(val category: NotifCategory, val app: String, val title: String, val text: String, val atMillis: Long) {
    fun line(): String = "${category.label} • $app: $title${if (text.isNotBlank()) " — $text" else ""}"
    fun serialize(): String = listOf(category.name, app, title, text, atMillis.toString())
        .joinToString("\t") { it.replace("\t", " ").replace("\n", " ") }
    companion object {
        fun deserialize(s: String): NotifSummary? {
            val p = s.split("\t"); if (p.size < 5) return null
            val cat = NotifCategory.entries.firstOrNull { it.name == p[0] } ?: return null
            return NotifSummary(cat, p[1], p[2], p[3], p[4].toLongOrNull() ?: 0L)
        }
    }
}

object NotificationFilter {
    private val keywords = mapOf(
        NotifCategory.PAKET to listOf("paket", "pengiriman", "kurir", "resi", "delivered", "out for delivery", "shopee", "tokopedia", "j&t", "jne", "sicepat", "anteraja"),
        NotifCategory.JADWAL to listOf("jadwal", "penerbangan", "flight", "boarding", "kereta", "tiket", "check-in", "meeting", "rapat", "shift"),
        NotifCategory.TAGIHAN to listOf("tagihan", "pembayaran", "jatuh tempo", "insuara", "bill", "due", "transfer", "saldo", "otp"),
        NotifCategory.PESAN to listOf("penting", "urgent", "segera", "darurat"),
    )
    private val messagingApps = listOf("whatsapp", "telegram", "messenger", "instagram", "line", "signal")

    /** null = tidak penting, jangan simpan. OTP tidak pernah disimpan isinya. */
    fun classify(appLabel: String, title: String, text: String, atMillis: Long): NotifSummary? {
        val hay = "$appLabel $title $text".lowercase()
        if (hay.contains("otp") || hay.contains("kode verifikasi") || hay.contains("verification code")) return null
        if (messagingApps.any { appLabel.lowercase().contains(it) } && title.isNotBlank() &&
            !listOf("paket", "kurir", "tagihan", "jatuh tempo").any { hay.contains(it) }) {
            return NotifSummary(NotifCategory.PESAN, appLabel, title.take(80), text.take(140), atMillis)
        }
        for ((cat, words) in keywords) {
            if (cat == NotifCategory.TAGIHAN && words.dropLast(1).any { hay.contains(it) }) {
                return NotifSummary(cat, appLabel, title.take(80), text.take(140), atMillis)
            }
            if (cat != NotifCategory.TAGIHAN && words.any { hay.contains(it) }) {
                return NotifSummary(cat, appLabel, title.take(80), text.take(140), atMillis)
            }
        }
        if (messagingApps.any { appLabel.lowercase().contains(it) } && title.isNotBlank()) {
            return NotifSummary(NotifCategory.PESAN, appLabel, title.take(80), text.take(140), atMillis)
        }
        return null
    }

    fun prune(items: List<NotifSummary>, now: Long, maxAgeMs: Long = 48L * 3600_000, max: Int = 20): List<NotifSummary> =
        items.filter { now - it.atMillis in 0..maxAgeMs }.sortedByDescending { it.atMillis }.take(max)
}

// ---------- Kebiasaan: minum & langkah ----------
object HabitLogic {
    const val WATER_TARGET_ML = 2000
    fun dayKey(now: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
    fun waterProgress(ml: Int): Float = (ml.toFloat() / WATER_TARGET_ML).coerceIn(0f, 1f)
    fun addWater(currentMl: Int, addMl: Int): Int = (currentMl + addMl).coerceIn(0, 6000)
    /** Langkah hari ini dari sensor kumulatif sejak boot; baseline disimpan per hari. */
    fun stepsToday(sensorTotal: Long, baseline: Long): Int =
        if (baseline < 0 || sensorTotal < baseline) 0 else (sensorTotal - baseline).toInt()
}

// ---------- Teks layar (hanya saat user menekan Baca Layar Ini) ----------
object ScreenText {
    fun clean(raw: List<String>, maxChars: Int = 6000): String {
        val seen = LinkedHashSet<String>()
        raw.map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.length >= 2 }
            .forEach { seen.add(it) }
        return seen.joinToString("\n").take(maxChars)
    }
    fun promptFor(text: String): String =
        "Ringkas teks layar berikut dalam Bahasa Indonesia singkat, sebut poin penting dan tindakan yang mungkin perlu dilakukan:\n\n$text"
}

// ---------- Perintah perangkat ----------
enum class DeviceFeature { SENTER_NYALA, SENTER_MATI, WIFI, BLUETOOTH, ALARM }
object DeviceCommands {
    fun parse(raw: String): DeviceFeature? {
        val t = raw.trim().lowercase()
        return when {
            t.contains("senter") && (t.contains("nyala") || t.contains("hidup") || t.contains("on")) -> DeviceFeature.SENTER_NYALA
            t.contains("senter") && (t.contains("mati") || t.contains("off")) -> DeviceFeature.SENTER_MATI
            t == "senter" || t.contains("nyalakan senter") -> DeviceFeature.SENTER_NYALA
            t.contains("wifi") || t.contains("wi-fi") -> DeviceFeature.WIFI
            t.contains("bluetooth") -> DeviceFeature.BLUETOOTH
            t.startsWith("alarm") -> DeviceFeature.ALARM
            else -> null
        }
    }
    fun label(f: DeviceFeature): String = when (f) {
        DeviceFeature.SENTER_NYALA -> "Menyalakan senter"
        DeviceFeature.SENTER_MATI -> "Mematikan senter"
        DeviceFeature.WIFI -> "Membuka pengaturan Wi-Fi"
        DeviceFeature.BLUETOOTH -> "Membuka pengaturan Bluetooth"
        DeviceFeature.ALARM -> "Membuka alarm"
    }
}
