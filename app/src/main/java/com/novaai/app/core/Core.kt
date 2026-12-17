package com.novaai.app.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------- Provider AI ----------
data class ProviderPreset(val id: String, val name: String, val baseUrl: String, val defaultModel: String, val note: String)

object Providers {
    val presets = listOf(
        ProviderPreset("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini", "kunci AI dari platform.openai.com"),
        ProviderPreset("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.0-flash", "kunci AI gratis dari Google AI Studio"),
        ProviderPreset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini", "Satu kunci untuk banyak model AI, ada model AI gratis"),
        ProviderPreset("custom", "Layanan lain yang sejenis", "", "", "Isi alamat layanan lain yang cara pakainya sejenis dengan OpenAI"),
    )
    fun preset(id: String): ProviderPreset = presets.firstOrNull { it.id == id } ?: presets.last()
    fun chatUrl(baseUrl: String): String = baseUrl.trim().trimEnd('/') + "/chat/completions"
    fun modelsUrl(baseUrl: String): String = baseUrl.trim().trimEnd('/') + "/models"
}

data class ChatTurn(val role: String, val content: String, val imageDataUrl: String? = null)

data class ToolCallRequest(val id: String, val name: String, val argumentsJson: String)

data class AiReply(val content: String, val toolCalls: List<ToolCallRequest> = emptyList())

object AiProtocol {
    fun buildChatBody(model: String, systemPrompt: String, history: List<ChatTurn>, stream: Boolean, tools: List<Map<String, Any?>> = emptyList()): String {
        val messages = mutableListOf<Map<String, Any?>>()
        if (systemPrompt.isNotBlank()) messages.add(mapOf("role" to "system", "content" to systemPrompt))
        history.forEach { turn ->
            if (turn.imageDataUrl != null) messages.add(AttachmentLogic.imageMessage(turn.content, turn.imageDataUrl))
            else messages.add(mapOf("role" to turn.role, "content" to turn.content))
        }
        val body = LinkedHashMap<String, Any?>()
        body["model"] = model
        body["messages"] = messages
        body["stream"] = stream
        if (tools.isNotEmpty()) {
            body["tools"] = tools
            body["tool_choice"] = "auto"
        }
        return Json.stringify(body)
    }

    fun parseChatResponse(json: String): AiReply {
        val root = Json.parse(json).asMap()
        val error = root["error"].asMap()
        if (error.isNotEmpty()) {
            val msg = error["message"].asString().ifBlank { "Layanan AI mengembalikan error" }
            throw IllegalStateException(msg)
        }
        val choice = root["choices"].asList().firstOrNull().asMap()
        val message = choice["message"].asMap()
        val content = message["content"].asString()
        val calls = message["tool_calls"].asList().map { raw ->
            val tc = raw.asMap()
            val fn = tc["function"].asMap()
            ToolCallRequest(
                id = tc["id"].asString(),
                name = fn["name"].asString(),
                argumentsJson = fn["arguments"].asString().ifBlank { "{}" },
            )
        }.filter { it.name.isNotBlank() }
        return AiReply(content, calls)
    }

    /** Satu baris SSE "data: {...}" -> potongan teks delta, atau null bila bukan delta teks. */
    fun parseStreamLine(line: String): String? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("data:")) return null
        val payload = trimmed.removePrefix("data:").trim()
        if (payload == "[DONE]" || payload.isEmpty()) return null
        return try {
            val root = Json.parse(payload).asMap()
            val choice = root["choices"].asList().firstOrNull().asMap()
            choice["delta"].asMap()["content"].asString().ifEmpty { null }
        } catch (e: Exception) { null }
    }

    fun parseModelsResponse(json: String): List<String> {
        val root = Json.parse(json).asMap()
        return root["data"].asList().map { it.asMap()["id"].asString() }.filter { it.isNotBlank() }.sorted()
    }

    /** Pesan kesalahan Bahasa Indonesia sederhana; kode teknis hanya disebut sekali di akhir. */
    fun friendlyHttpError(code: Int, body: String): String {
        val serverMsg = try {
            Json.parse(body).asMap()["error"].asMap()["message"].asString()
        } catch (e: Exception) { "" }
            .replace(Regex("\\s+"), " ").trim().take(180)
        val base = when (code) {
            400 -> "Permintaan ditolak. Periksa nama model dan pengaturan AI kamu."
            401, 403 -> "Kunci AI ditolak. Periksa kuncinya, mungkin salah atau sudah tidak berlaku."
            402 -> "Saldo atau kuota berbayar habis. Periksa akun AI kamu."
            404 -> "Model atau alamat AI tidak ditemukan. Periksa alamat dan nama modelnya."
            408, 504 -> "Server AI terlalu lama menjawab. Coba lagi sebentar lagi."
            413 -> "Pesan atau lampiran terlalu besar. Coba yang lebih kecil."
            429 -> "Kuota habis atau terlalu sering meminta. Tunggu sebentar, atau ganti model."
            in 500..599 -> "Server AI sedang bermasalah. Coba lagi nanti."
            else -> "Permintaan ke AI gagal. Coba lagi ya."
        }
        val detail = if (serverMsg.isNotBlank() && !base.contains(serverMsg)) "\nKeterangan server: $serverMsg" else ""
        return "$base (kode $code)$detail"
    }
}

// ---------- Memory ----------
enum class MemoryCategory(val label: String) {
    PROFIL("Pengaturan & preferensi"),
    PENTING("Informasi penting"),
    PROYEK("Riwayat proyek"),
    KEBIASAAN("Kebiasaan"),
    CATATAN("Catatan pengguna"),
}

object MemoryLogic {
    fun exportText(items: List<Triple<String, String, Long>>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale("id", "ID"))
        val sb = StringBuilder("Memori Jovi Mate\nDiekspor: ${fmt.format(Date())}\n")
        for (cat in MemoryCategory.entries) {
            val inCat = items.filter { it.first == cat.name }
            if (inCat.isEmpty()) continue
            sb.append("\n## ${cat.label}\n")
            inCat.forEach { sb.append("- ${it.second} (${fmt.format(Date(it.third))})\n") }
        }
        return sb.toString()
    }
}

// ---------- Ringkasan lokal ----------
object LocalSummary {
    private val stop = setOf("yang","dan","di","ke","dari","ini","itu","untuk","dengan","pada","adalah","tidak","akan","juga","atau","saya","aku","kamu","ada","dalam","sebagai","oleh","telah","dapat","lebih","sudah","karena","jika","maka","saat","para","antara","setelah","sebelum","tentang","seperti","namun","tetapi","bisa","harus","hanya","sangat","lagi","masih","pun","nya","the","and","for","with","that","this","from","are","was","were","have","has")
    fun summarize(text: String, maxSentences: Int = 5): String {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return ""
        val sentences = clean.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.length > 15 }
        if (sentences.size <= maxSentences) return sentences.joinToString(" ")
        val freq = mutableMapOf<String, Int>()
        clean.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).forEach { w ->
            if (w.length > 3 && w !in stop) freq[w] = (freq[w] ?: 0) + 1
        }
        val scored = sentences.mapIndexed { idx, s ->
            val words = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 3 }
            val score = if (words.isEmpty()) 0.0 else words.sumOf { (freq[it] ?: 0).toDouble() } / words.size
            Triple(idx, s, score)
        }
        return scored.sortedByDescending { it.third }.take(maxSentences)
            .sortedBy { it.first }.joinToString(" ") { it.second }
    }
    fun wordCount(text: String): Int = text.split(Regex("\\s+")).count { it.isNotBlank() }
}

// ---------- Sapaan ----------
object Greeting {
    fun forHour(hour: Int, name: String): String {
        val base = when (hour) {
            in 4..10 -> "Selamat pagi"
            in 11..14 -> "Selamat siang"
            in 15..18 -> "Selamat sore"
            else -> "Selamat malam"
        }
        return if (name.isBlank()) base else "$base, $name"
    }
    fun nowText(now: Date = Date()): String =
        SimpleDateFormat("EEEE, d MMMM yyyy • HH:mm", Locale("id", "ID")).format(now)
    fun currentHour(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
}
