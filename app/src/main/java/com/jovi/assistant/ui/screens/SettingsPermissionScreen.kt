package com.jovi.assistant.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.genai.common.FeatureStatus
import com.jovi.assistant.data.repository.AiCapability
import com.jovi.assistant.data.repository.AiCapabilityChecker
import com.jovi.assistant.viewmodel.DashboardUiState
import kotlinx.coroutines.launch

@Composable
fun SettingsPermissionScreen(
    uiState: DashboardUiState,
    onBack: () -> Unit,
    onConnectGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var aiCapability by remember { mutableStateOf<AiCapability?>(null) }
    var checkingAi by remember { mutableStateOf(false) }
    var aiCheckError by remember { mutableStateOf<String?>(null) }

    val refreshAiStatus: () -> Unit = {
        scope.launch {
            checkingAi = true
            aiCheckError = null
            runCatching { AiCapabilityChecker.inspect(context) }
                .onSuccess { aiCapability = it }
                .onFailure { aiCheckError = it.localizedMessage ?: "Pemeriksaan gagal." }
            checkingAi = false
        }
    }
    LaunchedEffect(Unit) { refreshAiStatus() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Pengaturan Jovi Assisten", style = MaterialTheme.typography.headlineSmall)
        Button(onClick = onBack) { Text("Kembali") }

        Text("Ketersediaan AI", style = MaterialTheme.typography.titleMedium)
        Text(
            "Status diperiksa pada perangkat ini. Status cloud hanya memeriksa API key dan internet, bukan kuota atau validitas key.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = refreshAiStatus, enabled = !checkingAi) {
            Text(if (checkingAi) "Memeriksa…" else "Periksa ulang kemampuan AI")
        }
        aiCheckError?.let { Text("Pemeriksaan gagal: $it", color = MaterialTheme.colorScheme.error) }
        aiCapability?.let { capability ->
            AiStatusRow(
                name = "Gemini Cloud",
                available = capability.cloudReady,
                detail = capability.cloudDetail
            )
            val nanoAvailable = capability.nanoStatus == FeatureStatus.AVAILABLE ||
                capability.nanoStatus == FeatureStatus.DOWNLOADABLE ||
                capability.nanoStatus == FeatureStatus.DOWNLOADING
            AiStatusRow(
                name = "Gemini Nano / AICore",
                available = nanoAvailable,
                detail = capability.nanoDetail
            )
            AiStatusRow(
                name = "AI lokal (model sendiri)",
                available = false,
                detail = capability.localDetail
            )
        }

        Text(if (uiState.isGoogleSignedIn) uiState.googleAccountEmail ?: "Google tersambung" else "Google belum tersambung")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = if (uiState.isGoogleSignedIn) onSignOutGoogle else onConnectGoogle) {
                Text(if (uiState.isGoogleSignedIn) "Putuskan Google" else "Hubungkan Google")
            }
        }
        PermissionRow("Akses notifikasi", uiState.isNotificationPermissionGranted) {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        PermissionRow("Pembaca layar", uiState.isAccessibilityEnabled) {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        PermissionRow("Overlay", uiState.isOverlayPermissionGranted) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Layanan foreground")
            Switch(checked = uiState.isKeepAliveEnabled, onCheckedChange = onToggleKeepAlive)
        }
    }
}

@Composable
private fun AiStatusRow(name: String, available: Boolean, detail: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text("$name: ${if (available) "tersedia" else "belum siap"}", style = MaterialTheme.typography.titleSmall)
        Text(detail, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PermissionRow(label: String, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("$label: ${if (active) "Aktif" else "Nonaktif"}")
        Button(onClick = onClick) { Text("Pengaturan") }
    }
}
