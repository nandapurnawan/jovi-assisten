package com.jovi.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jovi.assistant.ui.screens.AssistantOverlaySheet
import com.jovi.assistant.ui.theme.JoviTheme
import com.jovi.assistant.viewmodel.AssistantViewModel

class AssistantOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JoviTheme(isTranslucentOverlay = true) {
                val vm: AssistantViewModel = viewModel()
                val state by vm.uiState.collectAsState()
                AssistantOverlaySheet(
                    uiState = state,
                    onInputChange = vm::updateInputText,
                    onSendPrompt = { vm.sendPrompt(it) },
                    onAnalyzeScreen = vm::analyzeCurrentScreen,
                    onToggleVoice = {
                        if (state.isListening) vm.stopVoiceListening() else vm.startVoiceListening()
                    },
                    onDismiss = { vm.stopVoiceListening(); finish() }
                )
            }
        }
    }
}
