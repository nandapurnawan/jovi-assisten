package com.novaai.app.core

/** Perintah lokal bahasa Indonesia yang jalan tanpa API key. */
sealed class LocalCommand {
    data class OpenApp(val appName: String) : LocalCommand()
    data class ReminderIn(val minutes: Int, val text: String) : LocalCommand()
    data class ReminderAt(val hour: Int, val minute: Int, val text: String) : LocalCommand()
    data class Note(val text: String) : LocalCommand()
    data class SaveMemory(val category: MemoryCategory, val text: String) : LocalCommand()
    data class SearchData(val query: String) : LocalCommand()
    data class Device(val feature: DeviceFeature) : LocalCommand()
    data class AddTask(val text: String) : LocalCommand()
    data class AddSchedule(val text: String, val minutes: Int?) : LocalCommand()
    object AskTime : LocalCommand()
    object AskDate : LocalCommand()
    object Help : LocalCommand()
    object Unknown : LocalCommand()
}

object CommandParser {
    fun parse(raw: String): LocalCommand {
        val text = raw.trim()
        val lower = text.lowercase()
        if (lower.isEmpty()) return LocalCommand.Unknown

        if (lower in setOf("bantuan", "help", "menu", "fitur", "kamu bisa apa", "bisa apa")) return LocalCommand.Help
        if (lower.contains("jam berapa") || lower == "jam") return LocalCommand.AskTime
        if (lower.contains("tanggal berapa") || lower.contains("hari apa") || lower == "tanggal") return LocalCommand.AskDate

        // ingatkan 30 menit lagi minum / ingatkan dalam 2 jam pulang
        Regex("""^(?:tolong\s+)?ingatkan\s+(?:dalam\s+)?(\d+)\s*(menit|jam)\s*(?:lagi\s+)?(?:untuk\s+)?(.+)$""")
            .find(lower)?.let { m ->
                val n = m.groupValues[1].toInt()
                val minutes = if (m.groupValues[2] == "jam") n * 60 else n
                val what = text.substring(m.groups[3]!!.range.first).trim()
                if (minutes in 1..10080 && what.isNotEmpty()) return LocalCommand.ReminderIn(minutes, what)
            }
        // ingatkan jam 19:30 pulang / ingatkan pukul 7.30 berangkat
        Regex("""^(?:tolong\s+)?ingatkan\s+(?:jam|pukul)\s*(\d{1,2})[:.](\d{2})\s+(?:untuk\s+)?(.+)$""")
            .find(lower)?.let { m ->
                val h = m.groupValues[1].toInt(); val min = m.groupValues[2].toInt()
                val what = text.substring(m.groups[3]!!.range.first).trim()
                if (h in 0..23 && min in 0..59 && what.isNotEmpty()) return LocalCommand.ReminderAt(h, min, what)
            }
        // catat ... / buat catatan ...
        Regex("""^(?:tolong\s+)?(?:buat\s+)?catat(?:an)?\s*[:\-]?\s+(.+)$""").find(lower)?.let { m ->
            val what = text.substring(m.groups[1]!!.range.first).trim()
            if (what.isNotEmpty()) return LocalCommand.Note(what)
        }
        // ingat bahwa ... / simpan memori ...
        Regex("""^(?:tolong\s+)?(?:ingat(?:kan)?\s+bahwa|simpan\s+(?:ke\s+)?memori)\s*[:\-]?\s+(.+)$""").find(lower)?.let { m ->
            val what = text.substring(m.groups[1]!!.range.first).trim()
            if (what.isNotEmpty()) return LocalCommand.SaveMemory(MemoryCategory.PENTING, what)
        }
        // cari ... / cari catatan tentang ...
        Regex("""^(?:tolong\s+)?cari\s+(?:catatan\s+)?(?:tentang\s+)?(.+)$""").find(lower)?.let { m ->
            val q = text.substring(m.groups[1]!!.range.first).trim()
            if (q.isNotEmpty()) return LocalCommand.SearchData(q)
        }
        // perangkat: senter / wifi / bluetooth / alarm
        DeviceCommands.parse(text)?.let { return LocalCommand.Device(it) }
        // tambah tugas ... / tugas: ...
        Regex("""^(?:tolong\s+)?(?:tambah\s+)?tugas\s*[:\-]?\s+(.+)$""").find(lower)?.let { m ->
            val what = text.substring(m.groups[1]!!.range.first).trim()
            if (what.isNotEmpty()) return LocalCommand.AddTask(what)
        }
        // tambah jadwal ... / jadwalkan ... dalam 60 menit
        Regex("""^(?:tolong\s+)?(?:tambah\s+jadwal|jadwalkan)\s*[:\-]?\s+(.+)$""").find(lower)?.let { m ->
            val what = text.substring(m.groups[1]!!.range.first).trim()
            val mins = Regex("""(\d+)\s*(menit|jam)""").find(what.lowercase())?.let {
                it.groupValues[1].toInt() * if (it.groupValues[2] == "jam") 60 else 1
            }
            if (what.isNotEmpty()) return LocalCommand.AddSchedule(what, mins)
        }
        // buka aplikasi X / buka X
        Regex("""^(?:tolong\s+)?buka\s+(?:aplikasi\s+)?(.+)$""").find(lower)?.let { m ->
            val name = text.substring(m.groups[1]!!.range.first).trim()
            if (name.isNotEmpty() && name.length <= 40) return LocalCommand.OpenApp(name)
        }
        return LocalCommand.Unknown
    }

    val helpText = """
        Aku bisa jalan tanpa kunci AI untuk perintah lokal:
        • "buka WhatsApp" — membuka aplikasi
        • "ingatkan 30 menit lagi minum" — pengingat lokal
        • "ingatkan jam 19:30 pulang" — pengingat jam tertentu
        • "catat beli kopi" — menyimpan catatan
        • "ingat bahwa aku shift pagi" — menyimpan memori
        • "cari kopi" — mencari di catatan & memori
        • "jam berapa" / "tanggal berapa"
        • "nyalakan senter" / "matikan senter" / "buka wifi" / "buka bluetooth" / "alarm"
        • "tambah tugas beli kopi" / "tambah jadwal shift dalam 60 menit"

        Untuk obrolan AI penuh, pasang kunci AI di Pengaturan (OpenAI, Gemini, OpenRouter, atau khusus). Kunci hanya tersimpan terenkripsi di HP ini.
    """.trimIndent()
}

// ---------- Tool registry (Agent) ----------
data class ToolDef(
    val id: String,
    val name: String,
    val description: String,
    val permissionLabel: String,
    val sensitive: Boolean, // butuh konfirmasi sebelum jalan
    val parametersJson: String,
)

object ToolRegistry {
    val tools = listOf(
        ToolDef(
            "buat_catatan", "Buat catatan", "Menyimpan catatan baru di Jovi Mate",
            "Tidak ada izin sistem", false,
            """{"type":"object","properties":{"teks":{"type":"string","description":"Isi catatan"}},"required":["teks"]}""",
        ),
        ToolDef(
            "buat_pengingat", "Buat pengingat", "Pengingat lokal dengan notifikasi",
            "Butuh izin notifikasi", true,
            """{"type":"object","properties":{"menit":{"type":"integer","description":"Menit dari sekarang"},"teks":{"type":"string"}},"required":["menit","teks"]}""",
        ),
        ToolDef(
            "buka_aplikasi", "Buka aplikasi", "Membuka aplikasi lain di HP kamu",
            "Tidak ada izin sistem", true,
            """{"type":"object","properties":{"nama":{"type":"string","description":"Nama aplikasi"}},"required":["nama"]}""",
        ),
        ToolDef(
            "cari_data", "Cari di data Jovi Mate", "Mencari catatan, memori, dan riwayat obrolan di aplikasi ini",
            "Hanya data Jovi Mate", false,
            """{"type":"object","properties":{"kata":{"type":"string"}},"required":["kata"]}""",
        ),
        ToolDef(
            "simpan_memori", "Simpan memori", "Menyimpan fakta/preferensi ke memori pengguna",
            "Hanya data Jovi Mate", true,
            """{"type":"object","properties":{"teks":{"type":"string"},"kategori":{"type":"string","enum":["PROFIL","PENTING","PROYEK","KEBIASAAN","CATATAN"]}},"required":["teks"]}""",
        ),
        ToolDef(
            "tambah_jadwal", "Tambah jadwal lokal", "Menambah jadwal/pengingat lokal di Jovi Mate (bukan Google Calendar)",
            "Butuh izin notifikasi", true,
            """{"type":"object","properties":{"teks":{"type":"string"},"menit":{"type":"integer","description":"Menit dari sekarang, opsional"}},"required":["teks"]}""",
        ),
        ToolDef(
            "tambah_tugas", "Tambah tugas lokal", "Menambah tugas lokal di Jovi Mate (bukan Google Tasks)",
            "Hanya data Jovi Mate", false,
            """{"type":"object","properties":{"teks":{"type":"string"}},"required":["teks"]}""",
        ),
        ToolDef(
            "kontrol_perangkat", "Kontrol perangkat", "Senter, buka pengaturan Wi-Fi/Bluetooth, atau alarm",
            "Senter/kamera flash; pengaturan sistem", true,
            """{"type":"object","properties":{"fitur":{"type":"string","enum":["SENTER_NYALA","SENTER_MATI","WIFI","BLUETOOTH","ALARM"]}},"required":["fitur"]}""",
        ),
    )

    fun byId(id: String): ToolDef? = tools.firstOrNull { it.id == id }

    fun openAiToolDefinitions(enabledIds: Set<String>): List<Map<String, Any?>> =
        tools.filter { it.id in enabledIds }.map { t ->
            mapOf(
                "type" to "function",
                "function" to mapOf(
                    "name" to t.id,
                    "description" to t.description,
                    "parameters" to Json.parse(t.parametersJson),
                ),
            )
        }

    /** Ringkasan manusiawi dari argumen tool untuk dialog konfirmasi. */
    fun describeCall(name: String, argumentsJson: String): String {
        val args = try { Json.parse(argumentsJson).asMap() } catch (e: Exception) { emptyMap() }
        val def = byId(name)
        val detail = args.entries.joinToString(", ") { "${it.key}: ${it.value}" }
        return "${def?.name ?: name}${if (detail.isNotEmpty()) " — $detail" else ""}"
    }
}
