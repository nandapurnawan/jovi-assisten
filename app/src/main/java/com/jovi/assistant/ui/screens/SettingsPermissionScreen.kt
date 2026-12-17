package com.jovi.assistant.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jovi.assistant.viewmodel.DashboardUiState

@Composable
fun SettingsPermissionScreen(
    uiState: DashboardUiState,
    onBack: () -> Unit,
    onConnectGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit
) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Pengaturan Jovi Assisten", style = MaterialTheme.typography.headlineSmall)
        Text(if (uiState.isGoogleSignedIn) uiState.googleAccountEmail ?: "Google tersambung" else "Google belum tersambung")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = if (uiState.isGoogleSignedIn) onSignOutGoogle else onConnectGoogle) {
                Text(if (uiState.isGoogleSignedIn) "Putuskan Google" else "Hubungkan Google")
            }
            Button(onClick = onBack) { Text("Kembali") }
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
