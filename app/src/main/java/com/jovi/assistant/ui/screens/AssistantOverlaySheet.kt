package com.jovi.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jovi.assistant.data.model.MessageRole
import com.jovi.assistant.ui.theme.JoviColors
import com.jovi.assistant.viewmodel.AssistantUiState

@Composable
fun AssistantOverlaySheet(
    uiState: AssistantUiState,
    onInputChange: (String) -> Unit,
    onSendPrompt: (String?) -> Unit,
    onAnalyzeScreen: () -> Unit,
    onToggleVoice: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(JoviColors.ObsidianBase.copy(alpha = 0.97f)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Jovi Assisten", style = MaterialTheme.typography.titleLarge, color = Color.White)
            Button(onClick = onDismiss) { Text("Tutup") }
        }
        Text(uiState.statusHint, color = JoviColors.CyanAura)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(uiState.messages, key = { it.id }) { message ->
                Text(
                    text = (if (message.role == MessageRole.USER) "Anda: " else "Jovi: ") + message.text,
                    color = Color.White
                )
            }
            if (uiState.isThinking) item { CircularProgressIndicator() }
        }
        BasicTextField(
            value = uiState.inputText,
            onValueChange = onInputChange,
            modifier = Modifier.fillMaxWidth().background(Color.DarkGray).padding(12.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onSendPrompt(null) }, enabled = !uiState.isThinking) { Text("Kirim") }
            Button(onClick = onToggleVoice) { Text(if (uiState.isListening) "Berhenti" else "Bicara") }
            Button(onClick = onAnalyzeScreen) { Text("Ringkas layar") }
        }
    }
}
