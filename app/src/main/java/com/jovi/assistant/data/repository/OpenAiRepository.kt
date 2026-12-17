package com.jovi.assistant.data.repository

import com.jovi.assistant.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** OpenAI Responses API client for personal development builds. */
class OpenAiRepository {
    suspend fun askAssistant(userPrompt: String, screenContext: String? = null): AgentResponse =
        withContext(Dispatchers.IO) {
            val apiKey = BuildConfig.OPENAI_API_KEY
            if (apiKey.isBlank()) {
                return@withContext AgentResponse(
                    "OPENAI_API_KEY belum diatur di local.properties."
                )
            }

            val prompt = buildString {
                if (!screenContext.isNullOrBlank()) {
                    append("Konteks layar yang diminta pengguna:\n")
                    append(screenContext.take(4000))
                    append("\n\n")
                }
                append(userPrompt)
            }

            runCatching {
                val requestBody = JSONObject()
                    .put("model", BuildConfig.OPENAI_MODEL)
                    .put("instructions", "Kamu adalah Jovi Assisten. Jawab ringkas, ramah, dan gunakan Bahasa Indonesia kecuali pengguna meminta bahasa lain.")
                    .put("input", JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", JSONArray().put(
                                JSONObject().put("type", "input_text").put("text", prompt)
                            ))
                    ))
                    .put("max_output_tokens", 1200)
                    .toString()

                val connection = (URL("https://api.openai.com/v1/responses")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $apiKey")
                    setRequestProperty("Content-Type", "application/json")
                }

                try {
                    connection.outputStream.use { it.write(requestBody.toByteArray(Charsets.UTF_8)) }
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val json = JSONObject(raw.ifBlank { "{}" })
                    if (status !in 200..299) {
                        val message = json.optJSONObject("error")?.optString("message")
                            ?.takeIf { it.isNotBlank() }
                            ?: "OpenAI API mengembalikan HTTP $status."
                        throw IllegalStateException(message)
                    }
                    extractText(json).ifBlank { "OpenAI tidak mengembalikan teks jawaban." }
                } finally {
                    connection.disconnect()
                }
            }.fold(
                onSuccess = { AgentResponse(it) },
                onFailure = {
                    AgentResponse("Gagal menghubungi OpenAI API: ${it.localizedMessage ?: "kesalahan jaringan"}")
                }
            )
        }

    private fun extractText(response: JSONObject): String {
        response.optString("output_text").takeIf { it.isNotBlank() }?.let { return it.trim() }
        val output = response.optJSONArray("output") ?: return ""
        return buildString {
            for (i in 0 until output.length()) {
                val content = output.optJSONObject(i)?.optJSONArray("content") ?: continue
                for (j in 0 until content.length()) {
                    val part = content.optJSONObject(j) ?: continue
                    if (part.optString("type") == "output_text") {
                        append(part.optString("text"))
                    }
                }
            }
        }.trim()
    }
}
