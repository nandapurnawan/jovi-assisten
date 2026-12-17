package com.novaai.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.novaai.app.core.*
import com.novaai.app.data.*
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

/**
 * v8: hitam AMOLED pekat sebagai bawaan, kartu kaca semi-transparan
 * bertepi gradasi biru elektrik ke ungu neon, gelombang cahaya di bawah.
 * Mode terang tetap ada: latar lavender sangat pucat, kartu putih membulat.
 * Tanpa aset/logo resmi pihak mana pun.
 */

@Composable
private fun SuggestionCard(label: String, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Card(
        Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.72f else 0.92f)),
        border = if (dark) BorderStroke(1.dp, NovaGlassBorder) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("✦", color = NovaSparkle, fontSize = 15.sp)
            Spacer(Modifier.width(10.dp))
            Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("→", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
        }
    }
}

/** Composer pill putih: tulis / mic / tambah, tombol kirim biru saat ada teks. */
@Composable
fun ComposerPill(
    placeholder: String,
    onSend: (String) -> Unit,
    onPlus: () -> Unit,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) input = spoken
        }
    }
    fun launchVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Bicara sekarang…")
        }
        try { voiceLauncher.launch(intent) }
        catch (e: Exception) { /* tidak ada layanan suara di HP ini */ }
    }
    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchVoice()
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(
            alpha = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) 0.82f else 0.95f),
        border = if (MaterialTheme.colorScheme.background.luminance() < 0.5f)
            BorderStroke(1.dp, NovaGlassBorder) else null,
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                value = input, onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(placeholder, fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                maxLines = 3, enabled = enabled,
            )
            IconButton(onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) launchVoice()
                else micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }) { Text("🎙", fontSize = 19.sp) }
            if (input.isNotBlank()) {
                Button(
                    onClick = { onSend(input.trim()); input = "" },
                    enabled = enabled, shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) { Text("➤") }
            } else {
                IconButton(onClick = onPlus) {
                    Text("＋", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
fun BerandaV7Screen(state: NovaState) {
    val context = LocalContext.current
    var refreshTick by remember { mutableStateOf(0) }
    var resultDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var plusOpen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { state.refresh() }
    val readOn = remember(refreshTick) { ScreenContextService.isEnabled(context) }
    val overlayOn = remember(refreshTick) { PermissionChecks.canDrawOverlays(context) }
    val notifOn = remember(refreshTick) { PermissionChecks.notificationAccessEnabled(context) }
    val edgeOn = remember(refreshTick) { state.prefs.edgeEnabled }
    val lastText = state.screenScans.firstOrNull()?.text ?: state.prefs.lastScreenText
    val groups = remember(state.notifications) {
        TodayNotificationGroups.groups(state.notifications.map {
            NotifSummary(
                NotifCategory.entries.firstOrNull { c -> c.name == it.category } ?: NotifCategory.LAIN,
                it.app, it.title, it.text, it.atMillis)
        })
    }
    val suggestions = HomeSuggestions.pick(
        hasScreenText = lastText.isNotBlank(),
        aiReady = state.aiUsable(),
        readScreenOn = readOn,
        notificationCount = state.notifications.size,
        reminderCount = state.reminders.size,
    )

    fun runSuggestion(actionId: String) {
        when (actionId) {
            "ringkas_layar" -> {
                if (!state.prefs.capabilityEnabled("ringkas_layar")) {
                    state.toast = "Kemampuan Ringkas Layar sedang mati. Nyalakan lagi di Kemampuan ya."
                    state.open(Page.SKILLS)
                } else if (state.aiUsable()) {
                    state.goMain(MainTab.ASISTEN)
                    state.sendChat("Ringkas teks layar ini menjadi 3 poin singkat:\n\n$lastText")
                } else resultDialog = "Ringkas Layar" to ExtractiveSummary.format(lastText)
            }
            "balas_pesan" -> {
                if (!state.prefs.capabilityEnabled("balas_pesan")) {
                    state.toast = "Kemampuan Draf Balas Pesan sedang mati. Nyalakan lagi di Kemampuan ya."
                    state.open(Page.SKILLS)
                } else if (state.aiUsable()) {
                    state.goMain(MainTab.ASISTEN)
                    state.sendChat("Buatkan draf balasan sopan untuk pesan di layar ini. Tulis drafnya saja:\n\n$lastText")
                } else resultDialog = "Draf Balasan" to ReplyDraft.draft(lastText, state.prefs.answerStyle)
            }
            "aktifkan_baca_layar" -> openReadScreenSettings(context, state)
            "pasang_kunci" -> state.goMain(MainTab.PENGATURAN)
            "lihat_notifikasi" -> resultDialog = "Notifikasi Hari Ini" to
                if (groups.isEmpty()) "Belum ada notifikasi penting hari ini."
                else groups.joinToString("\n\n") { g ->
                    g.header() + "\n" + g.items.take(5).joinToString("\n") {
                        "• " + it.text.ifBlank { it.title }
                    }
                }
            "lihat_pengingat" -> resultDialog = "Pengingat Terdekat" to
                state.reminders.take(5).joinToString("\n") {
                    "• " + SimpleDateFormat("EEEE HH:mm", Locale("id", "ID"))
                        .format(Date(it.atMillis)) + " — " + it.text
                }.ifBlank { "Belum ada pengingat mendatang." }
            "pindai_gambar" -> state.open(Page.VISION)
            "buat_pengingat" -> {
                state.chatDraft = "ingatkan 30 menit lagi minum"
                state.goMain(MainTab.ASISTEN)
            }
            "cari_data" -> state.open(Page.SEARCH)
            else -> state.open(Page.SKILLS)
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 12.dp),
        ) {
            item {
                // Top bar minimal: menu + nama asisten kiri, fungsi kanan.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("☰", fontSize = 20.sp,
                        modifier = Modifier.clip(CircleShape)
                            .clickable { state.open(Page.SKILLS) }.padding(6.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Jovi Mate", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text("⌕", fontSize = 20.sp,
                        modifier = Modifier.clip(CircleShape)
                            .clickable { state.open(Page.SEARCH) }.padding(6.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("⚙", fontSize = 19.sp,
                        modifier = Modifier.clip(CircleShape)
                            .clickable { state.goMain(MainTab.PENGATURAN) }.padding(6.dp))
                }
                Spacer(Modifier.height(26.dp))
                Text(
                    Greeting.forHour(Greeting.currentHour(), state.prefs.userName),
                    fontSize = 30.sp, fontWeight = FontWeight.Bold,
                )
                Text(
                    HomeSuggestions.subtitle(state.aiUsable(),
                        state.notifications.size, state.reminders.size) +
                        " • " + Greeting.nowText() + batteryText(context),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    suggestions.forEach { s -> SuggestionCard(s.label) { runSuggestion(s.actionId) } }
                }
            }
            item {
                NovaCard {
                    Text("Kesiapan Jovi Mate", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        if (state.aiUsable()) "AI siap dipakai. Perintah lokal juga selalu bisa."
                        else "Mode lokal siap. Pasang kunci AI di Pengaturan bila mau obrolan penuh.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    ReadyRow("Izin Baca Layar", "Supaya Jovi Mate bisa membaca teks layar saat kamu memintanya.", readOn,
                        if (readOn) "Lihat" else "Aktifkan") { openReadScreenSettings(context, state) }
                    Spacer(Modifier.height(10.dp))
                    ReadyRow("Tampil di Atas Aplikasi", "Supaya tombol tepi dan lembar bantuan muncul di atas aplikasi lain.", overlayOn,
                        if (overlayOn) "Lihat" else "Aktifkan") { openOverlaySettings(context, state) }
                    Spacer(Modifier.height(10.dp))
                    ReadyRow("Ringkasan Notifikasi", "Supaya notifikasi penting diringkas di sini, tersimpan di HP saja.", notifOn,
                        if (notifOn) "Lihat" else "Aktifkan") { openNotificationSettings(context, state) }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Tombol tepi melayang", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(if (edgeOn) "Menyala di tepi ${state.prefs.edgeSide}. Ketuk bilahnya untuk membuka bantuan."
                                 else "Bilah tipis di tepi layar untuk membuka bantuan cepat.",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = edgeOn, onCheckedChange = { on ->
                            if (on && !PermissionChecks.canDrawOverlays(context)) {
                                state.toast = "Aktifkan dulu izin Tampil di Atas Aplikasi."
                                openOverlaySettings(context, state)
                            } else {
                                state.prefs.setCapabilityEnabled("tombol_tepi", on)
                                if (on) EdgeOverlayService.start(context) else EdgeOverlayService.stop(context)
                                refreshTick++
                            }
                        })
                    }
                    TextButton(onClick = { refreshTick++; state.refresh() }) { Text("Periksa lagi") }
                }
            }
            item {
                NovaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Ringkasan Notifikasi Hari Ini", fontWeight = FontWeight.Bold, fontSize = 16.sp,
                            modifier = Modifier.weight(1f))
                        if (state.notifications.isNotEmpty()) {
                            TextButton(onClick = {
                                state.scope.launch(Dispatchers.IO) {
                                    state.dao.clearNotifications(); state.prefs.clearNotifSummaries()
                                    withContext(Dispatchers.Main) { state.refresh() }
                                }
                            }) { Text("Hapus riwayat") }
                        }
                    }
                    when {
                        !state.prefs.capabilityEnabled("notifikasi_ringkas") ->
                            Text("Kemampuan Ringkasan Notifikasi sedang mati, jadi notifikasi baru tidak diringkas. " +
                                "Nyalakan lagi di Kemampuan ya.", fontSize = 13.sp)
                        !notifOn -> {
                            Text("Aktifkan Ringkasan Notifikasi di atas, lalu notifikasi penting akan diringkas di sini.",
                                fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { openNotificationSettings(context, state) },
                                shape = RoundedCornerShape(20.dp)) { Text("Aktifkan") }
                        }
                        groups.isEmpty() -> Text("Belum ada notifikasi penting hari ini.", fontSize = 13.sp)
                        else -> groups.forEach { g ->
                            Spacer(Modifier.height(8.dp))
                            Text(g.header() + " notifikasi", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            g.items.take(3).forEach { item ->
                                Text("• " + item.text.ifBlank { item.title }, fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                            }
                        }
                    }
                }
            }
            item {
                NovaCard {
                    Text("Pindai Layar Terakhir", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    if (lastText.isBlank()) {
                        Text("Belum ada. Buka aplikasi lain, ketuk tombol tepi, atau pindai gambar di bawah.",
                            fontSize = 13.sp)
                    } else {
                        Text(lastText.take(500), fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { state.goMain(MainTab.ASISTEN) }, shape = RoundedCornerShape(20.dp)) {
                                Text("Tanya tentang ini")
                            }
                            OutlinedButton(onClick = { copyText(context, lastText); state.toast = "Teks disalin." },
                                shape = RoundedCornerShape(20.dp)) { Text("Salin") }
                        }
                    }
                    if (state.screenScans.size > 1) {
                        Spacer(Modifier.height(10.dp))
                        Text("Riwayat pindai", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        state.screenScans.take(5).forEach { scan ->
                            Text("• " + SimpleDateFormat("d MMM HH:mm", Locale("id", "ID")).format(Date(scan.atMillis)) +
                                " — " + scan.text.replace("\n", " ").take(90), fontSize = 12.sp)
                        }
                    }
                }
            }
            item { ContextCards(state, lastText) }
            item {
                Text("Bantuan cepat", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(8.dp))
                val actions = listOf(
                    "▣" to ("Pindai Gambar" to Page.VISION),
                    "☰" to ("Dokumen" to Page.FILES),
                    "✎" to ("Catatan & Ingatan" to Page.MEMORY),
                    "🎙" to ("Perekam Cerdas" to Page.RECORDER),
                    "⌕" to ("Cari" to Page.SEARCH),
                    "🎙" to ("Asisten Suara" to Page.VOICE),
                    "⚙" to ("Alat Bantu" to Page.AGENT),
                    "❋" to ("Kemampuan" to Page.SKILLS),
                )
                actions.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                        row.forEach { (glyph, labelPage) ->
                            NovaCard(Modifier.weight(1f).clickable { state.open(labelPage.second) }) {
                                Text(glyph, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
                                Text(labelPage.first, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            item { HomeCardsV6(state) }
        }
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            ComposerPill(
                placeholder = "Ketik atau tekan mic untuk bicara",
                onSend = { text -> state.goMain(MainTab.ASISTEN); state.sendChat(text) },
                onPlus = { plusOpen = true },
            )
        }
    }
    if (plusOpen) {
        AlertDialog(
            onDismissRequest = { plusOpen = false },
            title = { Text("Mau menambahkan apa?") },
            text = {
                Column {
                    listOf(
                        "Pindai gambar atau kode" to Page.VISION,
                        "Dokumen" to Page.FILES,
                        "Perekam cerdas" to Page.RECORDER,
                        "Kemampuan" to Page.SKILLS,
                    ).forEach { (label, page) ->
                        Text(label, fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { plusOpen = false; state.open(page) }
                                .padding(vertical = 10.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { plusOpen = false }) { Text("Tutup") } },
        )
    }
    resultDialog?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { resultDialog = null },
            title = { Text(title) },
            text = { Text(body, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = { copyText(context, body); state.toast = "Disalin." }) { Text("Salin") }
            },
            dismissButton = { TextButton(onClick = { resultDialog = null }) { Text("Tutup") } },
        )
    }
}

/** Halaman Kemampuan: cari, saring kategori, sakelar nyata per kemampuan. */
@Composable
fun KemampuanScreen(state: NovaState) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Semua") }
    var tick by remember { mutableStateOf(0) }
    val filtered = CapabilityCatalog.filter(query, category)
    val activeCount = remember(tick) {
        CapabilityCatalog.capabilities.count { state.prefs.capabilityEnabled(it.id) }
    }

    fun setCapability(cap: CapabilityDef, on: Boolean) {
        if (cap.id == "tombol_tepi") {
            if (on && !PermissionChecks.canDrawOverlays(context)) {
                state.toast = "Aktifkan dulu izin Tampil di Atas Aplikasi."
                openOverlaySettings(context, state)
                return
            }
            state.prefs.setCapabilityEnabled(cap.id, on)
            if (on) EdgeOverlayService.start(context) else EdgeOverlayService.stop(context)
        } else {
            state.prefs.setCapabilityEnabled(cap.id, on)
            if (cap.id == "bacakan_jawaban") {
                state.ttsEnabled = on
                if (!on) state.stopSpeaking()
            }
        }
        tick++
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 18.dp),
    ) {
        item {
            Text("Kemampuan", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(
                "Kemampuan bawaan membantu Jovi Mate bekerja lebih tepat. " +
                    "Matikan yang tidak kamu pakai — sakelarnya benar-benar menonaktifkan kemampuan itu.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("⌕", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextField(
                        value = query, onValueChange = { query = it },
                        modifier = Modifier.weight(1f), singleLine = true,
                        placeholder = {
                            Text("Cari kemampuan", fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                    if (query.isNotEmpty()) {
                        Text("✕", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clip(CircleShape)
                                .clickable { query = "" }.padding(8.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CapabilityCatalog.categories.forEach { cat ->
                    val selected = category == cat
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { category = cat }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(cat, fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Total ${CapabilityCatalog.capabilities.size} kemampuan, $activeCount aktif",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (filtered.isEmpty()) {
            item {
                NovaCard {
                    Text("✦", fontSize = 20.sp, color = NovaSparkle)
                    Spacer(Modifier.height(6.dp))
                    Text("Tidak ada kemampuan yang cocok dengan \"$query\" di kategori $category.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(filtered) { cap ->
            val enabled = remember(tick, cap.id) { state.prefs.capabilityEnabled(cap.id) }
            NovaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) { Text(cap.glyph, fontSize = 17.sp, color = MaterialTheme.colorScheme.primary) }
                    Spacer(Modifier.width(10.dp))
                    Text(cap.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("Bawaan", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { setCapability(cap, it) })
                }
                Spacer(Modifier.height(8.dp))
                Text(cap.description, fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (cap.page != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        enabled = enabled, shape = RoundedCornerShape(20.dp),
                        onClick = {
                            when (cap.page) {
                                "VISION" -> state.open(Page.VISION)
                                "RECORDER" -> state.open(Page.RECORDER)
                                "FILES" -> state.open(Page.FILES)
                                "SEARCH" -> state.open(Page.SEARCH)
                                "VOICE" -> state.open(Page.VOICE)
                                "MEMORY" -> state.open(Page.MEMORY)
                                else -> state.goMain(MainTab.HOME)
                            }
                        },
                    ) { Text("Buka") }
                }
            }
        }
    }
}

@Composable
fun PengaturanV7Screen(state: NovaState) {
    val context = LocalContext.current
    var providerId by remember { mutableStateOf(state.provider.providerId) }
    var baseUrl by remember { mutableStateOf(state.provider.baseUrl) }
    var model by remember { mutableStateOf(state.provider.model) }
    var apiKey by remember { mutableStateOf("") }
    var webhook by remember { mutableStateOf(state.prefs.webhookUrl) }
    var style by remember { mutableStateOf(state.prefs.answerStyle) }
    var edgeSide by remember { mutableStateOf(state.prefs.edgeSide) }
    var edgeY by remember { mutableStateOf(state.prefs.edgeY) }
    var edgeOn by remember { mutableStateOf(state.prefs.edgeEnabled) }
    var status by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableStateOf(0) }
    var providerOpen by remember { mutableStateOf(false) }

    val choices = listOf(
        "gemini" to "Google Gemini",
        "openai" to "OpenAI",
        "openrouter" to "OpenRouter",
        "custom" to "Layanan lain yang sejenis",
        "webhook" to "n8n milikku",
    )
    val selectedLabel = choices.firstOrNull { it.first == providerId }?.second ?: providerId

    fun saveAll() {
        val s = ProviderSettings(providerId, baseUrl.trim(), model.trim())
        state.prefs.saveProvider(s); state.provider = s
        if (apiKey.isNotBlank()) { state.secrets.put("provider_key", apiKey.trim()); apiKey = "" }
        state.prefs.webhookUrl = webhook.trim()
        state.prefs.answerStyle = style
        state.hasKey = state.secrets.has("provider_key")
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 18.dp),
    ) {
        item { ScreenTitle("Pengaturan", "Penyedia AI, gaya jawaban, tombol melayang, tampilan, dan privasi.") }
        item { SectionLabel("Pilih penyedia AI") }
        item {
            NovaCard {
                Row(
                    Modifier.fillMaxWidth().clickable { providerOpen = !providerOpen }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Daftar penyedia", fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(selectedLabel, fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text("⇕", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (providerOpen) {
                    Spacer(Modifier.height(6.dp))
                    choices.forEach { (id, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable {
                                providerId = id; providerOpen = false
                                val preset = Providers.presets.firstOrNull { it.id == id }
                                if (preset != null && preset.baseUrl.isNotBlank()) baseUrl = preset.baseUrl
                                if (preset != null && preset.defaultModel.isNotBlank()) model = preset.defaultModel
                            }.padding(vertical = 4.dp)) {
                            RadioButton(selected = providerId == id, onClick = {
                                providerId = id; providerOpen = false
                                val preset = Providers.presets.firstOrNull { it.id == id }
                                if (preset != null && preset.baseUrl.isNotBlank()) baseUrl = preset.baseUrl
                                if (preset != null && preset.defaultModel.isNotBlank()) model = preset.defaultModel
                            })
                            Text(label, fontSize = 15.sp)
                        }
                    }
                }
                if (providerId == "custom") {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(baseUrl, { baseUrl = it }, Modifier.fillMaxWidth(),
                        label = { Text("Alamat layanan") }, shape = RoundedCornerShape(20.dp), singleLine = true)
                    Text("Alamat layanan lain yang cara pakainya sejenis dengan OpenAI.",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (providerId == "webhook") {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(webhook, { webhook = it }, Modifier.fillMaxWidth(),
                        label = { Text("Alamat n8n") }, shape = RoundedCornerShape(20.dp), singleLine = true)
                    Text("Jovi Mate mengirim pertanyaanmu ke alamat penerima di alur n8n kamu dan menampilkan balasannya.",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (providerId != "webhook") {
            item { SectionLabel("Masukkan kunci AI") }
            item {
                NovaCard {
                    OutlinedTextField(apiKey, { apiKey = it }, Modifier.fillMaxWidth(),
                        label = { Text(if (state.hasKey) "Kunci AI (sudah tersimpan, isi untuk mengganti)" else "Kunci AI") },
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(20.dp), singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Catatan keamanan: kunci AI hanya dimasukkan di sini dan disimpan aman " +
                            "hanya di HP ini. Kunci tidak pernah dikirim ke mana pun selain penyedia " +
                            "pilihanmu, dan ikut terhapus bila kamu menghapus data aplikasi. " +
                            "Jangan kirim kunci lewat obrolan.",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { SectionLabel("Pilih model") }
            item {
                NovaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Daftar model", fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(model.ifBlank { "Belum dipilih" }, fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(),
                        label = { Text("Nama model") }, shape = RoundedCornerShape(20.dp), singleLine = true)
                    val presetModel = Providers.presets.firstOrNull { it.id == providerId }?.defaultModel
                    if (!presetModel.isNullOrBlank() && presetModel != model) {
                        Spacer(Modifier.height(8.dp))
                        FilterChip(selected = false, onClick = { model = presetModel },
                            label = { Text("Pakai $presetModel") }, shape = RoundedCornerShape(20.dp))
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    saveAll()
                    status = if (state.aiConfigured()) "Tersimpan. AI siap dicoba di tab Asisten."
                             else "Tersimpan. Lengkapi kunci AI atau alamat n8n supaya AI bisa dipakai."
                }, shape = RoundedCornerShape(20.dp)) { Text("Simpan") }
                OutlinedButton(enabled = !testing, shape = RoundedCornerShape(20.dp), onClick = {
                    saveAll(); testing = true; status = "Memeriksa…"
                    state.scope.launch {
                        status = try {
                            if (providerId == "webhook") {
                                withContext(Dispatchers.IO) {
                                    WebhookClient(webhook.trim()).chat("Jawab singkat.", "Halo", style)
                                }
                                "Terhubung. n8n membalas dengan baik."
                            } else {
                                val key = state.secrets.get("provider_key")
                                if (key.isNullOrBlank()) "Belum ada kunci AI."
                                else withContext(Dispatchers.IO) { AiClient(state.provider, key).testConnection() }
                            }
                        } catch (e: Exception) {
                            (e as? IllegalStateException)?.message?.takeIf { it.isNotBlank() }
                                ?: "Belum bisa terhubung. Periksa alamat dan kuncinya."
                        }
                        testing = false
                    }
                }) { Text(if (testing) "Memeriksa…" else "Periksa") }
                if (state.hasKey) TextButton(onClick = {
                    state.secrets.remove("provider_key"); state.hasKey = false
                    status = "Kunci AI dihapus. Mode lokal tetap bisa dipakai."
                }) { Text("Hapus kunci") }
            }
            status?.let { Spacer(Modifier.height(8.dp)); Text(it, fontSize = 13.sp) }
        }
        item { SectionLabel("Gaya jawaban") }
        item {
            NovaCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SANTAI" to "Santai", "FORMAL" to "Formal", "SINGKAT" to "Singkat").forEach { (s, label) ->
                        FilterChip(selected = style == s, onClick = { style = s; state.prefs.answerStyle = s },
                            label = { Text(label) }, shape = RoundedCornerShape(20.dp))
                    }
                }
            }
        }
        item { SectionLabel("Tombol melayang") }
        item {
            NovaCard {
                Text("Bilah tipis di tepi layar. Ketuk untuk membuka bantuan, geser untuk memindah tingginya.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Nyalakan tombol tepi", Modifier.weight(1f), fontSize = 15.sp)
                    Switch(checked = edgeOn, onCheckedChange = { on ->
                        if (on && !PermissionChecks.canDrawOverlays(context)) {
                            state.toast = "Aktifkan dulu izin Tampil di Atas Aplikasi."
                            openOverlaySettings(context, state)
                        } else {
                            edgeOn = on; state.prefs.setCapabilityEnabled("tombol_tepi", on)
                            if (on) EdgeOverlayService.start(context) else EdgeOverlayService.stop(context)
                        }
                    })
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("kiri", "kanan").forEach { side ->
                        FilterChip(selected = edgeSide == side, onClick = {
                            edgeSide = side; state.prefs.edgeSide = side
                            if (edgeOn) { EdgeOverlayService.stop(context); EdgeOverlayService.start(context) }
                        }, label = { Text("Tepi $side") }, shape = RoundedCornerShape(20.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Posisi tombol", fontSize = 14.sp)
                Slider(value = edgeY, onValueChange = { edgeY = it },
                    onValueChangeFinished = {
                        state.prefs.edgeY = edgeY
                        if (edgeOn) { EdgeOverlayService.stop(context); EdgeOverlayService.start(context) }
                    }, valueRange = 0.08f..0.85f)
            }
        }
        item { SectionLabel("Tampilan") }
        item {
            NovaCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = state.darkMode == null,
                        onClick = { state.darkMode = null; state.prefs.darkMode = null },
                        label = { Text("Ikut HP") }, shape = RoundedCornerShape(20.dp))
                    FilterChip(selected = state.darkMode == false,
                        onClick = { state.darkMode = false; state.prefs.darkMode = false },
                        label = { Text("Terang") }, shape = RoundedCornerShape(20.dp))
                    FilterChip(selected = state.darkMode == true,
                        onClick = { state.darkMode = true; state.prefs.darkMode = true },
                        label = { Text("Gelap AMOLED") }, shape = RoundedCornerShape(20.dp))
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bacakan jawaban", Modifier.weight(1f), fontSize = 15.sp)
                    Switch(checked = state.ttsEnabled, onCheckedChange = {
                        state.ttsEnabled = it; state.prefs.setCapabilityEnabled("bacakan_jawaban", it)
                        if (!it) state.stopSpeaking()
                    })
                }
            }
        }
        item { SectionLabel("Izin & privasi") }
        item {
            NovaCard {
                Text("Semua izin ini pilihanmu. Jovi Mate tidak membaca layar atau notifikasi diam-diam.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                ReadyRow("Izin Baca Layar", "Hanya saat kamu membuka bantuan dan memintanya.",
                    remember(refreshTick) { ScreenContextService.isEnabled(context) }, "Atur") {
                    openReadScreenSettings(context, state)
                }
                Spacer(Modifier.height(10.dp))
                ReadyRow("Tampil di Atas Aplikasi", "Untuk tombol tepi dan lembar bantuan.",
                    remember(refreshTick) { PermissionChecks.canDrawOverlays(context) }, "Atur") {
                    openOverlaySettings(context, state)
                }
                Spacer(Modifier.height(10.dp))
                ReadyRow("Ringkasan Notifikasi", "Diringkas dan disimpan di HP saja.",
                    remember(refreshTick) { PermissionChecks.notificationAccessEnabled(context) }, "Atur") {
                    openNotificationSettings(context, state)
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { refreshTick++ }) { Text("Periksa lagi") }
                Spacer(Modifier.height(8.dp))
                Text("• Obrolan, catatan, ingatan, pindai, dan ringkasan notifikasi tersimpan di HP ini.\n" +
                    "• Isi layar dan notifikasi tidak dikirim ke AI kecuali kamu menekan tombol aksinya.\n" +
                    "• Tindakan penting dari AI selalu minta persetujuanmu dulu.",
                    fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { state.open(Page.PERMISSIONS) }, shape = RoundedCornerShape(20.dp)) {
                        Text("Panduan izin")
                    }
                    OutlinedButton(onClick = { confirmWipe = true }, shape = RoundedCornerShape(20.dp)) {
                        Text("Hapus semua data")
                    }
                }
            }
        }
        item { SectionLabel("Fitur lain") }
        item {
            NovaCard {
                val rows = listOf(
                    "Kemampuan" to Page.SKILLS, "Ingatan" to Page.MEMORY,
                    "Dokumen" to Page.FILES, "Pindai Gambar" to Page.VISION,
                    "Perekam Cerdas" to Page.RECORDER, "Cari" to Page.SEARCH,
                    "Alat Bantu" to Page.AGENT, "Asisten Suara" to Page.VOICE,
                )
                rows.forEach { (label, page) ->
                    Row(Modifier.fillMaxWidth().clickable { state.open(page) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), fontSize = 15.sp)
                        Text("›", fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        item {
            Text("Jovi Mate 8.0.0", fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Hapus semua data?") },
            text = { Text("Obrolan, ingatan, catatan, pindai, ringkasan notifikasi, kunci AI, dan pengaturan akan dihapus dari HP ini.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmWipe = false
                    EdgeOverlayService.stop(context)
                    state.scope.launch(Dispatchers.IO) {
                        state.dao.clearChat(); state.dao.clearMemories(); state.dao.clearNotes()
                        state.dao.clearActivity(); state.dao.clearToolRuns(); state.dao.clearReminders()
                        state.dao.clearDocuments(); state.dao.clearRecordings(); state.dao.clearSkillRuns()
                        try { state.dao.clearNotifications(); state.dao.clearScreenScans() } catch (e: Exception) { }
                        state.secrets.clearAll(); state.prefs.clearAll()
                        withContext(Dispatchers.Main) {
                            state.provider = state.prefs.provider(); state.hasKey = false
                            edgeOn = false; state.refresh(); state.toast = "Semua data Jovi Mate dihapus."
                        }
                    }
                }) { Text("Hapus semua") }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Batal") } },
        )
    }
}

/** Persen baterai dari siaran sistem; tanpa izin apa pun. Kosong bila tak terbaca. */
private fun batteryText(context: android.content.Context): String = try {
    val intent = context.registerReceiver(null,
        android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
    if (level >= 0 && scale > 0) " • Baterai ${level * 100 / scale}%" else ""
} catch (e: Exception) { "" }
