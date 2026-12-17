package com.jovi.assistant.viewmodel

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jovi.assistant.JoviApplication
import com.jovi.assistant.data.model.ChatMessage
import com.jovi.assistant.data.model.MessageRole
import com.jovi.assistant.service.ScreenReaderAccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class AssistantUiState(
    val messages: List<ChatMessage> = listOf(
        ChatMessage(
            role = MessageRole.ASSISTANT,
            text = "Hai! Saya Jovi AI. Saya bisa mengatur jadwal Google Calendar, menambah Google Tasks, membuka aplikasi, menyalakan senter, atau meringkas layar yang sedang Anda buka."
        )
    ),
    val inputText: String = "",
    val isThinking: Boolean = false,
    val isListening: Boolean = false,
    val audioAmplitude: Float = 0f,
    val statusHint: String = "Siap membantu"
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as JoviApplication
    private val geminiRepository = app.geminiRepository
    private val preferences = app.preferences

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        textToSpeech = TextToSpeech(getApplication()) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = textToSpeech?.setLanguage(Locale("id", "ID"))
                isTtsReady = res != TextToSpeech.LANG_MISSING_DATA &&
                    res != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    fun updateInputText(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun sendPrompt(rawPrompt: String? = null, screenContext: String? = null) {
        val prompt = (rawPrompt ?: _uiState.value.inputText).trim()
        if (prompt.isBlank() || _uiState.value.isThinking) return

        val userMsg = ChatMessage(role = MessageRole.USER, text = prompt)
        _uiState.update { state ->
            state.copy(
                messages = state.messages + userMsg,
                inputText = if (rawPrompt == null) "" else state.inputText,
                isThinking = true,
                statusHint = "Jovi sedang memproses..."
            )
        }

        viewModelScope.launch {
            val result = geminiRepository.askAssistant(
                userPrompt = prompt,
                screenContext = screenContext
            )

            val badges = result.executedTools.map { tool ->
                val prefix = if (tool.success) "✓" else "!"
                "$prefix ${tool.displayLabel}: ${tool.detail}"
            }

            val assistantMsg = ChatMessage(
                role = MessageRole.ASSISTANT,
                text = result.replyText,
                actionBadges = badges
            )

            _uiState.update { state ->
                state.copy(
                    messages = state.messages + assistantMsg,
                    isThinking = false,
                    statusHint = "Siap membantu"
                )
            }

            speakIfEnabled(result.replyText)
        }
    }

    fun analyzeCurrentScreen() {
        if (_uiState.value.isThinking) return

        val capturedText = ScreenReaderAccessibilityService.captureNow()
            ?: ScreenReaderAccessibilityService.latestScreenText.value

        if (capturedText.isBlank()) {
            _uiState.update { state ->
                state.copy(
                    messages = state.messages + ChatMessage(
                        role = MessageRole.ASSISTANT,
                        text = "Layanan Pembaca Layar (Accessibility) belum aktif atau layar tidak memiliki teks yang bisa dibaca. Aktifkan 'Jovi Screen Context Reader' di menu Pengaturan Izin."
                    )
                )
            }
            return
        }

        sendPrompt(
            rawPrompt = "Ringkas poin-poin penting dari layar yang sedang saya buka ini.",
            screenContext = capturedText
        )
    }

    fun startVoiceListening() {
        val context = getApplication<Application>()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _uiState.update {
                it.copy(statusHint = "Layanan pengenalan suara tidak tersedia di perangkat ini.")
            }
            return
        }

        stopVoiceListening()
        textToSpeech?.stop()

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _uiState.update {
                    it.copy(isListening = true, statusHint = "Mendengarkan suara Anda...")
                }
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                // Normalisasi rentang dB (-2f .. 10f) menjadi amplitudo 0f .. 1f untuk gelombang 120Hz
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _uiState.update { it.copy(audioAmplitude = normalized) }
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _uiState.update {
                    it.copy(isListening = false, audioAmplitude = 0f, statusHint = "Mengenali ucapan...")
                }
            }

            override fun onError(error: Int) {
                val hint = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Gagal merekam audio"
                    SpeechRecognizer.ERROR_NO_MATCH -> "Suara tidak terdengar jelas, coba lagi"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Izin mikrofon diperlukan"
                    else -> "Siap membantu"
                }
                _uiState.update {
                    it.copy(isListening = false, audioAmplitude = 0f, statusHint = hint)
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spokenText = matches?.firstOrNull().orEmpty().trim()
                _uiState.update {
                    it.copy(isListening = false, audioAmplitude = 0f, statusHint = "Siap membantu")
                }
                if (spokenText.isNotBlank()) {
                    sendPrompt(rawPrompt = spokenText)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    _uiState.update { it.copy(inputText = partial) }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer.startListening(intent)
    }

    fun stopVoiceListening() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        _uiState.update { it.copy(isListening = false, audioAmplitude = 0f) }
    }

    private fun speakIfEnabled(text: String) {
        viewModelScope.launch {
            val enabled = preferences.voiceReplyEnabledFlow.first()
            if (enabled && isTtsReady) {
                val clean = text.replace("*", "").take(280)
                textToSpeech?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "jovi_tts")
            }
        }
    }

    fun clearConversation() {
        textToSpeech?.stop()
        _uiState.value = AssistantUiState()
    }

    override fun onCleared() {
        stopVoiceListening()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        super.onCleared()
    }
}