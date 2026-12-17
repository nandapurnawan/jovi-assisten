package com.novaai.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.novaai.app.core.*
import com.novaai.app.data.DailyReportScheduler
import com.novaai.app.data.PdfText
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

// ---------- Markdown ----------
@Composable
fun MarkdownText(raw: String, color: Color = MaterialTheme.colorScheme.onSurface, fontSize: Int = 15) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MarkdownLite.parse(raw).forEach { block ->
            when (block) {
                is MdBlock.Heading -> Text(
                    inlineAnnotated(block.text), color = color, fontWeight = FontWeight.Bold,
                    fontSize = (fontSize + (4 - block.level) * 2).sp,
                )
                is MdBlock.Paragraph -> Text(inlineAnnotated(block.text), color = color, fontSize = fontSize.sp)
                is MdBlock.Bullet -> Row {
                    Text("•  ", color = MaterialTheme.colorScheme.primary, fontSize = fontSize.sp)
                    Text(inlineAnnotated(block.text), color = color, fontSize = fontSize.sp, modifier = Modifier.weight(1f))
                }
                is MdBlock.Numbered -> Row {
                    Text("${block.number}.  ", color = MaterialTheme.colorScheme.primary, fontSize = fontSize.sp)
                    Text(inlineAnnotated(block.text), color = color, fontSize = fontSize.sp, modifier = Modifier.weight(1f))
                }
                is MdBlock.Code -> Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp)
                ) {
                    Text(block.text, fontFamily = FontFamily.Monospace, fontSize = (fontSize - 2).sp, color = color)
                }
            }
        }
    }
}

private fun inlineAnnotated(text: String) = buildAnnotatedString {
    MarkdownLite.inline(text).forEach { (seg, bold, italic) ->
        withStyle(
            SpanStyle(
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
            )
        ) { append(seg) }
    }
}

// ---------- Lampiran bersama (Beranda & Chat) ----------
class Attachment(val name: String, val imageDataUrl: String?, val docText: String?)

@Composable
fun rememberAttachmentPicker(state: NovaState, onPicked: (Attachment) -> Unit):
    androidx.activity.result.ActivityResultLauncher<Array<String>> {
    val context = LocalContext.current
    return rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        state.scope.launch {
            try {
                val (name, mime) = withContext(Dispatchers.IO) {
                    var n = "lampiran"
                    context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (c.moveToFirst() && idx >= 0) n = c.getString(idx) ?: n
                    }
                    n to (context.contentResolver.getType(uri) ?: "")
                }
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("File tidak bisa dibaca")
                }
                if (bytes.size > 6 * 1024 * 1024) throw IllegalStateException("Lampiran terlalu besar (maks 6 MB)")
                if (mime.startsWith("image/") || AttachmentLogic.isImageName(name)) {
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    onPicked(Attachment(name, AttachmentLogic.imageDataUrl(mime.ifBlank { "image/jpeg" }, b64), null))
                } else {
                    val text = withContext(Dispatchers.IO) {
                        when {
                            name.lowercase().endsWith(".pdf") -> PdfText.extract(bytes)
                            name.lowercase().endsWith(".docx") -> {
                                val zip = java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes))
                                var xml = ""; var entry = zip.nextEntry
                                while (entry != null) {
                                    if (entry.name == "word/document.xml") { xml = zip.readBytes().toString(Charsets.UTF_8); break }
                                    entry = zip.nextEntry
                                }
                                xml.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                            }
                            else -> String(bytes, Charsets.UTF_8)
                        }
                    }
                    if (text.isBlank()) state.toast = "Tidak ada teks yang bisa diekstrak dari lampiran itu."
                    else onPicked(Attachment(name, null, text))
                }
            } catch (e: Exception) {
                state.toast = "Lampiran belum bisa dibaca. Coba file lain ya."
            }
        }
    }
}

fun launchSpeech(launcher: androidx.activity.result.ActivityResultLauncher<Intent>, language: String = "id-ID") {
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Bicara sekarang…")
    }
    try { launcher.launch(intent) } catch (e: Exception) { /* tidak ada layanan speech */ }
}

// ---------- HOME ----------
@Composable
fun HomeScreen(state: NovaState) {
    var input by remember { mutableStateOf("") }
    var attachment by remember { mutableStateOf<Attachment?>(null) }
    var consent by remember { mutableStateOf(false) }
    val picker = rememberAttachmentPicker(state) { attachment = it; consent = false }

    fun submit(text: String) {
        val att = attachment
        if (att != null && !consent) {
            state.toast = "Centang persetujuan dulu sebelum lampiran dikirim ke layanan AI."
            return
        }
        val prompt = when {
            att?.docText != null -> "${text.ifBlank { "Ringkas dokumen terlampir." }}\n\nDOKUMEN (${att.name}):\n${att.docText.take(30000)}"
            else -> text.ifBlank { "Jelaskan gambar ini." }
        }
        state.sendChat(prompt, imageDataUrl = att?.imageDataUrl)
        input = ""; attachment = null; consent = false
        state.open(Page.CHAT)
    }

    val haptic = LocalHapticFeedback.current
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 20.dp, bottom = 190.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("✦ Jovi Mate", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.weight(1f))
                StatusPill(
                    when {
                        state.busy -> "Sedang berpikir…"
                        state.aiConfigured() -> "AI terhubung"
                        else -> "Mode lokal"
                    },
                    ok = state.aiConfigured() && !state.busy,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(Greeting.forHour(Greeting.currentHour(), state.prefs.userName),
                fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp)
            Text(Greeting.nowText(), fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            Spacer(Modifier.height(6.dp))
            Text(
                if (state.aiConfigured())
                    "${Providers.preset(state.provider.providerId).name} • ${state.provider.model} siap membantu."
                else "Mode lokal aktif. Pasang kunci AI di Pengaturan untuk obrolan AI penuh.",
                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
        }
        item {
            Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                DynamicGlowWave(
                    active = state.listening || state.busy || state.speaking,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(110.dp),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GradientOrb(size = 150, mode = orbMode(state)) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        state.open(Page.VOICE)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when (orbMode(state)) {
                            OrbMode.LISTENING -> "Mendengarkan…"
                            OrbMode.THINKING -> "Sedang berpikir…"
                            OrbMode.SPEAKING -> "Sedang bicara…"
                            OrbMode.IDLE -> "Tap orb untuk bicara dengan Jovi Mate"
                        },
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                }
            }
        }
        item { SectionLabel("Ringkasan Hari Ini") }
        item { AgendaCard(state) }
        item {
            // Smart Scene: konteks hari ini dari data app + cuaca kota pilihan
            val sceneContext = LocalContext.current
            var city by remember { mutableStateOf(state.prefs.weatherCity) }
            LaunchedEffect(Unit) { if (state.prefs.weatherCity.isNotBlank() && state.weatherText == null) state.fetchWeather() }
            val todayNotes = state.notes.count { SmartScene.isSameDay(it.createdAt, System.currentTimeMillis()) }
            val next = state.reminders.firstOrNull()
            val cards = SmartScene.cards(
                Greeting.currentHour(), next?.text, next?.atMillis, todayNotes,
                state.weatherText, state.aiConfigured(),
            )
            NovaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("✦ Ringkasan Hari Ini", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    StatusPill("Hari ini", true)
                }
                Spacer(Modifier.height(10.dp))
                cards.forEach { card ->
                    Text(card.title, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                    Text(card.body, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(city, { city = it }, Modifier.weight(1f),
                        placeholder = { Text("Kota untuk cuaca, cth: George Town") },
                        shape = RoundedCornerShape(16.dp), singleLine = true)
                    Spacer(Modifier.width(8.dp))
                    Button(enabled = city.isNotBlank() && !state.weatherBusy, onClick = {
                        state.prefs.weatherCity = city.trim(); state.fetchWeather()
                        state.logSkill("smart_scene", "Cuaca kota ${city.trim()} diminta")
                    }) { Text(if (state.weatherBusy) "…" else "Cuaca") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    var reportOn by remember { mutableStateOf(state.prefs.dailyReportEnabled) }
                    TextButton(onClick = {
                        val now = System.currentTimeMillis()
                        val report = SmartScene.dailyReport(
                            Date(),
                            state.reminders.take(5).map { "${SimpleDateFormat("HH:mm", Locale("id","ID")).format(Date(it.atMillis))} ${it.text}" },
                            state.notes.filter { SmartScene.isSameDay(it.createdAt, now) }.map { it.text },
                            state.activity.size,
                        )
                        state.logSkill("smart_scene", "Laporan harian dibuat")
                        shareText(sceneContext, report)
                    }) { Text("Laporan hari ini") }
                    TextButton(onClick = {
                        reportOn = !reportOn
                        state.prefs.dailyReportEnabled = reportOn
                        if (reportOn) DailyReportScheduler.schedule(sceneContext, state.prefs.dailyReportHour)
                        else DailyReportScheduler.cancel(sceneContext)
                        state.toast = if (reportOn) "Laporan harian jam ${state.prefs.dailyReportHour}:00 aktif" else "Laporan harian mati"
                    }) { Text(if (reportOn) "Laporan terjadwal: aktif" else "Laporan terjadwal: mati") }
                }
            }
        }
        item { HabitCard(state) }
        item { NotificationCard(state) }
        item { VisionBerandaCard(state) }
        item { SectionLabel("Quick actions") }
        item {
            val actions = listOf(
                Triple("✦", "Ask Jovi Mate", "Obrolan AI / perintah lokal"),
                Triple("⌕", "Search my files", "Cari di Jovi Mate data Jovi Mate"),
                Triple("▤", "Summarize a document", "Ringkasan lokal / AI"),
                Triple("◷", "Create a reminder", "Pengingat lokal"),
                Triple("☰", "Organize my schedule", "Catatan & pengingat"),
                Triple("▣", "Analyze an image", "baca teks gambar lokal + Catatan dari Foto"),
                Triple("⇄", "Translate text", "Lewat layanan AI AI"),
                Triple("🎙", "Start suara conversation", "Suara Indonesia"),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                actions.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (glyph, title, sub) ->
                            Card(
                                Modifier.weight(1f).clickable {
                                    when (title) {
                                        "Ask Jovi Mate" -> state.open(Page.CHAT)
                                        "Search my files" -> state.open(Page.SEARCH)
                                        "Summarize a document" -> state.open(Page.FILES)
                                        "Create a reminder" -> { state.chatDraft = "ingatkan 30 menit lagi "; state.open(Page.CHAT) }
                                        "Organize my schedule" -> state.open(Page.MEMORY)
                                        "Analyze an image" -> state.open(Page.VISION)
                                        "Translate text" -> { state.chatDraft = "Terjemahkan ke bahasa Inggris: "; state.open(Page.CHAT) }
                                        else -> state.open(Page.VOICE)
                                    }
                                },
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Box(
                                        Modifier.size(38.dp).clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center,
                                    ) { Text(glyph, color = MaterialTheme.colorScheme.primary, fontSize = 17.sp) }
                                    Spacer(Modifier.height(8.dp))
                                    Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(sub, fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                                }
                            }
                        }
                    }
                }
            }
        }
        item { SectionLabel("Saran untukmu") }
        item {
            val suggestions = Suggestions.smart(
                state.notes.size, state.memories.size, state.chat.size,
                state.notes.firstOrNull()?.text, state.aiConfigured(),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { s ->
                    Card(
                        Modifier.fillMaxWidth().clickable {
                            if (s.startsWith("Pasang kunci AI")) state.open(Page.SETTINGS)
                            else { state.sendChat(s); state.open(Page.CHAT) }
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) { Text("✦  $s", Modifier.padding(13.dp), fontSize = 13.sp) }
                }
            }
        }
        item { SectionLabel("Percakapan terakhir") }
        val recent = state.chat.takeLast(4).reversed()
        if (recent.isEmpty()) {
            item { EmptyState("Belum ada percakapan. Ketik di atas atau tap orb untuk mulai bicara.") }
        } else {
            items(recent) { msg ->
                Card(
                    Modifier.fillMaxWidth().clickable { state.open(Page.CHAT) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(13.dp)) {
                        Text(if (msg.role == "user") "Kamu" else "Jovi Mate", fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(msg.content.take(140), fontSize = 13.sp)
                    }
                }
            }
        }
    }
    // Chip saran + input melayang di bawah, seperti asisten bawaan
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SuggestionChips.forHome(state.aiConfigured(), state.reminders.isNotEmpty()).forEach { chip ->
                AssistChip(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        when {
                            chip.startsWith("Ingatkan") -> { state.chatDraft = "ingatkan 30 menit lagi "; state.open(Page.CHAT) }
                            chip.startsWith("Catat") -> { state.chatDraft = "catat "; state.open(Page.CHAT) }
                            chip.startsWith("Tambah tugas") -> { state.chatDraft = "tambah tugas "; state.open(Page.CHAT) }
                            else -> { state.sendChat(chip); state.open(Page.CHAT) }
                        }
                    },
                    label = { Text(chip, fontSize = 12.sp) },
                    shape = RoundedCornerShape(50),
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
            shadowElevation = 12.dp,
        ) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        picker.launch(arrayOf("image/*", "text/*", "application/pdf",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                    }) { Text("＋", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary) }
                    OutlinedTextField(
                        input, { input = it }, Modifier.weight(1f),
                        placeholder = { Text("Tanya Jovi Mate atau beri perintah…") },
                        shape = RoundedCornerShape(22.dp), maxLines = 3,
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                state.open(Page.VOICE)
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("🎙", fontSize = 19.sp) }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(NovaGradient)
                            .clickable {
                                if (input.isNotBlank() || attachment != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    submit(input)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("➤", color = Color.White, fontSize = 18.sp) }
                }
                attachment?.let { att ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("📎 ${att.name}", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { attachment = null }) { Text("Hapus") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(consent, { consent = it })
                        Text(
                            "Saya setuju lampiran ini dikirim ke ${Providers.preset(state.provider.providerId).name}. " +
                                "Gambar hanya dijawab bila model AI layanan AI mendukung penglihatan gambar.",
                            fontSize = 11.sp, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
    }
}

// ---------- DISCOVER ----------
@Composable
fun DiscoverScreen(state: NovaState) {
    var showImageInfo by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 20.dp),
    ) {
        item {
            ScreenTitle("Jelajahi", "Semua kemampuan Jovi Mate dalam satu tempat")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill("Lokal: siap", true)
                StatusPill(if (state.aiConfigured()) "AI cloud: terhubung" else "AI: belum dipasang", state.aiConfigured())
            }
        }
        items(DiscoverCatalog.items.chunked(2)) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { item ->
                    Card(
                        Modifier.weight(1f).clickable {
                            when (item.id) {
                                "search" -> state.open(Page.SEARCH)
                                "files", "document" -> state.open(Page.FILES)
                                "image" -> state.open(Page.VISION)
                                "recorder" -> state.open(Page.RECORDER)
                                "notes" -> state.open(Page.MEMORY)
                                "translate" -> { state.chatDraft = "Terjemahkan ke bahasa Inggris: "; state.open(Page.CHAT) }
                                "writing" -> { state.chatDraft = "Bantu aku menulis: "; state.open(Page.CHAT) }
                                "alat bantus" -> state.open(Page.AGENT)
                                "kemampuan" -> state.open(Page.SKILLS)
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(NovaGradient),
                                contentAlignment = Alignment.Center,
                            ) { Text(item.glyph, color = Color.White, fontSize = 19.sp) }
                            Spacer(Modifier.height(10.dp))
                            Text(item.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(item.subtitle, fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
                            Spacer(Modifier.height(8.dp))
                            StatusPill(if (item.configured) "Siap" else "Belum terhubung", item.configured)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        item {
            NovaCard {
                Text("Otomatisasi & integrasi", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                Text("Penyedia AI dan n8n milikmu diatur di Pengaturan.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                Spacer(Modifier.height(10.dp))
                Button(onClick = { state.open(Page.AUTOMATION) }) { Text("Buka Otomatisasi") }
            }
        }
    }
    if (showImageInfo) {
        AlertDialog(
            onDismissRequest = { showImageInfo = false },
            title = { Text("Image Understanding") },
            text = {
                Text("baca teks gambar lokal sekarang tersedia di Pindai Gambar. " +
                    "jadi Jovi Mate tidak mengklaim bisa membaca foto sendiri.\n\nJalur nyata sekarang: lampirkan gambar di Beranda/Obrolan " +
                    "(tombol ＋), centang persetujuan, dan gambar dikirim ke layanan AI pilihanmu — dijawab hanya bila model AInya mendukung penglihatan gambar.")
            },
            confirmButton = {
                TextButton(onClick = { showImageInfo = false; state.open(Page.CHAT) }) { Text("Ke Obrolan") }
            },
            dismissButton = { TextButton(onClick = { showImageInfo = false }) { Text("Tutup") } },
        )
    }
}

// ---------- ACTIVITY ----------
@Composable
fun ActivityScreen(state: NovaState) {
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(ActivityKind.ALL) }
    val items = remember(state.chat, state.activity, state.toolRuns) {
        val out = mutableListOf<ActivityItem>()
        state.chat.forEach {
            out.add(ActivityItem(ActivityKind.CHAT,
                if (it.role == "user") "Kamu" else "Jovi Mate", it.content.take(180), it.createdAt))
        }
        state.toolRuns.forEach {
            out.add(ActivityItem(ActivityKind.AUTOMATION,
                "Alat bantu ${ToolRegistry.byId(it.toolId)?.name ?: it.toolId} • Selesai", it.detail, it.createdAt))
        }
        state.activity.forEach {
            out.add(ActivityItem(ActivityLogic.classifyActivityText(it.text), it.text.take(90), it.text, it.createdAt))
        }
        out
    }
    val filtered = ActivityLogic.filter(items, kind, query)
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 20.dp),
    ) {
        item { ScreenTitle("Aktivitas", "Percakapan, tugas, otomatisasi, dokumen, dan suara") }
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                placeholder = { Text("Cari aktivitas…") }, shape = RoundedCornerShape(20.dp), singleLine = true)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                ActivityKind.entries.take(3).forEach { k ->
                    FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label, fontSize = 11.sp) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActivityKind.entries.drop(3).forEach { k ->
                    FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label, fontSize = 11.sp) })
                }
            }
        }
        if (state.pendingToolCall != null) {
            item {
                NovaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tindakan AI menunggu konfirmasi", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        StatusPill("Menunggu", false)
                    }
                }
            }
        }
        if (filtered.isEmpty()) {
            item { EmptyState("Tidak ada aktivitas yang cocok. Mulai dari Beranda: tanya, catat, atau bicara dengan Jovi Mate.") }
        }
        items(filtered.take(60)) { item ->
            Row(Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(11.dp).clip(CircleShape).background(NovaGradient))
                    Box(Modifier.width(2.dp).height(54.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)))
                }
                Spacer(Modifier.width(10.dp))
            Card(
                Modifier.weight(1f),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.kind.label, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        Text(SimpleDateFormat("d MMM HH:mm", Locale("id", "ID")).format(Date(item.createdAt)),
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    if (item.detail != item.title) Text(item.detail.take(180), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                }
            }
            }
        }
    }
}

// ---------- PROFILE ----------
@Composable
fun ProfilRow(glyph: String, title: String, subtitle: String, status: String? = null,
               statusOk: Boolean = true, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) { Text(glyph, color = MaterialTheme.colorScheme.primary, fontSize = 18.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
            }
            if (status != null) StatusPill(status, statusOk)
            Text("  ›", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
        }
    }
}

@Composable
fun ProfileScreen(state: NovaState) {
    var memoryOn by remember { mutableStateOf(state.prefs.memoryEnabled) }
    var language by remember { mutableStateOf(state.prefs.language) }
    var ttsRate by remember { mutableStateOf(state.prefs.ttsRate) }
    var showGoogle by remember { mutableStateOf(false) }
    var showPermissions by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 20.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GradientOrb(size = 64, active = state.busy, glyph = "✦")
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(state.prefs.userName.ifBlank { "Pengguna Jovi Mate" }, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Akun Jovi Mate lokal di HP ini", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
                    Spacer(Modifier.height(4.dp))
                    StatusPill(if (state.aiConfigured()) "AI terhubung" else "AI belum dipasang", state.aiConfigured())
                }
            }
        }
        item { SectionLabel("AI & integrasi") }
        item {
            ProfilRow("✦", "Layanan AI AI & model AI",
                "${Providers.preset(state.provider.providerId).name} • ${state.provider.model}",
                if (state.hasKey) "Kunci tersimpan" else "Belum terhubung", state.hasKey) { state.open(Page.SETTINGS) }
        }
        item {
            ProfilRow("G", "Layanan Google",
                "Account, Gmail, Drive, Calendar, Tasks, Contacts",
                "Belum terhubung", false) { showGoogle = true }
        }
        item {
            ProfilRow("⇄", "Pengaturan AI", "Penyedia AI, n8n, dan pengingat",
                null) { state.open(Page.AUTOMATION) }
        }
        item {
            ProfilRow("⚙", "AI Alat bantus & Khusus Kemampuan", "Alat bantu asisten, izin, konfirmasi tindakan sensitif",
                null) { state.open(Page.AGENT) }
        }
        item { SectionLabel("Kemampuan v5") }
        item {
            val calOn = com.novaai.app.data.DeviceCalendar.hasPermission(LocalContext.current)
            ProfilRow("🗓", "Agenda kalender perangkat",
                "Acara hari ini & besok, lokal saja — aktifkan di kartu Agenda Beranda",
                if (calOn) "Aktif" else "Belum diizinkan", calOn) { state.goMain(MainTab.HOME) }
        }
        item { ProfilRow("🎙", "Percakapan suara berkelanjutan", "Dengar lagi otomatis setelah jawaban, maks 8 putaran, ada tombol berhenti", "Siap") { state.open(Page.VOICE) } }
        item { SectionLabel("Kemampuan v4") }
        item { ProfilRow("🛡", "Panduan Izin", "Asisten bawaan, notifikasi, Baca Layar, lembar bantuan, baterai — semua opt-in", null) { state.open(Page.PERMISSIONS) } }
        item { SectionLabel("Kemampuan v3") }
        item { ProfilRow("▣", "Pindai Gambar", "baca teks gambar lokal, Catatan dari Foto, kode QR", "Siap") { state.open(Page.VISION) } }
        item { ProfilRow("🎙", "Perekam Cerdas", "${state.recordings.size} rekaman lokal", "Siap") { state.open(Page.RECORDER) } }
        item { ProfilRow("⌕", "Cari di Jovi Mate", "Cari obrolan, catatan, dokumen, rekaman", "Siap") { state.open(Page.SEARCH) } }
        item { ProfilRow("❋", "Kemampuan", "Kemampuan bawaan dan sakelarnya", "Siap") { state.open(Page.SKILLS) } }
        item { SectionLabel("Memori & suara") }
        item {
            ProfilRow("❋", "Ingatan", "${state.memories.size} memori • ${state.notes.size} catatan",
                if (memoryOn) "Aktif" else "Mati", memoryOn) { state.open(Page.MEMORY) }
        }
        item {
            NovaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Simpan memori baru", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Mati: Jovi Mate tidak menyimpan memori baru; yang lama tetap bisa dilihat/dihapus.",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
                    }
                    Switch(checked = memoryOn, onCheckedChange = {
                        memoryOn = it; state.prefs.memoryEnabled = it
                    })
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Bacakan jawaban (TTS)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Bahasa Indonesia; kecepatan ${"%.1f".format(ttsRate)}×",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
                    }
                    Switch(checked = state.ttsEnabled, onCheckedChange = {
                        state.ttsEnabled = it; state.prefs.ttsEnabled = it
                        if (!it) state.stopSpeaking()
                    })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.8f to "0.8×", 1.0f to "1.0×", 1.2f to "1.2×").forEach { (rate, label) ->
                        FilterChip(selected = ttsRate == rate, onClick = {
                            ttsRate = rate; state.prefs.ttsRate = rate
                            state.tts?.setSpeechRate(rate)
                        }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
            }
        }
        item { SectionLabel("Tampilan & bahasa") }
        item {
            NovaCard {
                Text("Tema", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = state.darkMode == null,
                        onClick = { state.darkMode = null; state.prefs.darkMode = null }, label = { Text("Ikut sistem") })
                    FilterChip(selected = state.darkMode == false,
                        onClick = { state.darkMode = false; state.prefs.darkMode = false }, label = { Text("Terang") })
                    FilterChip(selected = state.darkMode == true,
                        onClick = { state.darkMode = true; state.prefs.darkMode = true }, label = { Text("Gelap AMOLED") })
                }
                Spacer(Modifier.height(12.dp))
                Text("Bahasa suara & sapaan", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = language == "id",
                        onClick = { language = "id"; state.prefs.language = "id" }, label = { Text("Indonesia") })
                    FilterChip(selected = language == "en",
                        onClick = { language = "en"; state.prefs.language = "en" }, label = { Text("English") })
                }
                Text("Bahasa antarmuka tetap Indonesia; pilihan ini mengatur pengenalan suara. Gelap AMOLED adalah tema bawaan v5.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        }
        item { SectionLabel("Privasi & lainnya") }
        item {
            ProfilRow("🔒", "Permissions", "Mikrofon & notifikasi, diminta saat fitur dipakai", null) {
                showPermissions = true
            }
        }
        item {
            ProfilRow("☰", "Privasi, keamanan & data", "Hapus data, pesan dasar AI, profil sapaan", null) {
                state.open(Page.SETTINGS)
            }
        }
        item {
            NovaCard {
                Text("Tentang Jovi Mate", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Text("Jovi Mate 8.0.0\nAsisten AI pribadi orisinal Jovi Mate, dengan pengalaman asisten bawaan HP modern. " +
                    "Data obrolan, memori, dan catatan tersimpan lokal; AI cloud hanya lewat layanan AI pilihanmu dengan kunci AI milikmu.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f))
            }
        }
    }
    if (showGoogle) {
        AlertDialog(
            onDismissRequest = { showGoogle = false },
            title = { Text("Layanan Google") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Belum terhubung. Izin akun Google resmi belum termasuk, " +
                        "dan login Google tidak otomatis memberi akses ke semua layanan — tiap layanan butuh izinnya sendiri.",
                        fontSize = 13.sp)
                    GoogleCatalog.services.forEach { svc ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(svc.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(svc.scopeNote, fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
                            }
                            StatusPill("Belum terhubung", false)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showGoogle = false }) { Text("Mengerti") } },
        )
    }
    if (showPermissions) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { showPermissions = false },
            title = { Text("Izin") },
            text = {
                val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                val notif = android.os.Build.VERSION.SDK_INT < 33 ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                val cal = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                    PackageManager.PERMISSION_GRANTED
                Text("• Mikrofon (input suara): ${if (mic) "diizinkan" else "belum diizinkan — diminta saat tap mic"}\n" +
                    "• Notifikasi (pengingat): ${if (notif) "diizinkan" else "belum diizinkan"}\n" +
                    "• Kalender perangkat (agenda hari ini/besok): ${if (cal) "diizinkan" else "belum diizinkan — hanya bila kamu tap aktifkan di kartu Agenda"}\n" +
                    "• Internet: hanya ke layanan AI AI pilihanmu\n" +
                    "• File: hanya dokumen yang kamu pilih sendiri\n" +
                    "• Kamera: lewat aplikasi kamera HP kamu\n" +
                    "• Akses notifikasi & Baca Layar: hanya bila kamu aktifkan sendiri di Pengaturan sistem\n" +
                    "• Tidak ada izin lokasi, kontak, atau SMS.", fontSize = 13.sp)
            },
            confirmButton = { TextButton(onClick = { showPermissions = false }) { Text("Tutup") } },
        )
    }
}

// ---------- VOICE ----------
@Composable
fun VoiceScreen(state: NovaState) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var lastHeard by remember { mutableStateOf("") }
    // Mode percakapan suara berkelanjutan: setelah jawaban TTS selesai,
    // Jovi Mate mendengarkan lagi (maks ${VoiceConversationState.MAX_ROUNDS} putaran).
    // Bukan always-listening: mikrofon hanya aktif di putaran yang kamu mulai.
    var convo by remember { mutableStateOf(VoiceConversationState()) }

    lateinit var startListeningInternal: () -> Unit
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        state.listening = false
        val spoken = if (result.resultCode == Activity.RESULT_OK)
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() else null
        if (!spoken.isNullOrBlank()) {
            lastHeard = spoken
            if (convo.active) {
                convo = convo.onHeard()
                state.sendChat(spoken, fromVoice = true, speakAnswer = true, onAnswerDone = {
                    convo = convo.onTtsDone()
                    if (convo.phase == VoicePhase.LISTENING) startListeningInternal()
                    else if (convo.phase == VoicePhase.STOPPED)
                        state.toast = "Percakapan suara selesai (batas ${convo.maxRounds} putaran). Tap mulai lagi bila mau lanjut."
                })
            } else {
                state.sendChat(spoken, fromVoice = true, speakAnswer = true)
            }
        } else if (convo.active) {
            // Dibatalkan / tidak ada suara terdengar: berhenti, jangan memaksa.
            convo = convo.onCancelled()
            state.toast = "Percakapan suara berhenti."
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListeningInternal()
        else {
            convo = convo.onCancelled()
            state.toast = "Izin mikrofon ditolak, input suara tidak bisa dipakai."
        }
    }
    startListeningInternal = {
        state.stopSpeaking()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            state.listening = true
            launchSpeech(voiceLauncher, if (state.prefs.language == "en") "en-US" else "id-ID")
        } else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
    fun startConversation() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        convo = VoiceConversationState().start()
        startListeningInternal()
    }
    fun stopConversation() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        convo = convo.stop()
        state.stopSpeaking()
        state.listening = false
    }
    fun startListening() = startListeningInternal()
    LaunchedEffect(state.speaking) {
        if (state.speaking && convo.phase == VoicePhase.THINKING) convo = convo.onAnswerReady()
    }

    val voiceHistory = state.activity.filter { it.text.startsWith("Suara:") }.take(8)
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { ScreenTitle("Asisten Suara", "Bicara bahasa Indonesia; Jovi Mate menjawab dengan suara") }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GradientOrb(
                    size = 168,
                    mode = orbMode(state),
                    glyph = if (state.listening) "●" else "🎙",
                ) { if (convo.active) stopConversation() else startListening() }
                Spacer(Modifier.height(14.dp))
                Waveform(active = state.listening || state.speaking)
                Spacer(Modifier.height(10.dp))
                Text(
                    when {
                        state.listening -> "Mendengarkan… bicara sekarang"
                        state.speaking -> "Jovi Mate sedang bicara"
                        state.busy -> "Jovi Mate sedang berpikir…"
                        else -> "Tap orb atau tombol mic untuk bicara"
                    },
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                )
                Text("Pengenalan suara resmi Android (${if (state.prefs.language == "en") "English" else "Indonesia"}). " +
                    "Jovi Mate tidak selalu mendengarkan dan tidak mengklaim realtime.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                if (convo.active || convo.phase == VoicePhase.STOPPED) {
                    Spacer(Modifier.height(6.dp))
                    StatusPill(convo.statusText(), convo.active)
                }
            }
        }
        item {
            if (!convo.active) {
                Button(onClick = { startConversation() }, enabled = !state.listening && !state.busy,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("🎙  Mulai percakapan suara (lanjut otomatis, maks ${VoiceConversationState.MAX_ROUNDS} putaran)",
                        fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Text("Setelah Jovi Mate selesai bicara, mikrofon dibuka lagi untuk jawabanmu. " +
                    "Tekan Berhenti kapan saja. Bukan always-listening.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            } else {
                Button(onClick = { stopConversation() },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD64545)),
                    modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("■  Berhenti percakapan suara", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { startListening() }, enabled = !state.listening && !convo.active,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.height(52.dp)) {
                    Text("🎙  Mic", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = { if (convo.active) stopConversation() else state.stopSpeaking() }, enabled = state.speaking,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.height(52.dp)) {
                    Text("■  Stop suara")
                }
                OutlinedButton(onClick = {
                    state.ttsEnabled = !state.ttsEnabled
                    state.prefs.ttsEnabled = state.ttsEnabled
                    if (!state.ttsEnabled) state.stopSpeaking()
                }, shape = RoundedCornerShape(18.dp), modifier = Modifier.height(52.dp)) {
                    Text(if (state.ttsEnabled) "🔊" else "🔇")
                }
            }
        }
        if (lastHeard.isNotBlank()) {
            item {
                NovaCard {
                    Text("Kamu bilang", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                    Text(lastHeard, fontSize = 15.sp)
                    state.chat.lastOrNull { it.role == "assistant" }?.let { ans ->
                        Spacer(Modifier.height(8.dp))
                        Text("Jawaban Jovi Mate", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary)
                        MarkdownText(ans.content.take(600))
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { state.open(Page.CHAT) }) { Text("Buka di Obrolan") }
                }
            }
        }
        item { SectionLabel("Riwayat suara") }
        if (voiceHistory.isEmpty()) {
            item { EmptyState("Belum ada percakapan suara. Tap mic dan bilang misalnya “ingatkan 30 menit lagi minum”.") }
        } else {
            items(voiceHistory) { a ->
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(Modifier.padding(13.dp)) {
                        Text(a.text.removePrefix("Suara: "), fontSize = 13.sp)
                        Text(SimpleDateFormat("d MMM HH:mm", Locale("id", "ID")).format(Date(a.createdAt)),
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
fun Waveform(active: Boolean) {
    val transition = rememberInfiniteTransition(label = "wave")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(9) { i ->
            val h by transition.animateFloat(
                initialValue = 8f, targetValue = if (active) 26f + (i % 4) * 7f else 10f,
                animationSpec = infiniteRepeatable(
                    animation = tween(420 + i * 60, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ), label = "bar$i",
            )
            Box(
                Modifier.width(5.dp).height(h.dp).clip(RoundedCornerShape(50))
                    .background(if (active) NovaGradient else androidx.compose.ui.graphics.SolidColor(
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)))
            )
        }
    }
}
