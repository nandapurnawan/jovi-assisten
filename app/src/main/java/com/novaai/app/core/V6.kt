package com.novaai.app.core

import java.net.URI
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Logika murni v6 (tanpa Android) agar bisa di-unit-test. */

// ---------- Gaya jawaban ----------
enum class AnswerStyle(val label: String) {
    SANTAI("Santai"),
    FORMAL("Formal"),
    SINGKAT("Singkat");

    /** Instruksi tambahan yang ditempel ke prompt sistem. */
    fun promptInstruction(): String = when (this) {
        SANTAI -> "Gaya jawaban: santai dan akrab seperti teman, tetap sopan. " +
            "Boleh pakai kata sehari-hari, hindari bahasa yang kaku."
        FORMAL -> "Gaya jawaban: formal dan sopan. Gunakan kalimat lengkap, " +
            "sapa pengguna dengan hormat, hindari slang dan singkatan santai."
        SINGKAT -> "Gaya jawaban: sangat singkat dan langsung ke inti. " +
            "Maksimal 2-3 kalimat pendek kecuali pengguna meminta penjelasan panjang."
    }

    companion object {
        /** Terima nama enum ("SANTAI") maupun label ("Santai"); tidak dikenal -> SANTAI. */
        fun fromName(raw: String?): AnswerStyle {
            val t = raw?.trim()?.lowercase() ?: return SANTAI
            return entries.firstOrNull { it.name.lowercase() == t || it.label.lowercase() == t } ?: SANTAI
        }

        /** Bentuk yang dipakai UI: AnswerStyle.instruction(prefs.answerStyle). */
        fun instruction(raw: String?): String = fromName(raw).promptInstruction()

        /** Tempel instruksi gaya ke prompt sistem yang sudah ada. */
        fun applyTo(systemPrompt: String, raw: String?): String =
            if (systemPrompt.isBlank()) instruction(raw) else systemPrompt.trimEnd() + "\n" + instruction(raw)
    }
}

// ---------- Deteksi bahasa sederhana ----------
enum class DetectedLanguage(val label: String) {
    INDONESIA("Bahasa Indonesia"),
    INGGRIS("Bahasa Inggris"),
    ASING("Bahasa asing"),
    TIDAK_JELAS("Tidak jelas"),
}

object LanguageDetect {
    private val indonesia = setOf(
        "yang", "dan", "di", "ke", "dari", "ini", "itu", "untuk", "dengan", "pada",
        "adalah", "tidak", "akan", "juga", "atau", "saya", "aku", "kamu", "ada",
        "sudah", "belum", "bisa", "tolong", "terima", "kasih", "selamat", "pagi",
        "siang", "sore", "malam", "besok", "hari", "jam", "nanti", "lagi", "saja",
        "kalau", "karena", "tapi", "tetapi", "mau", "ingin", "perlu", "jangan",
        "iya", "ya", "baik", "oke", "mohon", "silakan", "bagaimana", "kenapa",
        "kapan", "dimana", "siapa", "apa", "berapa", "semua", "sangat", "lebih",
    )
    private val inggris = setOf(
        "the", "and", "for", "with", "that", "this", "from", "are", "was", "were",
        "have", "has", "you", "your", "please", "thank", "thanks", "hello", "hi",
        "good", "morning", "afternoon", "evening", "tomorrow", "today", "meeting",
        "will", "would", "could", "should", "can", "not", "but", "all", "our",
        "we", "they", "them", "then", "than", "when", "where", "what", "which",
        "who", "how", "why", "about", "there", "here", "been", "being", "into",
        "over", "under", "after", "before", "because", "if", "so", "very", "much",
        "just", "also", "only", "more", "most", "other", "some", "any", "each",
        "dear", "regards", "sincerely", "attached", "schedule", "appointment",
    )
    // Kata umum bahasa asing lain (Spanyol/Prancis/Jerman/Portugis/Italia/Belanda).
    private val asing = setOf(
        "gracias", "hola", "buenos", "buenas", "por", "favor", "merci", "bonjour",
        "vous", "nous", "avec", "pour", "dans", "danke", "und", "die", "das",
        "ist", "nicht", "ich", "obrigado", "obrigada", "bom", "dia", "grazie",
        "ciao", "buongiorno", "dank", "alsjeblieft", "goedemorgen", "adios",
        "au", "revoir", "auf", "wiedersehen", "manana", "demain", "morgen",
    )

    fun detect(text: String): DetectedLanguage {
        val clean = text.trim()
        if (clean.isEmpty()) return DetectedLanguage.TIDAK_JELAS
        // Aksara non-Latin dominan (Arab, Tionghoa, Jepang, Korea, Kiril, dll).
        val letters = clean.count { it.isLetter() }
        if (letters >= 4) {
            val nonLatin = clean.count { it.isLetter() && it.code > 0x24F }
            if (nonLatin.toDouble() / letters > 0.3) return DetectedLanguage.ASING
        }
        val words = clean.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return DetectedLanguage.TIDAK_JELAS
        val idScore = words.count { it in indonesia }
        val enScore = words.count { it in inggris }
        val asingScore = words.count { it in asing }
        return when {
            enScore >= 2 && enScore > idScore && enScore >= asingScore -> DetectedLanguage.INGGRIS
            asingScore >= 2 && asingScore > idScore -> DetectedLanguage.ASING
            idScore >= 1 && idScore >= enScore -> DetectedLanguage.INDONESIA
            enScore == 1 && idScore == 0 && words.size <= 4 -> DetectedLanguage.INGGRIS
            asingScore == 1 && idScore == 0 && words.size <= 4 -> DetectedLanguage.ASING
            else -> DetectedLanguage.TIDAK_JELAS
        }
    }

    fun isForeign(text: String): Boolean =
        detect(text).let { it == DetectedLanguage.INGGRIS || it == DetectedLanguage.ASING }
}

// ---------- Parsing tanggal & jam acara (Indonesia/Inggris sederhana) ----------
data class ParsedEvent(
    val atMillis: Long,
    val hasDate: Boolean,
    val hasTime: Boolean,
    val title: String,
) {
    fun label(): String {
        val fmt = SimpleDateFormat(
            if (hasTime) "EEEE, d MMMM yyyy • HH:mm" else "EEEE, d MMMM yyyy",
            Locale("id", "ID"),
        )
        return fmt.format(Date(atMillis))
    }
}

object EventDateParser {
    private val months = mapOf(
        "januari" to 0, "january" to 0, "jan" to 0,
        "februari" to 1, "february" to 1, "feb" to 1,
        "maret" to 2, "march" to 2, "mar" to 2,
        "april" to 3, "apr" to 3,
        "mei" to 4, "may" to 4,
        "juni" to 5, "june" to 5, "jun" to 5,
        "juli" to 6, "july" to 6, "jul" to 6,
        "agustus" to 7, "august" to 7, "agu" to 7, "aug" to 7,
        "september" to 8, "sep" to 8, "sept" to 8,
        "oktober" to 9, "october" to 9, "okt" to 9, "oct" to 9,
        "november" to 10, "nov" to 10,
        "desember" to 11, "december" to 11, "des" to 11, "dec" to 11,
    )
    private val weekdays = mapOf(
        "senin" to Calendar.MONDAY, "monday" to Calendar.MONDAY,
        "selasa" to Calendar.TUESDAY, "tuesday" to Calendar.TUESDAY,
        "rabu" to Calendar.WEDNESDAY, "wednesday" to Calendar.WEDNESDAY,
        "kamis" to Calendar.THURSDAY, "thursday" to Calendar.THURSDAY,
        "jumat" to Calendar.FRIDAY, "friday" to Calendar.FRIDAY,
        "sabtu" to Calendar.SATURDAY, "saturday" to Calendar.SATURDAY,
        "minggu" to Calendar.SUNDAY, "sunday" to Calendar.SUNDAY,
    )

    private data class DatePart(val year: Int?, val month: Int, val day: Int, val relativeDays: Int? = null)
    private data class TimePart(val hour: Int, val minute: Int)

    /** null bila tidak ada tanggal maupun jam yang masuk akal. */
    fun parse(text: String, now: Long = System.currentTimeMillis()): ParsedEvent? {
        val lower = text.lowercase()
        val date = findDate(lower, now)
        val time = findTime(lower)
        if (date == null && time == null) return null

        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val todayYear = cal.get(Calendar.YEAR)

        when {
            date?.relativeDays != null -> cal.add(Calendar.DAY_OF_YEAR, date.relativeDays)
            date != null -> {
                cal.isLenient = false
                try {
                    cal.set(date.year ?: todayYear, date.month, date.day)
                    cal.timeInMillis // picu validasi (mis. 31 Februari ditolak)
                } catch (e: Exception) {
                    return null
                }
                cal.isLenient = true
                // Tanpa tahun dan tanggalnya sudah lewat: maksudnya tahun depan.
                if (date.year == null) {
                    val startToday = startOfDay(now)
                    if (cal.timeInMillis < startToday) cal.add(Calendar.YEAR, 1)
                }
            }
            else -> { /* hanya jam: hari ini, digeser besok di bawah bila sudah lewat */ }
        }

        if (time != null) {
            cal.set(Calendar.HOUR_OF_DAY, time.hour)
            cal.set(Calendar.MINUTE, time.minute)
            // Hanya jam (tanpa tanggal) dan jamnya sudah lewat -> besok.
            if (date == null && cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
        } else {
            cal.set(Calendar.HOUR_OF_DAY, 9)
            cal.set(Calendar.MINUTE, 0)
        }
        return ParsedEvent(cal.timeInMillis, hasDate = date != null, hasTime = time != null, title = titleOf(text))
    }

    private fun startOfDay(now: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun titleOf(text: String): String {
        val first = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() } ?: ""
        val cleaned = first.replace(Regex("\\s+"), " ").trim()
        return if (cleaned.length <= 80) cleaned else cleaned.take(77).trimEnd() + "…"
    }

    private fun findDate(lower: String, now: Long): DatePart? {
        // Relatif: hari ini / besok / lusa / minggu depan (+ Inggris).
        when {
            Regex("\\b(lusa|day after tomorrow)\\b").containsMatchIn(lower) ->
                return DatePart(null, 0, 0, relativeDays = 2)
            Regex("\\b(besok|tomorrow)\\b").containsMatchIn(lower) ->
                return DatePart(null, 0, 0, relativeDays = 1)
            Regex("\\b(hari ini|today)\\b").containsMatchIn(lower) ->
                return DatePart(null, 0, 0, relativeDays = 0)
            Regex("\\b(minggu depan|next week)\\b").containsMatchIn(lower) ->
                return DatePart(null, 0, 0, relativeDays = 7)
        }
        // "17 Desember 2026" / "17 Dec" / "December 17, 2026"
        val monthAlt = months.keys.sortedByDescending { it.length }.joinToString("|")
        Regex("\\b(\\d{1,2})\\s+($monthAlt)\\b\\.?\\s*(\\d{4})?").find(lower)?.let { m ->
            val day = m.groupValues[1].toInt()
            val month = months[m.groupValues[2]] ?: return@let
            if (day in 1..31) return DatePart(m.groupValues[3].toIntOrNull(), month, day)
        }
        Regex("\\b($monthAlt)\\b\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?\\s*,?\\s*(\\d{4})?").find(lower)?.let { m ->
            val month = months[m.groupValues[1]] ?: return@let
            val day = m.groupValues[2].toInt()
            if (day in 1..31) return DatePart(m.groupValues[3].toIntOrNull(), month, day)
        }
        // Numerik: 2026-12-17 atau 17/12/2026 atau 17-12-2026 (hari/bulan, gaya Indonesia).
        Regex("\\b(\\d{4})-(\\d{1,2})-(\\d{1,2})\\b").find(lower)?.let { m ->
            val (y, mo, d) = Triple(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
            if (mo in 1..12 && d in 1..31) return DatePart(y, mo - 1, d)
        }
        Regex("\\b(\\d{1,2})[/-](\\d{1,2})[/-](\\d{2,4})\\b").find(lower)?.let { m ->
            var y = m.groupValues[3].toInt()
            if (y < 100) y += 2000
            val mo = m.groupValues[2].toInt()
            val d = m.groupValues[1].toInt()
            if (mo in 1..12 && d in 1..31) return DatePart(y, mo - 1, d)
        }
        // Nama hari: "hari Jumat", "Jumat depan", "next Friday" -> kejadian berikutnya.
        val dayAlt = weekdays.keys.joinToString("|")
        Regex("\\b($dayAlt)\\b(\\s+depan)?").find(lower)?.let { m ->
            // "minggu ini/lalu" = pekan, bukan hari Minggu.
            val after = lower.substring(m.range.last + 1).trimStart()
            if (m.groupValues[1] == "minggu" && (after.startsWith("ini") || after.startsWith("lalu"))) {
                return@let
            }
            val target = weekdays[m.groupValues[1]] ?: return@let
            val cal = Calendar.getInstance()
            cal.timeInMillis = now
            var add = (target - cal.get(Calendar.DAY_OF_WEEK) + 7) % 7
            if (add == 0) add = 7 // hari yang sama disebut = minggu depan
            if (m.groupValues[2].isNotBlank() && add < 7) add += 7
            return DatePart(null, 0, 0, relativeDays = add)
        }
        return null
    }

    private fun findTime(lower: String): TimePart? {
        // "jam 19.30" / "pukul 7:30" / "19:30" / "7.30 malam"
        Regex("\\b(?:jam|pukul)?\\s*(\\d{1,2})[:.](\\d{2})\\s*(pagi|siang|sore|malam|am|pm)?\\b")
            .findAll(lower).forEach { m ->
                val hasMarker = m.value.contains("jam") || m.value.contains("pukul") ||
                    m.value.contains(":") || m.groupValues[3].isNotBlank()
                if (!hasMarker) return@forEach
                val t = toTime(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3])
                if (t != null) return t
            }
        // "jam 7 malam" / "pukul 19" / "7 pm"
        Regex("\\b(?:jam|pukul)\\s*(\\d{1,2})\\b\\s*(pagi|siang|sore|malam)?").find(lower)?.let { m ->
            toTime(m.groupValues[1].toInt(), 0, m.groupValues[2])?.let { return it }
        }
        Regex("\\b(\\d{1,2})\\s*(am|pm)\\b").find(lower)?.let { m ->
            toTime(m.groupValues[1].toInt(), 0, m.groupValues[2])?.let { return it }
        }
        return null
    }

    private fun toTime(hourRaw: Int, minute: Int, marker: String): TimePart? {
        if (minute !in 0..59 || hourRaw !in 0..24) return null
        var hour = hourRaw
        when (marker) {
            "pm" -> { if (hour !in 1..12) return null; if (hour != 12) hour += 12 }
            "am" -> { if (hour !in 1..12) return null; if (hour == 12) hour = 0 }
            "malam" -> { if (hour == 12) hour = 0 else if (hour in 1..11) hour += 12 }
            "sore" -> { if (hour in 1..11) hour += 12 }
            "siang" -> { if (hour in 1..10) hour += 12 }
            "pagi" -> { if (hour == 12) hour = 0 }
        }
        if (hour == 24 && minute == 0) hour = 0
        if (hour !in 0..23) return null
        return TimePart(hour, minute)
    }
}

// ---------- Kartu kontekstual dari teks ----------
enum class ContextCardType { RINGKAS, MAPS, KALENDER, TERJEMAHKAN }

data class ContextCard(
    val type: ContextCardType,
    val title: String,
    val detail: String,
    /** Query lokasi untuk MAPS; kosong untuk tipe lain. */
    val locationQuery: String = "",
    /** Waktu acara untuk KALENDER; 0 untuk tipe lain. */
    val eventAtMillis: Long = 0L,
    val eventTitle: String = "",
)

object ContextCards {
    const val LONG_TEXT_WORDS = 150

    private val placeKeywords = listOf(
        "hotel", "bandara", "stasiun", "terminal", "pelabuhan", "mall", "plaza",
        "pasar", "kantor", "gedung", "rumah sakit", "klinik", "sekolah", "kampus",
        "masjid", "gereja", "restoran", "kafe", "cafe", "taman", "pantai",
        "jalan", "alamat", "lokasi", "kecamatan", "kelurahan", "kabupaten",
        "kota", "provinsi", "kode pos",
    )
    private val eventKeywords = listOf(
        "rapat", "meeting", "janji", "acara", "shift", "berangkat", "kumpul",
        "undangan", "jadwal", "appointment", "deadline", "tenggat", "jemput",
        "antar", "check-in", "check in", "boarding", "terbang", "flight",
        "wawancara", "interview", "ujian", "presentasi", "latihan", "kunjungan",
    )

    fun detect(text: String, now: Long = System.currentTimeMillis()): List<ContextCard> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val lower = clean.lowercase()
        val cards = mutableListOf<ContextCard>()

        val words = LocalSummary.wordCount(clean)
        if (words > LONG_TEXT_WORDS) {
            cards.add(
                ContextCard(
                    ContextCardType.RINGKAS, "Ringkas 3 Poin",
                    "Teks panjang ($words kata) — ringkas jadi 3 poin penting",
                )
            )
        }

        locationQuery(clean, lower)?.let { query ->
            cards.add(
                ContextCard(
                    ContextCardType.MAPS, "Buka di Maps",
                    query, locationQuery = query,
                )
            )
        }

        val event = EventDateParser.parse(clean, now)
        val hasEventWord = eventKeywords.any { lower.contains(it) }
        if (event != null && (event.hasDate || hasEventWord)) {
            cards.add(
                ContextCard(
                    ContextCardType.KALENDER, "Tambah ke Kalender",
                    event.label(),
                    eventAtMillis = event.atMillis,
                    eventTitle = event.title,
                )
            )
        }

        val lang = LanguageDetect.detect(clean)
        if ((lang == DetectedLanguage.INGGRIS || lang == DetectedLanguage.ASING) && words >= 3) {
            cards.add(
                ContextCard(
                    ContextCardType.TERJEMAHKAN, "Terjemahkan",
                    "Terdeteksi ${lang.label.lowercase()} — terjemahkan ke Bahasa Indonesia",
                )
            )
        }
        return cards
    }

    /** Query lokasi bila teks menyebut alamat/tempat; null bila tidak. */
    fun locationQuery(text: String, lower: String = text.lowercase()): String? {
        // Tautan Maps langsung.
        if (lower.contains("maps.app.goo.gl") || lower.contains("goo.gl/maps") ||
            lower.contains("google.com/maps") || lower.contains("maps.google")
        ) {
            return text.lineSequence().map { it.trim() }
                .firstOrNull { it.contains("http", ignoreCase = true) }?.take(200)
                ?: text.take(120)
        }
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        // Baris alamat eksplisit: Jl./Jalan ..., No. ..., RT/RW, kode pos.
        val addressLine = lines.firstOrNull { line ->
            val l = line.lowercase()
            Regex("\\b(jl\\.?|jalan)\\s+\\S+").containsMatchIn(l) ||
                Regex("\\brt\\s*\\d+\\s*/\\s*rw\\s*\\d+").containsMatchIn(l) ||
                l.startsWith("alamat") || Regex("\\bno\\.?\\s*\\d+").containsMatchIn(l) &&
                placeKeywords.any { l.contains(it) }
        }
        if (addressLine != null) return addressLine.removePrefix("Alamat:").removePrefix("alamat:").trim().take(160)
        // Kata tempat + nama berhuruf kapital, mis. "di Hotel Melati" / "ke Bandara Penang".
        Regex("\\b(?:di|ke|dari)\\s+((?:[A-Z][\\p{L}0-9'&-]*\\s*){1,5})").find(text)?.let { m ->
            val phrase = m.groupValues[1].trim()
            val pLower = phrase.lowercase()
            if (placeKeywords.any { pLower.contains(it) } || phrase.split(" ").size >= 2) {
                return phrase.take(120)
            }
        }
        // Kata kunci tempat saja, mis. "ketemu di hotel ya" -> pakai barisnya.
        val keywordLine = lines.firstOrNull { line ->
            val l = line.lowercase()
            placeKeywords.any { kw -> Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(l) }
        }
        if (keywordLine != null && (lower.contains("di ") || lower.contains("ke ") ||
                lower.contains("alamat") || lower.contains("lokasi"))
        ) {
            return keywordLine.take(160)
        }
        return null
    }
}

// ---------- Ringkasan ekstraktif 3 poin (lokal) ----------
object ExtractiveSummary {
    private val stop = setOf(
        "yang", "dan", "di", "ke", "dari", "ini", "itu", "untuk", "dengan", "pada",
        "adalah", "tidak", "akan", "juga", "atau", "saya", "aku", "kamu", "ada",
        "dalam", "sebagai", "oleh", "telah", "dapat", "lebih", "sudah", "karena",
        "jika", "maka", "saat", "para", "antara", "setelah", "sebelum", "tentang",
        "seperti", "namun", "tetapi", "bisa", "harus", "hanya", "sangat", "lagi",
        "masih", "pun", "nya", "the", "and", "for", "with", "that", "this",
        "from", "are", "was", "were", "have", "has",
    )

    /** Maksimal 3 poin, urutan asli teks dipertahankan. Kosong bila teks kosong. */
    fun threePoints(text: String, maxPoints: Int = 3): List<String> {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return emptyList()
        var sentences = clean.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }.filter { it.length > 15 }
        if (sentences.size < maxPoints) {
            // Teks tanpa tanda titik: pecah per baris/koma panjang.
            val parts = text.lineSequence().map { it.trim() }.filter { it.length > 15 }.toList()
            if (parts.size > sentences.size) sentences = parts
        }
        if (sentences.isEmpty()) return listOf(clean.take(200))
        if (sentences.size <= maxPoints) return sentences.map { trimPoint(it) }

        val freq = mutableMapOf<String, Int>()
        wordsOf(clean).forEach { w -> if (w.length > 3 && w !in stop) freq[w] = (freq[w] ?: 0) + 1 }
        val scored = sentences.mapIndexed { idx, s ->
            val words = wordsOf(s).filter { it.length > 3 }
            val score = if (words.isEmpty()) 0.0
            else words.sumOf { (freq[it] ?: 0).toDouble() } / words.size
            // Sedikit bonus kalimat awal (biasanya inti) dan yang memuat angka/tanggal.
            val bonus = if (idx == 0) 0.5 else 0.0
            val numberBonus = if (s.any { it.isDigit() }) 0.3 else 0.0
            Triple(idx, s, score + bonus + numberBonus)
        }
        return scored.sortedByDescending { it.third }.take(maxPoints)
            .sortedBy { it.first }.map { trimPoint(it.second) }
    }

    fun format(text: String): String {
        val points = threePoints(text)
        if (points.isEmpty()) return "Tidak ada teks untuk diringkas."
        return points.joinToString("\n") { "• $it" }
    }

    private fun wordsOf(s: String): List<String> =
        s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }

    private fun trimPoint(s: String): String {
        val t = s.trim().trimEnd('.', '!', '?')
        return if (t.length <= 200) t else t.take(197).trimEnd() + "…"
    }
}

// ---------- Draf balas pesan lokal (sopan, tanpa janji atas nama pengguna) ----------
object ReplyDraft {
    /** Satu draf utama sesuai isi pesan. */
    fun draft(message: String, style: String? = null): String = variants(message, style).first()

    /** Tiga pilihan draf: sopan lengkap, singkat, dan penunda keputusan. */
    fun variants(message: String, style: String? = null): List<String> {
        val t = message.lowercase()
        val formal = AnswerStyle.fromName(style) == AnswerStyle.FORMAL
        val saya = if (formal) "saya" else "saya"
        val main = when {
            listOf("terima kasih", "makasih", "thank").any { t.contains(it) } ->
                "Sama-sama, senang bisa membantu. Kalau ada yang perlu dibantu lagi, kabari $saya saja ya."
            listOf("maaf", "sorry", "mohon maaf").any { t.contains(it) } ->
                "Tidak apa-apa, $saya mengerti. Terima kasih sudah mengabari, semoga semuanya lancar ya."
            listOf("selamat pagi", "selamat siang", "selamat sore", "selamat malam", "halo", "hai", "hello", "hi ").any { t.contains(it) } ->
                "Halo, terima kasih sudah menghubungi. Ada yang bisa $saya bantu?"
            listOf("kapan", "jam berapa", "besok", "nanti malam", "ketemu", "bertemu", "kumpul", "janji").any { t.contains(it) } ->
                "Terima kasih infonya. Untuk waktunya, $saya cek jadwal dulu ya, nanti $saya kabari lagi secepatnya."
            listOf("tolong", "bisa bantu", "minta tolong", "please").any { t.contains(it) } ->
                "Baik, terima kasih sudah mengabari. $saya lihat dulu ya, nanti $saya kabari bagaimana kelanjutannya."
            listOf("kecewa", "marah", "komplain", "keluhan", "lambat", "rusak", "salah").any { t.contains(it) } ->
                "Mohon maaf atas ketidaknyamanannya, dan terima kasih sudah menyampaikan. $saya cek dulu ya, nanti $saya kabari perkembangannya."
            t.contains("?") ->
                "Baik, terima kasih pertanyaannya. $saya cek dulu ya supaya jawabannya tepat, nanti $saya kabari lagi."
            else ->
                "Baik, terima kasih infonya. Sudah $saya terima dan $saya baca, nanti $saya kabari lagi ya."
        }
        val singkat = when {
            t.contains("terima kasih") || t.contains("makasih") -> "Sama-sama 🙏"
            t.contains("maaf") -> "Tidak apa-apa, santai saja ya."
            else -> "Baik, terima kasih. Nanti saya kabari lagi ya."
        }
        val penunda = "Terima kasih sudah mengabari. Saya belum bisa memutuskan sekarang, " +
            "saya pikirkan dulu dan kabari lagi nanti ya."
        return listOf(main, singkat, penunda).distinct()
    }
}

// ---------- Pengelompokan notifikasi hari ini per app/pengirim ----------
data class NotifSenderGroup(
    val app: String,
    val sender: String,
    val items: List<NotifSummary>,
) {
    val count: Int get() = items.size
    val latestAt: Long get() = items.maxOfOrNull { it.atMillis } ?: 0L
    fun header(): String =
        if (sender.isBlank() || sender.equals(app, ignoreCase = true)) "$app ($count)"
        else "$app • $sender ($count)"
}

object TodayNotificationGroups {
    fun startOfDay(now: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun todayOnly(items: List<NotifSummary>, now: Long = System.currentTimeMillis()): List<NotifSummary> {
        val start = startOfDay(now)
        return items.filter { it.atMillis in start until start + 24L * 3600_000 }
    }

    /**
     * Kelompok hari ini per app + pengirim (judul notifikasi pesan = nama pengirim).
     * Urutan: jumlah terbanyak dulu, lalu yang paling baru.
     */
    fun groups(items: List<NotifSummary>, now: Long = System.currentTimeMillis()): List<NotifSenderGroup> =
        todayOnly(items, now)
            .groupBy { it.app.trim() to it.title.trim() }
            .map { (key, list) ->
                NotifSenderGroup(key.first, key.second, list.sortedByDescending { it.atMillis })
            }
            .sortedWith(compareByDescending<NotifSenderGroup> { it.count }.thenByDescending { it.latestAt })

    /** Contoh: "WhatsApp • Manager (3) • Shopee (2)" */
    fun summaryLine(items: List<NotifSummary>, now: Long = System.currentTimeMillis()): String =
        groups(items, now).joinToString(" • ") { it.header() }
}

// ---------- Webhook (n8n): validasi alamat + bentuk pesan/balasan ----------
object WebhookUrl {
    /** null = alamat boleh dipakai; selain itu pesan kesalahan Bahasa Indonesia sederhana. */
    fun validate(raw: String): String? {
        val url = raw.trim()
        if (url.isEmpty()) return "Alamat n8n belum diisi."
        if (url.any { it.isWhitespace() }) return "Alamat n8n tidak boleh ada spasi. Periksa lagi ya."
        val uri = try { URI(url) } catch (e: Exception) { return "Alamat n8n belum benar. Contoh: https://contoh.com/webhook/obrolan" }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") {
            return "Alamat n8n harus diawali https:// (atau http:// untuk jaringan lokal)."
        }
        val host = uri.host
        if (host.isNullOrBlank()) return "Alamat n8n belum lengkap, nama servernya tidak terbaca."
        val isLocal = host == "localhost" || host.startsWith("192.168.") ||
            host.startsWith("10.") || host.startsWith("172.") || host == "127.0.0.1"
        if (!isLocal && !host.contains(".")) {
            return "Nama server di alamat n8n kelihatan belum lengkap."
        }
        if (uri.path.isNullOrBlank() || uri.path == "/") {
            return "Alamat n8n belum lengkap, jalur penerimanya belum ada (biasanya /webhook/...)."
        }
        return null
    }

    fun isValid(raw: String): Boolean = validate(raw) == null
    fun normalize(raw: String): String = raw.trim()
}

object WebhookProtocol {
    /** Badan permintaan: {"message":..., "system":..., "style":...} */
    fun buildBody(message: String, system: String, style: String?): String =
        Json.stringify(
            linkedMapOf<String, Any?>(
                "message" to message,
                "system" to system,
                "style" to AnswerStyle.fromName(style).name.lowercase(),
            )
        )

    /**
     * Balasan n8n bisa berupa JSON {reply|text|output|message}, daftar berisi
     * objek seperti itu, atau teks polos. Kosong bila tidak ada isi yang terbaca.
     */
    fun parseReply(body: String): String {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return ""
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return trimmed
        val parsed = try { Json.parse(trimmed) } catch (e: Exception) { return trimmed }
        return extract(parsed).trim()
    }

    private fun extract(value: Any?): String {
        return when (value) {
            is String -> value
            is List<*> -> value.firstNotNullOfOrNull { extract(it).ifBlank { null } } ?: ""
            is Map<*, *> -> {
                for (key in listOf("reply", "text", "output", "message", "answer", "content")) {
                    val v = value[key]
                    if (v is String && v.isNotBlank()) return v
                    if (v != null && v !is String) extract(v).let { if (it.isNotBlank()) return it }
                }
                ""
            }
            else -> ""
        }
    }

    /** Pesan kesalahan sederhana, tanpa menampilkan rincian teknis berlebihan. */
    fun friendlyError(code: Int): String = when (code) {
        400 -> "n8n menolak pesan ini. Periksa pengaturan alur kerja n8n kamu."
        401, 403 -> "n8n menolak akses. Periksa alamat n8n-nya, mungkin ada kunci di alamat itu yang salah."
        404 -> "Alamat n8n tidak ditemukan. Periksa lagi alamatnya, dan pastikan alur kerja n8n aktif."
        405 -> "n8n tidak menerima cara kirim ini. Di n8n, atur metode penerima ke POST."
        408, 504 -> "n8n terlalu lama menjawab. Coba lagi sebentar lagi."
        429 -> "n8n sedang sibuk, terlalu banyak permintaan. Coba lagi nanti."
        in 500..599 -> "Server n8n sedang bermasalah. Coba lagi nanti, atau periksa alur kerja n8n kamu."
        else -> "n8n gagal menjawab. Periksa alamatnya dan coba lagi."
    }
}
