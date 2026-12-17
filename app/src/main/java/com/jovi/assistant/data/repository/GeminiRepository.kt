package com.jovi.assistant.data.repository

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.jovi.assistant.BuildConfig
import com.jovi.assistant.data.model.ToolExecutionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AgentResponse(
    val replyText: String,
    val executedTools: List<ToolExecutionResult> = emptyList()
)

/** Gemini client. Keep the API key in local.properties for development builds. */
class GeminiRepository(
    private val context: Context,
    private val workspaceManager: GoogleWorkspaceManager
) {
    private val model by lazy {
        GenerativeModel(
            modelName = "gemini-3.5-flash-lite",
            apiKey = BuildConfig.GEMINI_API_KEY
        )
    }

    suspend fun askAssistant(userPrompt: String, screenContext: String? = null): AgentResponse =
        withContext(Dispatchers.IO) {
            if (BuildConfig.GEMINI_API_KEY.isBlank()) {
                return@withContext AgentResponse("GEMINI_API_KEY belum diatur di local.properties.")
            }
            val prompt = buildString {
                append("Kamu adalah Jovi Assisten. Jawab ringkas dan gunakan Bahasa Indonesia.\n")
                if (!screenContext.isNullOrBlank()) {
                    append("Konteks layar (hanya untuk permintaan ini):\n")
                    append(screenContext.take(4000))
                    append("\n")
                }
                append(userPrompt)
            }
            runCatching { model.generateContent(prompt).text?.trim() }
                .fold(
                    onSuccess = { AgentResponse(it?.takeIf(String::isNotBlank) ?: "Tidak ada jawaban.") },
                    onFailure = { AgentResponse("Jovi tidak dapat menghubungi Gemini: ${it.localizedMessage ?: "kesalahan jaringan"}") }
                )
        }

    suspend fun analyzeImage(bitmap: Bitmap, prompt: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(BuildConfig.GEMINI_API_KEY.isNotBlank()) {
                    "GEMINI_API_KEY belum diatur di local.properties."
                }
                val result = model.generateContent(content {
                    image(bitmap)
                    text(prompt)
                })
                result.text?.trim() ?: "Gemini tidak mengembalikan hasil."
            }
        }
}
