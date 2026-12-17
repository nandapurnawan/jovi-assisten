package com.novaai.app.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------- Smart Scene / konteks ----------
data class SceneCard(val title: String, val body: String, val actionLabel: String? = null)

object SmartScene {
    fun partOfDay(hour: Int): String = when (hour) {
        in 4..10 -> "pagi"; in 11..14 -> "siang"; in 15..18 -> "sore"; else -> "malam"
    }

    /** Kartu konteks dari data app saja; cuaca diisi terpisah bila berhasil diambil. */
    fun cards(
        hour: Int,
        nextReminderText: String?,
        nextReminderAt: Long?,
        todayNoteCount: Int,
        weatherText: String?,
        aiConfigured: Boolean,
        now: Long = System.currentTimeMillis(),
    ): List<SceneCard> {
        val out = mutableListOf<SceneCard>()
        val fmt = SimpleDateFormat("HH:mm", Locale("id", "ID"))
        if (nextReminderText != null && nextReminderAt != null && nextReminderAt > now) {
            val mins = ((nextReminderAt - now) / 60000).toInt()
            val whenText = when {
                mins < 60 -> "$mins menit lagi"
                mins < 1440 -> "${mins / 60} jam ${mins % 60} menit lagi"
                else -> SimpleDateFormat("EEEE HH:mm", Locale("id", "ID")).format(Date(nextReminderAt))
            }
            out.add(SceneCard("Pengingat terdekat", "${fmt.format(Date(nextReminderAt))} • $whenText\n$nextReminderText"))
        } else {
            out.add(SceneCard("Agenda hari ini", if (todayNoteCount > 0)
                "$todayNoteCount catatan dibuat hari ini. Belum ada pengingat aktif."
                else "Belum ada pengingat aktif. Bilang \"ingatkan 30 menit lagi minum\" untuk membuat satu."))
        }
        out.add(SceneCard("Cuaca", weatherText
            ?: "Isi nama kota di kartu ini untuk melihat cuaca, tanpa kunci AI dan tanpa lokasi diam-diam."))
        out.add(SceneCard("Konteks ${partOfDay(hour)}", when {
            hour in 22..23 || hour in 0..3 -> "Sudah larut. Jovi Mate bisa buatkan pengingat besok pagi, sisanya istirahat."
            hour in 4..10 -> "Awali hari: cek pengingat, lalu tanya Jovi Mate apa pun."
            !aiConfigured -> "Mode lokal aktif. Perintah lokal, Pindai Gambar, Perekam, dan Cari jalan tanpa kunci AI."
            else -> "AI terhubung. Coba Catatan dari Foto, ringkas dokumen, atau tanya bebas."
        }))
        return out
    }

    fun dailyReport(date: Date, reminderTexts: List<String>, noteTexts: List<String>, activityCount: Int): String {
        val fmt = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID"))
        val sb = StringBuilder("Laporan harian Jovi Mate — ${fmt.format(date)}\n")
        sb.append("\nPengingat aktif (${reminderTexts.size}):\n")
        if (reminderTexts.isEmpty()) sb.append("- tidak ada\n") else reminderTexts.forEach { sb.append("- $it\n") }
        sb.append("\nCatatan terbaru (${noteTexts.size}):\n")
        if (noteTexts.isEmpty()) sb.append("- belum ada\n") else noteTexts.take(5).forEach { sb.append("- ${it.take(120)}\n") }
        sb.append("\nAktivitas tercatat: $activityCount")
        return sb.toString()
    }

    fun isSameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
            ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }
}

// ---------- Cuaca Open-Meteo (tanpa key) ----------
object WeatherLogic {
    fun geocodeUrl(city: String): String =
        "https://geocoding-api.open-meteo.com/v1/search?count=1&language=id&name=" +
            java.net.URLEncoder.encode(city.trim(), "UTF-8")

    fun forecastUrl(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto"

    fun parseGeocode(json: String): Triple<String, Double, Double>? {
        val first = Json.parse(json).asMap()["results"].asList().firstOrNull().asMap()
        if (first.isEmpty()) return null
        val name = first["name"].asString()
        val admin = first["admin1"].asString()
        val lat = (first["latitude"] as? Double) ?: return null
        val lon = (first["longitude"] as? Double) ?: return null
        return Triple(if (admin.isBlank()) name else "$name, $admin", lat, lon)
    }

    fun codeLabel(code: Int): String = when (code) {
        0 -> "cerah"; 1, 2 -> "cerah berawan"; 3 -> "berawan"
        45, 48 -> "berkabut"; 51, 53, 55 -> "gerimis"
        61, 63, 65 -> "hujan"; 66, 67 -> "hujan es"
        71, 73, 75, 77 -> "salju"; 80, 81, 82 -> "hujan deras"
        85, 86 -> "hujan salju"; 95 -> "badai petir"; 96, 99 -> "badai petir + es"
        else -> "kode cuaca $code"
    }

    fun parseForecast(place: String, json: String): String? {
        val cur = Json.parse(json).asMap()["current"].asMap()
        if (cur.isEmpty()) return null
        val temp = cur["temperature_2m"] as? Double ?: return null
        val hum = cur["relative_humidity_2m"] as? Double
        val wind = cur["wind_speed_10m"] as? Double
        val code = (cur["weather_code"] as? Double)?.toInt() ?: -1
        return buildString {
            append("$place: ${"%.0f".format(temp)}°C, ${codeLabel(code)}")
            if (hum != null) append(", kelembapan ${"%.0f".format(hum)}%")
            if (wind != null) append(", angin ${"%.0f".format(wind)} km/j")
            append(" (Open-Meteo)")
        }
    }
}

// ---------- Cari di Jovi Mate lokal (skor kata, bahasa alami sederhana) ----------
data class SearchHit(val kind: String, val title: String, val snippet: String, val score: Double, val createdAt: Long)

object SemanticSearch {
    private val stop = setOf("yang","dan","di","ke","dari","ini","itu","untuk","dengan","pada","cari","carikan",
        "tentang","pernah","aku","saya","kamu","ada","dalam","tolong","dong","nya","the","a","an","my","me","find","search")
    private val synonyms = mapOf(
        "pengeluaran" to listOf("belanja","bayar","harga","uang","rm","rp"),
        "kerja" to listOf("shift","hotel","kamar","jadwal"),
        "jadwal" to listOf("shift","jam","pengingat"),
        "foto" to listOf("gambar","snap","penglihatan gambar","ocr"),
        "rekaman" to listOf("recorder","suara","audio"),
    )

    fun tokens(query: String): List<String> =
        query.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 && it !in stop }

    fun expand(tokens: List<String>): List<Pair<String, Double>> {
        val out = mutableListOf<Pair<String, Double>>()
        tokens.forEach { t ->
            out.add(t to 1.0)
            synonyms[t]?.forEach { out.add(it to 0.45) }
        }
        return out
    }

    fun score(query: String, text: String): Double {
        val toks = tokens(query)
        if (toks.isEmpty()) return 0.0
        val lower = text.lowercase()
        var s = 0.0
        if (lower.contains(query.trim().lowercase()) && query.trim().length > 3) s += 3.0
        expand(toks).forEach { (t, w) ->
            var idx = lower.indexOf(t)
            var count = 0
            while (idx >= 0 && count < 5) { count++; idx = lower.indexOf(t, idx + t.length) }
            s += count * w
        }
        return s
    }

    fun search(query: String, items: List<SearchHit>, limit: Int = 20): List<SearchHit> =
        items.map { it.copy(score = score(query, it.title + " " + it.snippet)) }
            .filter { it.score > 0 }
            .sortedWith(compareByDescending<SearchHit> { it.score }.thenByDescending { it.createdAt })
            .take(limit)

    fun snippetAround(text: String, query: String, radius: Int = 70): String {
        val toks = tokens(query)
        val lower = text.lowercase()
        val pos = toks.map { lower.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: 0
        val start = (pos - radius).coerceAtLeast(0)
        val end = (pos + radius * 2).coerceAtMost(text.length)
        return (if (start > 0) "…" else "") + text.substring(start, end).replace(Regex("\\s+"), " ").trim() +
            (if (end < text.length) "…" else "")
    }
}

// ---------- Skill system ----------
data class SkillDef(
    val id: String, val name: String, val description: String,
    val input: String, val output: String, val permissionLabel: String,
    val page: String, // nama Page tujuan
)

object SkillCatalog {
    val skills = listOf(
        SkillDef("snap_note", "Catatan dari Foto", "Foto papan/tulisan → baca teks gambar lokal → catatan yang bisa diedit",
            "Foto dari kamera/galeri", "Catatan teks", "Lewat aplikasi kamera HP kamu", "VISION"),
        SkillDef("penglihatan gambar_qr", "QR & Barcode", "Pindai kode QR dari gambar secara lokal",
            "Foto dari kamera/galeri", "Isi kode + jenisnya", "Lewat aplikasi kamera HP kamu", "VISION"),
        SkillDef("ai_recorder", "Perekam Cerdas", "Rekam suara, transkrip, ringkasan, poin penting, daftar tugas",
            "Suara / transkrip", "Ringkasan + tugas", "Mikrofon saat merekam", "RECORDER"),
        SkillDef("doc_intel", "Dokumen Cerdas", "Gabung dokumen, ringkas, tanya jawab, ekspor TXT/MD",
            "Dokumen pilihanmu", "Ringkasan / jawaban / file ekspor", "Hanya file pilihanmu", "FILES"),
        SkillDef("ai_search", "Cari di Jovi Mate", "Cari bahasa alami di obrolan, catatan, memori, dokumen, rekaman",
            "Pertanyaan bahasa alami", "Hasil berperingkat", "Hanya data Jovi Mate", "SEARCH"),
        SkillDef("smart_scene", "Ringkasan Hari Ini", "Konteks hari ini: pengingat, agenda, cuaca kota pilihan, laporan harian",
            "Data app + nama kota", "Kartu konteks + laporan", "Internet untuk cuaca (tanpa lokasi)", "MAIN"),
        SkillDef("translate_image", "Terjemahkan Gambar", "baca teks gambar lokal lalu terjemahkan lewat layanan AI dengan persetujuan",
            "Foto + persetujuan kirim teks", "Terjemahan", "Internet ke layanan AI pilihanmu", "VISION"),
        SkillDef("suara_assistant", "Asisten Suara", "Bicara bahasa Indonesia, dijawab suara",
            "Suara", "Jawaban teks + suara", "Mikrofon saat dipakai", "VOICE"),
    )
    fun byId(id: String): SkillDef? = skills.firstOrNull { it.id == id }
}

// ---------- Perekam Cerdas: ringkasan lokal ----------
object RecorderLogic {
    data class Analysis(val summary: String, val keyPoints: List<String>, val tasks: List<String>)

    private val taskMarkers = listOf("harus","perlu","jangan lupa","tolong","besok","nanti","deadline",
        "selesai","kerjakan","beli","kirim","cek","ingatkan","tugas","todo","wajib")

    fun analyze(transcript: String): Analysis {
        val clean = transcript.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return Analysis("", emptyList(), emptyList())
        val sentences = clean.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.length > 8 }
        val tasks = sentences.filter { s -> taskMarkers.any { s.lowercase().contains(it) } }
            .map { it.trim().trimEnd('.') }.distinct().take(8)
        val summary = LocalSummary.summarize(clean, 3)
        val points = sentences.filter { it !in tasks.map { t -> "$t." } }
            .sortedByDescending { it.length }.take(5)
            .sortedBy { sentences.indexOf(it) }
        return Analysis(summary, points, tasks)
    }

    fun formatDuration(ms: Long): String {
        val s = (ms / 1000).toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }
}

// ---------- Document Intelligence lanjutan ----------
object DocLogic {
    fun merge(docs: List<Pair<String, String>>): String =
        docs.joinToString("\n\n") { (name, text) -> "## $name\n${text.trim()}" }

    fun exportMarkdown(title: String, summary: String, sourceNames: List<String>, date: Date = Date()): String {
        val fmt = SimpleDateFormat("d MMMM yyyy HH:mm", Locale("id", "ID"))
        return buildString {
            append("# $title\n\n")
            append("Diekspor Jovi Mate • ${fmt.format(date)}\n\n")
            append("Sumber: ${sourceNames.joinToString(", ")}\n\n")
            append("## Ringkasan\n\n$summary\n")
        }
    }

    fun exportText(title: String, summary: String, sourceNames: List<String>, date: Date = Date()): String =
        exportMarkdown(title, summary, sourceNames, date).replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
}

// ---------- QR / barcode ----------
object QrLogic {
    fun classify(raw: String): String {
        val v = raw.trim()
        return when {
            v.startsWith("http://") || v.startsWith("https://") -> "Tautan web"
            v.startsWith("WIFI:", ignoreCase = true) -> "Wi-Fi"
            v.startsWith("mailto:", ignoreCase = true) -> "Email"
            v.startsWith("tel:", ignoreCase = true) -> "Nomor telepon"
            v.startsWith("BEGIN:VCARD", ignoreCase = true) -> "Kartu kontak"
            v.matches(Regex("\\d{8,14}")) -> "Barcode angka (produk)"
            else -> "Teks"
        }
    }

    fun wifiSsid(raw: String): String? =
        Regex("S:([^;]+)").find(raw)?.groupValues?.get(1)
}
