package com.novaai.app.data

import com.novaai.app.core.AiProtocol
import com.novaai.app.core.AiReply
import com.novaai.app.core.ChatTurn
import com.novaai.app.core.Providers
import com.novaai.app.core.WebhookProtocol
import com.novaai.app.core.WebhookUrl
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Pesan kesalahan jaringan Bahasa Indonesia sederhana (tanpa rincian teknis mentah). */
internal fun friendlyNetworkError(e: IOException, what: String): String = when (e) {
    is UnknownHostException -> "Tidak bisa menjangkau $what. Periksa koneksi internet dan alamatnya."
    is SocketTimeoutException -> "$what terlalu lama menjawab. Coba lagi sebentar lagi."
    is ConnectException -> "Tidak bisa tersambung ke $what. Periksa koneksi internetnya."
    is SSLException -> "Sambungan aman ke $what gagal. Periksa alamatnya (harus https yang benar)."
    else -> "Sambungan ke $what terputus. Periksa internet lalu coba lagi."
}

/** Klien layanan AI (OpenAI/Gemini/OpenRouter/custom) via HttpURLConnection, tanpa SDK eksternal. */
class AiClient(private val settings: ProviderSettings, private val apiKey: String) {

    private fun connection(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20_000
        conn.readTimeout = 90_000
        conn.setRequestProperty("Authorization", "Bearer $apiKey")
        conn.setRequestProperty("Content-Type", "application/json")
        return conn
    }

    private fun readAll(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader()?.use { it.readText() } ?: ""
    }

    private fun <T> guard(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw IllegalStateException(friendlyNetworkError(e, "layanan AI"))
    }

    fun testConnection(): String = guard {
        val conn = connection(Providers.modelsUrl(settings.baseUrl))
        conn.requestMethod = "GET"
        val code = conn.responseCode
        val body = readAll(conn)
        if (code !in 200..299) throw IllegalStateException(AiProtocol.friendlyHttpError(code, body))
        val models = AiProtocol.parseModelsResponse(body)
        if (models.isEmpty()) "Terhubung. Layanan AI tidak mengembalikan daftar model."
        else "Terhubung. ${models.size} model tersedia, contoh: ${models.take(3).joinToString(", ")}"
    }

    fun listModels(): List<String> = guard {
        val conn = connection(Providers.modelsUrl(settings.baseUrl))
        conn.requestMethod = "GET"
        val code = conn.responseCode
        val body = readAll(conn)
        if (code !in 200..299) throw IllegalStateException(AiProtocol.friendlyHttpError(code, body))
        AiProtocol.parseModelsResponse(body)
    }

    fun chat(systemPrompt: String, history: List<ChatTurn>, tools: List<Map<String, Any?>> = emptyList()): AiReply = guard {
        val conn = connection(Providers.chatUrl(settings.baseUrl))
        conn.requestMethod = "POST"
        conn.doOutput = true
        val body = AiProtocol.buildChatBody(settings.model, systemPrompt, history, stream = false, tools = tools)
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val resp = readAll(conn)
        if (code !in 200..299) throw IllegalStateException(AiProtocol.friendlyHttpError(code, resp))
        AiProtocol.parseChatResponse(resp)
    }

    /** Streaming; onDelta dipanggil per potongan teks. Mengembalikan teks penuh. */
    fun chatStream(systemPrompt: String, history: List<ChatTurn>, onDelta: (String) -> Unit): String = guard {
        val conn = connection(Providers.chatUrl(settings.baseUrl))
        conn.requestMethod = "POST"
        conn.doOutput = true
        val body = AiProtocol.buildChatBody(settings.model, systemPrompt, history, stream = true)
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) {
            val resp = readAll(conn)
            throw IllegalStateException(AiProtocol.friendlyHttpError(code, resp))
        }
        val full = StringBuilder()
        BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                val delta = AiProtocol.parseStreamLine(line) ?: continue
                full.append(delta)
                onDelta(delta)
            }
        }
        full.toString()
    }
}

/**
 * Klien webhook n8n: kirim JSON {"message", "system", "style"} dan terima
 * balasan {reply|text|output|message} atau teks polos.
 * Alamat webhook tidak pernah ditulis ke log.
 */
class WebhookClient(private val url: String) {

    /** Panggil dari thread IO. Melempar IllegalStateException berisi pesan sederhana bila gagal. */
    fun chat(systemPrompt: String, message: String, style: String? = null): String {
        WebhookUrl.validate(url)?.let { throw IllegalStateException(it) }
        val body = WebhookProtocol.buildBody(message, systemPrompt, style)
        val resp = try {
            val conn = URL(WebhookUrl.normalize(url)).openConnection() as HttpURLConnection
            conn.connectTimeout = 20_000
            conn.readTimeout = 90_000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json, text/plain")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IllegalStateException(WebhookProtocol.friendlyError(code))
            text
        } catch (e: IOException) {
            throw IllegalStateException(friendlyNetworkError(e, "n8n"))
        }
        val reply = WebhookProtocol.parseReply(resp)
        if (reply.isBlank()) {
            throw IllegalStateException(
                "n8n menjawab, tapi balasannya kosong. " +
                    "Di n8n, pastikan langkah terakhir mengembalikan isi jawaban."
            )
        }
        return reply
    }

    /** Kirim pesan tes kecil; mengembalikan balasan webhook apa adanya. */
    fun testConnection(style: String? = null): String =
        chat("Kamu adalah Jovi Mate.", "Tes koneksi dari Jovi Mate. Balas singkat saja.", style)
}
