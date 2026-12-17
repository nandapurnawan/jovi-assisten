package com.novaai.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.novaai.app.core.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ChatScreen(state: NovaState) {
    val context = LocalContext.current
    var input by remember { mutableStateOf(state.chatDraft) }
    var attachment by remember { mutableStateOf<Attachment?>(null) }
    var consent by remember { mutableStateOf(false) }
    val attachPicker = rememberAttachmentPicker(state) { attachment = it; consent = false }
    LaunchedEffect(Unit) { state.chatDraft = "" }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) { input = spoken; state.logActivity("Suara: $spoken") }
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchVoice(voiceLauncher) else state.toast = "Izin mikrofon ditolak, input suara tidak bisa dipakai."
    }

    LaunchedEffect(state.chat.size, state.streamingText) {
        val total = state.chat.size + if (state.streamingText != null) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                ScreenTitle("Obrolan", if (state.aiUsable())
                    "${Providers.preset(state.provider.providerId).name} • ${state.provider.model}"
                else "Mode lokal — perintah lokal tetap jalan")
            }
            TextButton(onClick = {
                state.scope.launch(kotlinx.coroutines.Dispatchers.IO) { state.dao.clearChat(); state.refresh() }
            }) { Text("Hapus riwayat") }
        }
        LazyColumn(
            state = listState, modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 10.dp),
        ) {
            if (state.chat.isEmpty()) {
                item {
                    NovaCard {
                        Text("Halo, aku Jovi Mate ✦", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(CommandParser.helpText, fontSize = 13.sp)
                    }
                }
            }
            items(state.chat) { msg ->
                val mine = msg.role == "user"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Column(
                        Modifier.fillMaxWidth(0.86f).clip(RoundedCornerShape(20.dp))
                            .background(if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                            .padding(13.dp)
                    ) {
                        if (mine) Text(msg.content, fontSize = 15.sp, color = MaterialTheme.colorScheme.onPrimary)
                        else MarkdownText(msg.content)
                        if (!mine) {
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Salin", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { copyText(context, msg.content); state.toast = "Disalin" }.padding(4.dp))
                                Text("Bagikan", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { shareText(context, msg.content) }.padding(4.dp))
                                Text("Dengarkan", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable {
                                        val was = state.ttsEnabled; state.ttsEnabled = true; state.speak(msg.content); state.ttsEnabled = was
                                    }.padding(4.dp))
                                Text("Ulangi", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { state.regenerate() }.padding(4.dp))
                            }
                        }
                    }
                }
            }
            state.streamingText?.let { partial ->
                item {
                    Row(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.fillMaxWidth(0.86f).clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surface).padding(13.dp)
                        ) { Text(partial.ifEmpty { "…" }, fontSize = 14.sp) }
                    }
                }
            }
            if (state.busy && state.streamingText == null) {
                item { Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp)); Text("Jovi Mate sedang berpikir…", fontSize = 13.sp)
                } }
            }
        }
        val lastAssistant = state.chat.lastOrNull { it.role == "assistant" }?.content ?: ""
        if (lastAssistant.isNotBlank() && !state.busy) {
            Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Suggestions.followUps(lastAssistant).take(3).forEach { f ->
                    AssistChip(onClick = { state.sendChat(f) }, label = { Text(f, fontSize = 11.sp) })
                }
            }
        }
        attachment?.let { att ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📎 ${att.name}", fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { attachment = null }) { Text("Hapus") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(consent, { consent = it })
                Text("Setuju lampiran dikirim ke ${Providers.preset(state.provider.providerId).name}" +
                    if (att.imageDataUrl != null) " (gambar dijawab hanya bila model AI mendukung penglihatan gambar)." else ".",
                    fontSize = 11.sp, modifier = Modifier.weight(1f))
            }
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        ) {
            Row(
                Modifier.padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    input, { input = it }, Modifier.weight(1f),
                    placeholder = {
                        Text("Ketik atau tekan mic untuk bicara", fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    maxLines = 4,
                )
                IconButton(onClick = {
                    state.ttsEnabled = !state.ttsEnabled
                    state.prefs.setCapabilityEnabled("bacakan_jawaban", state.ttsEnabled)
                    if (!state.ttsEnabled) state.stopSpeaking()
                    state.toast = if (state.ttsEnabled) "Suara jawaban: nyala" else "Suara jawaban: mati"
                }) { Text(if (state.ttsEnabled) "🔊" else "🔇", fontSize = 17.sp) }
                IconButton(onClick = {
                    if (!state.prefs.capabilityEnabled("suara")) {
                        state.toast = "Kemampuan Asisten Suara sedang mati. Nyalakan lagi di Kemampuan ya."
                        state.open(Page.SKILLS)
                    } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                        launchVoice(voiceLauncher)
                    else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text("🎙", fontSize = 19.sp) }
                if (input.isNotBlank() || attachment != null) {
                    Button(
                        onClick = {
                            val att = attachment
                            if (att != null && !consent) {
                                state.toast = "Centang persetujuan dulu sebelum lampiran dikirim ke layanan AI."
                            } else if (input.isNotBlank() || att != null) {
                                val prompt = when {
                                    att?.docText != null -> "${input.ifBlank { "Ringkas dokumen terlampir." }}\n\nDOKUMEN (${att.name}):\n${att.docText.take(30000)}"
                                    else -> input.ifBlank { "Jelaskan gambar ini." }
                                }
                                state.sendChat(prompt, imageDataUrl = att?.imageDataUrl)
                                input = ""; attachment = null; consent = false
                            }
                        },
                        enabled = !state.busy, shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) { Text("➤") }
                } else {
                    IconButton(onClick = {
                        if (!state.prefs.capabilityEnabled("lampiran")) {
                            state.toast = "Kemampuan Lampiran sedang mati. Nyalakan lagi di Kemampuan ya."
                            state.open(Page.SKILLS)
                        } else attachPicker.launch(arrayOf("image/*", "text/*", "application/pdf",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                    }) { Text("＋", fontSize = 20.sp) }
                }
            }
        }
    }
}

private fun launchVoice(launcher: androidx.activity.result.ActivityResultLauncher<Intent>) {
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Bicara sekarang…")
    }
    try { launcher.launch(intent) } catch (e: Exception) { /* tidak ada layanan speech di HP */ }
}

@Composable
fun AgentScreen(state: NovaState) {
    var manualText by remember { mutableStateOf("") }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 18.dp),
    ) {
        item { ScreenTitle("Alat Bantu", "AI hanya memakai alat bantu yang aktif; tindakan penting selalu minta konfirmasimu") }
        item {
            NovaCard {
                Text(if (state.aiUsable()) "Tindakan AI aktif lewat ${Providers.preset(state.provider.providerId).name}."
                     else "Tindakan AI belum aktif (pasang kunci AI di Pengaturan). Perintah lokal di bawah tetap jalan.",
                    fontSize = 13.sp)
            }
        }
        items(ToolRegistry.tools) { tool ->
            var enabled by remember(tool.id) { mutableStateOf(state.prefs.toolEnabled(tool.id)) }
            NovaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tool.name, fontWeight = FontWeight.Bold)
                        Text(tool.description, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                        Text("${tool.permissionLabel}${if (tool.sensitive) " • konfirmasi wajib" else " • langsung"}",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    Switch(checked = enabled, onCheckedChange = {
                        enabled = it; state.prefs.setToolEnabled(tool.id, it)
                        val capId = when (tool.id) {
                            "buat_catatan" -> "catatan"
                            "buat_pengingat", "tambah_jadwal", "tambah_tugas" -> "pengingat"
                            "buka_aplikasi" -> "buka_aplikasi"
                            "cari_data" -> "cari_data"
                            "simpan_memori" -> "ingatan"
                            "kontrol_perangkat" -> "kontrol_perangkat"
                            else -> null
                        }
                        if (capId != null) state.prefs.setCapabilityEnabled(capId, it)
                    })
                }
            }
        }
        item {
            NovaCard {
                Text("Jalankan perintah lokal manual", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(manualText, { manualText = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("cth: catat rapat besok / buka Telegram") },
                    shape = RoundedCornerShape(16.dp), singleLine = true)
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    if (manualText.isNotBlank()) { state.sendChat(manualText); manualText = ""; state.open(Page.CHAT) }
                }) { Text("Jalankan") }
            }
        }
        item { Text("Riwayat alat bantu", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        if (state.toolRuns.isEmpty()) {
            item { Text("Belum ada alat bantu yang dijalankan.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
        } else {
            items(state.toolRuns.take(15)) { run ->
                Column {
                    Text("${ToolRegistry.byId(run.toolId)?.name ?: run.toolId} — ${run.detail}", fontSize = 13.sp)
                    Text(SimpleDateFormat("d MMM HH:mm", Locale("id", "ID")).format(Date(run.createdAt)),
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                }
            }
        }
    }
}
