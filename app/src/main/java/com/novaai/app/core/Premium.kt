package com.novaai.app.core

// ---------- Markdown sederhana (tanpa library) ----------
sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data class Bullet(val text: String) : MdBlock()
    data class Numbered(val number: String, val text: String) : MdBlock()
    data class Code(val text: String) : MdBlock()
}

object MarkdownLite {
    fun parse(raw: String): List<MdBlock> {
        val blocks = mutableListOf<MdBlock>()
        val lines = raw.replace("\r\n", "\n").split("\n")
        var i = 0
        val para = StringBuilder()
        fun flushPara() {
            if (para.isNotBlank()) blocks.add(MdBlock.Paragraph(para.toString().trim()))
            para.clear()
        }
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            when {
                trimmed.startsWith("```") -> {
                    flushPara()
                    val code = StringBuilder()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) {
                        code.appendLine(lines[i]); i++
                    }
                    blocks.add(MdBlock.Code(code.toString().trimEnd()))
                }
                trimmed.startsWith("#") -> {
                    flushPara()
                    val level = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 3)
                    blocks.add(MdBlock.Heading(level, trimmed.drop(level).trim()))
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                    flushPara()
                    blocks.add(MdBlock.Bullet(trimmed.drop(2).trim()))
                }
                Regex("""^\d+[.)]\s+.*""").matches(trimmed) -> {
                    flushPara()
                    val num = trimmed.takeWhile { it.isDigit() }
                    blocks.add(MdBlock.Numbered(num, trimmed.drop(num.length + 1).trim()))
                }
                trimmed.isEmpty() -> flushPara()
                else -> {
                    if (para.isNotEmpty()) para.append("\n")
                    para.append(trimmed)
                }
            }
            i++
        }
        flushPara()
        return blocks.ifEmpty { listOf(MdBlock.Paragraph(raw)) }
    }

    /** Potong **bold** dan *italic* / _italic_ menjadi segmen (teks, bold, italic). */
    fun inline(text: String): List<Triple<String, Boolean, Boolean>> {
        val out = mutableListOf<Triple<String, Boolean, Boolean>>()
        val regex = Regex("""\*\*(.+?)\*\*|\*(.+?)\*|_(.+?)_|`(.+?)`""")
        var last = 0
        for (m in regex.findAll(text)) {
            if (m.range.first > last) out.add(Triple(text.substring(last, m.range.first), false, false))
            val bold = m.groupValues[1]
            val italic = m.groupValues[2].ifEmpty { m.groupValues[3] }
            val code = m.groupValues[4]
            when {
                bold.isNotEmpty() -> out.add(Triple(bold, true, false))
                italic.isNotEmpty() -> out.add(Triple(italic, false, true))
                code.isNotEmpty() -> out.add(Triple(code, true, false))
            }
            last = m.range.last + 1
        }
        if (last < text.length) out.add(Triple(text.substring(last), false, false))
        return out.ifEmpty { listOf(Triple(text, false, false)) }
    }
}

// ---------- Katalog Discover & Google (status jujur) ----------
data class DiscoverItem(
    val id: String, val glyph: String, val title: String, val subtitle: String,
    val configured: Boolean, // false = Belum diatur jujur
)

object DiscoverCatalog {
    val items = listOf(
        DiscoverItem("search", "⌕", "Cari di Jovi Mate", "Cari catatan, memori, dan obrolan di Jovi Mate", true),
        DiscoverItem("files", "▤", "File Intelligence", "Baca dan ringkas dokumen pilihanmu", true),
        DiscoverItem("image", "▣", "Pindai Gambar", "baca teks gambar lokal, Catatan dari Foto, kode QR", true),
        DiscoverItem("recorder", "🎙", "Perekam Cerdas", "Rekam, transkrip, ringkasan, tugas", true),
        DiscoverItem("document", "☰", "Document Assistant", "Tanya jawab isi dokumen via AI", true),
        DiscoverItem("notes", "✎", "Catatan Pintar", "Catatan dan memori pintar lokal", true),
        DiscoverItem("translate", "⇄", "Translation", "Terjemahkan teks lewat layanan AI AI", true),
        DiscoverItem("writing", "✦", "AI Writing", "Bantu menulis, merapikan, dan meringkas", true),
        DiscoverItem("alat bantus", "⚙", "AI Alat bantus", "Alat bantu asisten dengan izin dan konfirmasi", true),
        DiscoverItem("kemampuan", "❋", "Khusus Kemampuan", "Aktif/nonaktifkan kemampuan Jovi Mate", true),
    )
    fun byId(id: String): DiscoverItem? = items.firstOrNull { it.id == id }
}

data class GoogleService(val id: String, val name: String, val scopeNote: String)

object GoogleCatalog {
    // OAuth Google belum terhubung; tiap layanan statusnya sendiri.
    // Login Google tidak otomatis memberi akses ke semua layanan.
    val services = listOf(
        GoogleService("account", "Google Account", "Identitas akun (izin akun Google)"),
        GoogleService("gmail", "Gmail", "Baca/kirim email butuh izin Gmail terpisah"),
        GoogleService("drive", "Google Drive", "Akses file butuh izin Drive terpisah"),
        GoogleService("calendar", "Google Calendar", "Jadwal butuh izin Calendar terpisah"),
        GoogleService("tasks", "Google Tasks", "Tugas butuh izin Tasks terpisah"),
        GoogleService("contacts", "Google Contacts", "Kontak butuh izin Contacts terpisah"),
    )
}

// ---------- Saran cerdas & tindak lanjut ----------
object Suggestions {
    /** Saran dari aktivitas lokal; deterministik dan bisa diuji. */
    fun smart(
        noteCount: Int, memoryCount: Int, chatCount: Int,
        lastNote: String?, aiConfigured: Boolean,
    ): List<String> {
        val out = mutableListOf<String>()
        if (!aiConfigured) out.add("Pasang kunci AI agar Jovi Mate bisa obrolan AI penuh")
        if (lastNote != null) out.add("Cari catatan tentang ${lastNote.take(28)}")
        if (noteCount == 0) out.add("catat ide pertamaku hari ini")
        if (memoryCount == 0) out.add("ingat bahwa aku shift pagi")
        if (chatCount == 0) out.add("bantuan")
        out.add("ingatkan 30 menit lagi minum")
        out.add("jam berapa")
        return out.distinct().take(4)
    }

    fun followUps(lastAssistant: String): List<String> {
        if (lastAssistant.isBlank()) return emptyList()
        val out = mutableListOf("Ringkas jawaban itu", "Jelaskan lebih sederhana")
        if (lastAssistant.length > 240) out.add("Buat poin-poin pentingnya")
        out.add("Terjemahkan ke bahasa Inggris")
        return out.take(4)
    }
}

// ---------- Activity: gabungan + filter ----------
enum class ActivityKind(val label: String) {
    ALL("Semua"), CHAT("Obrolan"), TASK("Tugas"), AUTOMATION("Otomatisasi"),
    DOCUMENT("Dokumen"), VOICE("Suara"),
}

data class ActivityItem(
    val kind: ActivityKind, val title: String, val detail: String, val createdAt: Long,
)

object ActivityLogic {
    fun classifyActivityText(text: String): ActivityKind {
        val t = text.lowercase()
        return when {
            t.startsWith("suara:") || t.contains("suara") -> ActivityKind.VOICE
            t.contains("dokumen") || t.contains("ringkasan") && t.contains("file") -> ActivityKind.DOCUMENT
            t.contains("otomatisasi") || t.contains("n8n") || t.contains("mcp") -> ActivityKind.AUTOMATION
            t.contains("alat bantu ") || t.contains("pengingat") || t.contains("catatan disimpan") -> ActivityKind.TASK
            else -> ActivityKind.TASK
        }
    }

    fun filter(items: List<ActivityItem>, kind: ActivityKind, query: String): List<ActivityItem> {
        val q = query.trim().lowercase()
        return items
            .filter { kind == ActivityKind.ALL || it.kind == kind }
            .filter { q.isEmpty() || it.title.lowercase().contains(q) || it.detail.lowercase().contains(q) }
            .sortedByDescending { it.createdAt }
    }
}

// ---------- Lampiran gambar untuk provider vision ----------
object AttachmentLogic {
    fun imageDataUrl(mimeType: String, base64: String): String =
        "data:${mimeType.ifBlank { "image/jpeg" }};base64,$base64"

    /** Pesan OpenAI-compatible dengan teks + gambar (hanya dikirim setelah persetujuan user). */
    fun imageMessage(text: String, dataUrl: String): Map<String, Any?> = mapOf(
        "role" to "user",
        "content" to listOf(
            mapOf("type" to "text", "text" to text.ifBlank { "Jelaskan gambar ini." }),
            mapOf("type" to "image_url", "image_url" to mapOf("url" to dataUrl)),
        ),
    )

    fun isImageName(name: String): Boolean =
        name.lowercase().let { it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") || it.endsWith(".webp") }
}
