package com.jovi.assistant.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jovi.assistant.data.model.NotificationCategory
import com.jovi.assistant.ui.components.DynamicGlowWave
import com.jovi.assistant.ui.components.GlassCard
import com.jovi.assistant.ui.components.GlassIconBadge
import com.jovi.assistant.ui.components.GlassPillButton
import com.jovi.assistant.ui.components.JoviOrbIndicator
import com.jovi.assistant.ui.theme.JoviColors
import com.jovi.assistant.viewmodel.DashboardUiState
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onOpenAssistant: (startVoice: Boolean) -> Unit,
    onOpenVision: () -> Unit,
    onOpenSettings: () -> Unit,
    onConnectGoogle: () -> Unit,
    onRequestHealthConnect: () -> Unit,
    onRefresh: () -> Unit,
    onIncrementWater: () -> Unit,
    onDecrementWater: () -> Unit,
    onCompleteTask: (String) -> Unit,
    onDismissNotification: (String) -> Unit,
    onQuickToolCommand: (String) -> Unit
) {
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(JoviColors.ObsidianBase)
    ) {
        // Latar Aurora Ambient untuk memunculkan bias warna pada kartu Liquid Glass
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        JoviColors.ElectricBlue.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.12f),
                    radius = size.width * 0.65f
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.88f, size.height * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        JoviColors.NeonViolet.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.10f, size.height * 0.56f),
                    radius = size.width * 0.58f
                ),
                radius = size.width * 0.58f,
                center = Offset(size.width * 0.10f, size.height * 0.56f)
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 12.dp,
                bottom = 136.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Header Sapaan Kontekstual
            item {
                ContextualHeader(
                    uiState = uiState,
                    onRefresh = onRefresh,
                    onOpenSettings = onOpenSettings
                )
            }

            // 2. Kartu Pintasan Cepat (Jovi Vision & IoT / Google Home)
            item {
                QuickActionsCard(
                    onOpenVision = onOpenVision,
                    onOpenGoogleHome = { openGoogleHomeOrFallback(context) },
                    onToggleTorch = { onQuickToolCommand("Nyalakan atau matikan senter") },
                    onSummarizeScreen = { onOpenAssistant(false) }
                )
            }

            // 3. Kartu Jadwal & Google Calendar + Tasks
            item {
                CalendarAndTasksCard(
                    uiState = uiState,
                    onConnectGoogle = onConnectGoogle,
                    onCompleteTask = onCompleteTask,
                    onAskSchedule = { onOpenAssistant(false) }
                )
            }

            // 4. Kartu Kesehatan & Kebiasaan (Health Connect + Air Minum)
            item {
                HealthAndHabitCard(
                    uiState = uiState,
                    onRequestHealthConnect = onRequestHealthConnect,
                    onIncrementWater = onIncrementWater,
                    onDecrementWater = onDecrementWater
                )
            }

            // 5. Kartu Notifikasi Pintar
            item {
                SmartNotificationsCard(
                    uiState = uiState,
                    onOpenSettings = onOpenSettings,
                    onDismiss = onDismissNotification,
                    onCopyOtp = { otp ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                        Toast.makeText(context, "Kode OTP $otp disalin", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }

        // Dynamic Glow Wave & Floating Ask Bar di bagian bawah
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            DynamicGlowWave(
                isListening = false,
                isThinking = false,
                height = 96.dp,
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            GlassCard(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .fillMaxWidth(),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                onClick = { onOpenAssistant(false) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        JoviOrbIndicator(isActive = false, size = 32.dp)
                        Column {
                            Text(
                                text = "Tanya Jovi AI...",
                                style = MaterialTheme.typography.titleMedium,
                                color = JoviColors.TextPrimary
                            )
                            Text(
                                text = "Atur jadwal, buka aplikasi, atau baca layar",
                                style = MaterialTheme.typography.labelSmall,
                                color = JoviColors.TextSecondary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = onOpenVision,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(JoviColors.GlassFillStrong)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = "Jovi Vision",
                                tint = JoviColors.CyanAura,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = { onOpenAssistant(true) },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(JoviColors.ElectricBlue, JoviColors.NeonViolet)
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Perintah Suara",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextualHeader(
    uiState: DashboardUiState,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                JoviOrbIndicator(isActive = true, size = 38.dp)
                Column {
                    Text(
                        text = "JOVI SMART SCENE",
                        style = MaterialTheme.typography.labelSmall,
                        color = JoviColors.CyanAura
                    )
                    Text(
                        text = uiState.dateText,
                        style = MaterialTheme.typography.labelMedium,
                        color = JoviColors.TextSecondary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(JoviColors.GlassFill)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Segarkan",
                        tint = JoviColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(JoviColors.GlassFill)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Pengaturan & Izin",
                        tint = JoviColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Text(
            text = uiState.greeting,
            style = MaterialTheme.typography.displaySmall,
            color = JoviColors.TextPrimary
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusChip(
                icon = Icons.Rounded.WbSunny,
                text = uiState.weatherText,
                accent = JoviColors.WarningAmber
            )
            StatusChip(
                icon = if (uiState.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                text = "${uiState.batteryPercent}%${if (uiState.isCharging) " • Mengisi" else ""}",
                accent = if (uiState.batteryPercent <= 20) JoviColors.ErrorRose else JoviColors.SuccessEmerald
            )
        }
    }
}

@Composable
private fun StatusChip(
    icon: ImageVector,
    text: String,
    accent: Color
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(JoviColors.GlassFill)
            .border(1.dp, accent.copy(alpha = 0.35f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = JoviColors.TextPrimary
        )
    }
}

@Composable
private fun QuickActionsCard(
    onOpenVision: () -> Unit,
    onOpenGoogleHome: () -> Unit,
    onToggleTorch: () -> Unit,
    onSummarizeScreen: () -> Unit
) {
    GlassCard(
        glowAccent = JoviColors.CyanAura,
        secondaryGlowAccent = JoviColors.ElectricBlue
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pintasan Cerdas",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Jovi Vision & IoT",
                    style = MaterialTheme.typography.labelSmall,
                    color = JoviColors.CyanAura
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickShortcutTile(
                    icon = Icons.Rounded.QrCodeScanner,
                    label = "Jovi Vision",
                    accent = JoviColors.CyanAura,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenVision
                )
                QuickShortcutTile(
                    icon = Icons.Rounded.Home,
                    label = "Google Home",
                    accent = JoviColors.ElectricBlue,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenGoogleHome
                )
                QuickShortcutTile(
                    icon = Icons.Rounded.FlashlightOn,
                    label = "Senter",
                    accent = JoviColors.WarningAmber,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleTorch
                )
                QuickShortcutTile(
                    icon = Icons.Rounded.Visibility,
                    label = "Asisten",
                    accent = JoviColors.NeonViolet,
                    modifier = Modifier.weight(1f),
                    onClick = onSummarizeScreen
                )
            }
        }
    }
}

@Composable
private fun QuickShortcutTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(accent.copy(alpha = 0.10f))
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = JoviColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CalendarAndTasksCard(
    uiState: DashboardUiState,
    onConnectGoogle: () -> Unit,
    onCompleteTask: (String) -> Unit,
    onAskSchedule: () -> Unit
) {
    GlassCard(
        glowAccent = JoviColors.ElectricBlue,
        secondaryGlowAccent = JoviColors.NeonViolet
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassIconBadge(accentColor = JoviColors.ElectricBlue) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = JoviColors.ElectricBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Agenda & Google Tasks",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = uiState.googleAccountEmail ?: "Sinkronkan Google Workspace",
                            style = MaterialTheme.typography.labelSmall,
                            color = JoviColors.TextSecondary
                        )
                    }
                }

                if (uiState.isGoogleSignedIn) {
                    GlassPillButton(
                        onClick = onAskSchedule,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = JoviColors.CyanAura,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Tambah",
                            style = MaterialTheme.typography.labelSmall,
                            color = JoviColors.TextPrimary
                        )
                    }
                }
            }

            if (!uiState.isGoogleSignedIn) {
                Text(
                    text = "Hubungkan akun Google Anda agar Jovi dapat membaca rapat mendatang dan membuat jadwal otomatis via perintah suara.",
                    style = MaterialTheme.typography.bodyMedium
                )
                GlassPillButton(onClick = onConnectGoogle) {
                    Text(
                        text = "Hubungkan Google Calendar & Tasks",
                        style = MaterialTheme.typography.labelMedium,
                        color = JoviColors.TextPrimary
                    )
                }
            } else {
                if (uiState.calendarEvents.isEmpty() && uiState.tasks.isEmpty()) {
                    Text(
                        text = if (uiState.isWorkspaceLoading) {
                            "Menyinkronkan jadwal Anda..."
                        } else {
                            "Tidak ada agenda atau tugas mendesak hari ini. Nikmati waktu Anda!"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    uiState.calendarEvents.forEach { event ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(JoviColors.GlassFill)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = event.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = event.formattedTime,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = JoviColors.CyanAura
                                )
                            }
                        }
                    }

                    if (uiState.tasks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "TUGAS AKTIF",
                            style = MaterialTheme.typography.labelSmall,
                            color = JoviColors.NeonViolet
                        )
                        uiState.tasks.forEach { task ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .clickable { onCompleteTask(task.id) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, JoviColors.NeonViolet, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selesaikan",
                                        tint = JoviColors.NeonViolet.copy(alpha = 0.55f),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = JoviColors.TextPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!task.dueDate.isNullOrBlank()) {
                                    Text(
                                        text = task.dueDate,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = JoviColors.TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthAndHabitCard(
    uiState: DashboardUiState,
    onRequestHealthConnect: () -> Unit,
    onIncrementWater: () -> Unit,
    onDecrementWater: () -> Unit
) {
    val health = uiState.healthSummary
    val stepProgress = (health.stepsToday.toFloat() / health.stepGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val waterProgress = (health.waterGlasses.toFloat() / health.waterGoal.coerceAtLeast(1)).coerceIn(0f, 1f)

    GlassCard(
        glowAccent = JoviColors.SuccessEmerald,
        secondaryGlowAccent = JoviColors.CyanAura
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassIconBadge(accentColor = JoviColors.SuccessEmerald) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsWalk,
                            contentDescription = null,
                            tint = JoviColors.SuccessEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Kesehatan & Kebiasaan",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Health Connect & Hidrasi Harian",
                            style = MaterialTheme.typography.labelSmall,
                            color = JoviColors.TextSecondary
                        )
                    }
                }

                if (!health.hasPermission) {
                    GlassPillButton(
                        onClick = onRequestHealthConnect,
                        accentColor = JoviColors.SuccessEmerald,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Hubungkan",
                            style = MaterialTheme.typography.labelSmall,
                            color = JoviColors.TextPrimary
                        )
                    }
                }
            }

            // Langkah Kaki & Kalori
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${health.stepsToday} / ${health.stepGoal} langkah",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${health.activeCalories.roundToInt()} kkal",
                        style = MaterialTheme.typography.labelMedium,
                        color = JoviColors.SuccessEmerald
                    )
                }
                LinearProgressIndicator(
                    progress = { stepProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = JoviColors.SuccessEmerald,
                    trackColor = Color.White.copy(alpha = 0.08f),
                    strokeCap = StrokeCap.Round
                )
            }

            // Pelacak Minum Air Interaktif (+1 Gelas)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(JoviColors.CyanAura.copy(alpha = 0.09f))
                    .border(1.dp, JoviColors.CyanAura.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WaterDrop,
                        contentDescription = null,
                        tint = JoviColors.CyanAura,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Minum Air: ${health.waterGlasses} / ${health.waterGoal} gelas",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JoviColors.TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                        LinearProgressIndicator(
                            progress = { waterProgress },
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .width(130.dp)
                                .height(5.dp)
                                .clip(CircleShape),
                            color = JoviColors.CyanAura,
                            trackColor = Color.White.copy(alpha = 0.1f)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onDecrementWater,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Kurangi 1 gelas",
                            tint = JoviColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    GlassPillButton(
                        onClick = onIncrementWater,
                        accentColor = JoviColors.CyanAura,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Tambah 1 gelas",
                            tint = JoviColors.CyanAura,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "1 Gelas",
                            style = MaterialTheme.typography.labelSmall,
                            color = JoviColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartNotificationsCard(
    uiState: DashboardUiState,
    onOpenSettings: () -> Unit,
    onDismiss: (String) -> Unit,
    onCopyOtp: (String) -> Unit
) {
    GlassCard(
        glowAccent = JoviColors.NeonViolet,
        secondaryGlowAccent = JoviColors.OriginMagenta
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassIconBadge(accentColor = JoviColors.NeonViolet) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = JoviColors.NeonViolet,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Notifikasi Pintar",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Filter lokal OTP, paket, tagihan & perjalanan",
                            style = MaterialTheme.typography.labelSmall,
                            color = JoviColors.TextSecondary
                        )
                    }
                }

                if (!uiState.isNotificationPermissionGranted) {
                    GlassPillButton(
                        onClick = onOpenSettings,
                        accentColor = JoviColors.NeonViolet,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Aktifkan",
                            style = MaterialTheme.typography.labelSmall,
                            color = JoviColors.TextPrimary
                        )
                    }
                }
            }

            if (!uiState.isNotificationPermissionGranted) {
                Text(
                    text = "Izinkan Akses Notifikasi agar Jovi AI dapat menangkap kode OTP, status kurir, dan pengingat tagihan secara lokal tanpa dikirim ke server.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else if (uiState.smartNotifications.isEmpty()) {
                Text(
                    text = "Belum ada notifikasi penting yang tertangkap. Kode OTP, resi paket, atau jadwal tiket akan dirangkum otomatis di sini.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                uiState.smartNotifications.take(4).forEach { notif ->
                    val badgeColor = when (notif.category) {
                        NotificationCategory.OTP -> JoviColors.CyanAura
                        NotificationCategory.DELIVERY -> JoviColors.WarningAmber
                        NotificationCategory.TRAVEL -> JoviColors.ElectricBlue
                        NotificationCategory.BILL -> JoviColors.OriginMagenta
                        else -> JoviColors.NeonViolet
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(JoviColors.GlassFill)
                            .border(1.dp, badgeColor.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = notif.category.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor
                                )
                                Text(
                                    text = "• ${notif.appName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JoviColors.TextMuted
                                )
                            }
                            Text(
                                text = notif.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = notif.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (!notif.otpCode.isNullOrBlank()) {
                                GlassPillButton(
                                    onClick = { onCopyOtp(notif.otpCode) },
                                    accentColor = JoviColors.CyanAura,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        tint = JoviColors.CyanAura,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Salin OTP: ${notif.otpCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = JoviColors.TextPrimary
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { onDismiss(notif.id) },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup",
                                tint = JoviColors.TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun openGoogleHomeOrFallback(context: Context) {
    val homePkg = "com.google.android.apps.chromecast.app"
    val launchIntent = context.packageManager.getLaunchIntentForPackage(homePkg)
    if (launchIntent != null) {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
    } else {
        Toast.makeText(
            context,
            "Aplikasi Google Home belum terinstal. Membuka halaman unduhan.",
            Toast.LENGTH_SHORT
        ).show()
        val playIntent = Intent(
            Intent.ACTION_VIEW,
            android.net.Uri.parse("https://play.google.com/store/apps/details?id=$homePkg")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(playIntent) }
    }
}