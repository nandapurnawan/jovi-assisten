package com.novaai.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.novaai.app.core.*
import com.novaai.app.data.*
import kotlinx.coroutines.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

// ---------- SMART VISION + SNAP NOTE + QR ----------
@Composable
fun VisionScreen(state: NovaState) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var ocrText by remember { mutableStateOf("") }
    var qrText by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Pilih foto dari kamera atau galeri. baca teks gambar & QR jalan lokal di HP (ML Kit bundled), foto tidak dikirim ke mana-mana.") }
    var consentTranslate by remember { mutableStateOf(false) }
    var translation by remember { mutableStateOf("") }

    fun analyze(bmp: Bitmap) {
        bitmap = bmp; working = true; ocrText = ""; qrText = ""; translation = ""
        status = "Membaca gambar secara lokal…"
        val image = InputImage.fromBitmap(bmp, 0)
        var pending = 2
        fun done() { pending--; if (pending == 0) { working = false; status = "Selesai dibaca lokal. Edit teksnya, simpan jadi Catatan dari Foto, atau terjemahkan." } }
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image)
            .addOnSuccessListener { result ->
                ocrText = result.text
                if (result.text.isNotBlank()) state.logSkill("snap_note", "baca teks gambar ${result.text.length} karakter")
                done()
            }
            .addOnFailureListener { e -> status = "Teks gambar belum bisa dibaca. Coba foto yang lebih jelas ya."; done() }
        BarcodeScanning.getClient().process(image)
            .addOnSuccessListener { codes ->
                qrText = codes.mapNotNull { it.rawValue }.joinToString("\n")
                if (qrText.isNotBlank()) state.logSkill("penglihatan gambar_qr", "Kode terbaca: ${QrLogic.classify(qrText)}")
                done()
            }
            .addOnFailureListener { done() }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        state.scope.launch {
            try {
                val bmp = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                } ?: throw IllegalStateException("Gambar tidak bisa dibaca")
                analyze(bmp)
            } catch (e: Exception) { state.toast = "Gambar belum bisa dibuka. Coba gambar lain ya." }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val bmp = result.data?.extras?.get("data") as? Bitmap
        if (bmp != null) analyze(bmp) else state.toast = "Tidak ada foto dari kamera."
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 18.dp),
    ) {
        item { ScreenTitle("Pindai Gambar", "baca teks gambar, Catatan dari Foto, kode QR — lokal di HP") }
        item {
            NovaCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = {
                        camera.launch(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                    }, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(18.dp)) {
                        Text("📷 Kamera", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { gallery.launch("image/*") },
                        modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(18.dp)) {
                        Text("🖼 Galeri", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(status, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                if (working) { Spacer(Modifier.height(8.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
        }
        bitmap?.let { bmp ->
            item {
                NovaCard {
                    Image(bmp.asImageBitmap(), contentDescription = "Foto yang dianalisis",
                        Modifier.fillMaxWidth().heightIn(max = 260.dp))
                }
            }
        }
        if (qrText.isNotBlank()) {
            item {
                NovaCard {
                    Text("QR / Barcode — ${QrLogic.classify(qrText)}", fontWeight = FontWeight.Bold)
                    QrLogic.wifiSsid(qrText)?.let { Text("SSID Wi-Fi: $it", fontSize = 13.sp) }
                    Spacer(Modifier.height(6.dp))
                    Text(qrText, fontSize = 13.sp)
                    Row {
                        TextButton(onClick = { copyText(context, qrText); state.toast = "Disalin" }) { Text("Salin") }
                        TextButton(onClick = { shareText(context, qrText) }) { Text("Bagikan") }
                        if (qrText.startsWith("http")) TextButton(onClick = {
                            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(qrText.trim()))) }
                            catch (e: Exception) { state.toast = "Tautan tidak bisa dibuka" }
                        }) { Text("Buka tautan") }
                    }
                }
            }
        }
        item {
            NovaCard {
                Text("Hasil baca teks gambar (bisa diedit)", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(ocrText, { ocrText = it }, Modifier.fillMaxWidth().heightIn(min = 110.dp),
                    placeholder = { Text("Teks hasil baca teks gambar akan muncul di sini. Bila kosong, foto mungkin tidak berisi teks latin yang terbaca.") },
                    shape = RoundedCornerShape(16.dp))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(enabled = ocrText.isNotBlank(), onClick = {
                        state.executeTool("buat_catatan", mapOf("teks" to "Catatan dari Foto: ${ocrText.trim()}"))
                        state.logSkill("snap_note", "Catatan dari Foto disimpan")
                        state.toast = "Catatan dari Foto disimpan sebagai catatan"
                    }) { Text("Simpan Catatan dari Foto") }
                    TextButton(enabled = ocrText.isNotBlank(),
                        onClick = { copyText(context, ocrText); state.toast = "Disalin" }) { Text("Salin") }
                    TextButton(enabled = ocrText.isNotBlank(),
                        onClick = { shareText(context, ocrText) }) { Text("Bagikan") }
                }
            }
        }
        item {
            NovaCard {
                Text("Terjemahkan teks gambar", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                if (!state.aiConfigured()) {
                    Text("AI belum dipasang — baca teks gambar lokal tetap jalan; terjemahan butuh kunci AI layanan AI di Pengaturan.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(consentTranslate, { consentTranslate = it })
                        Text("Saya setuju teks baca teks gambar ini (bukan fotonya) dikirim ke ${Providers.preset(state.provider.providerId).name} untuk diterjemahkan.",
                            fontSize = 12.sp, modifier = Modifier.weight(1f))
                    }
                    Button(enabled = consentTranslate && ocrText.isNotBlank() && !working, onClick = {
                        working = true
                        state.scope.launch {
                            try {
                                val key = state.secrets.get("provider_key") ?: throw IllegalStateException("kunci AI tidak terbaca")
                                val reply = withContext(Dispatchers.IO) {
                                    AiClient(state.provider, key).chat(
                                        "Terjemahkan teks berikut ke bahasa Indonesia yang natural. Balas hanya terjemahannya.",
                                        listOf(ChatTurn("user", ocrText.take(8000))),
                                    )
                                }
                                translation = reply.content
                                state.logSkill("translate_image", "Teks gambar diterjemahkan")
                            } catch (e: Exception) { translation = "Terjemahan belum berhasil. Periksa kunci AI dan internetmu ya." }
                            working = false
                        }
                    }) { Text("Terjemahkan ke Indonesia") }
                    if (translation.isNotBlank()) {
                        Spacer(Modifier.height(8.dp)); MarkdownText(translation)
                        TextButton(onClick = { copyText(context, translation); state.toast = "Disalin" }) { Text("Salin terjemahan") }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Pengenalan objek/tumbuhan/hewan tingkat lanjut: belum tersedia di HP. Jalur nyata: lampirkan gambar di Obrolan ke layanan AI penglihatan gambar dengan persetujuan.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        }
    }
}

// ---------- AI RECORDER ----------
@Composable
fun RecorderScreen(state: NovaState) {
    val context = LocalContext.current
    var recording by remember { mutableStateOf(false) }
    var startedAt by remember { mutableStateOf(0L) }
    var elapsed by remember { mutableStateOf(0L) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var currentFile by remember { mutableStateOf<File?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingId by remember { mutableStateOf<Long?>(null) }
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<RecordingEntity?>(null) }
    var editTranscript by remember { mutableStateOf("") }
    var consentAi by remember { mutableStateOf(false) }
    var aiBusy by remember { mutableStateOf(false) }

    LaunchedEffect(recording) {
        while (recording) { elapsed = System.currentTimeMillis() - startedAt; delay(500) }
    }

    fun startRecording() {
        try {
            val dir = File(context.filesDir, "recordings").apply { mkdirs() }
            val file = File(dir, "rekaman-${System.currentTimeMillis()}.m4a")
            val rec = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setOutputFile(file.absolutePath)
            rec.prepare(); rec.start()
            recorder = rec; currentFile = file; startedAt = System.currentTimeMillis(); elapsed = 0; recording = true
        } catch (e: Exception) { state.toast = "Rekaman belum bisa dimulai. Periksa izin mikrofon ya." }
    }

    fun stopRecording() {
        val file = currentFile ?: return
        try { recorder?.stop() } catch (e: Exception) { /* terlalu pendek */ }
        recorder?.release(); recorder = null; recording = false
        val duration = System.currentTimeMillis() - startedAt
        val title = "Rekaman ${SimpleDateFormat("d MMM HH:mm", Locale("id", "ID")).format(Date())}"
        state.scope.launch(Dispatchers.IO) {
            state.dao.insertRecording(RecordingEntity(title = title, filePath = file.absolutePath, durationMs = duration))
            state.logSkill("ai_recorder", "Rekaman ${RecorderLogic.formatDuration(duration)} disimpan")
            state.refresh()
        }
        state.toast = "Rekaman disimpan. Tap Transkrip suara atau isi transkrip manual."
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else state.toast = "Izin mikrofon dibutuhkan untuk merekam."
    }
    val speechFor = remember { mutableStateOf<RecordingEntity?>(null) }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        val target = speechFor.value
        state.listening = false
        if (!text.isNullOrBlank() && target != null) {
            val merged = (target.transcript + " " + text).trim()
            val analysis = RecorderLogic.analyze(merged)
            state.scope.launch(Dispatchers.IO) {
                state.dao.updateRecording(target.copy(transcript = merged, summary = analysis.summary))
                state.refresh()
            }
            state.toast = "Transkrip ditambahkan. Ucapkan lagi untuk melanjutkan, atau edit manual."
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 18.dp),
    ) {
        item { ScreenTitle("Perekam Cerdas", "Rekam, transkrip, ringkasan, poin penting, daftar tugas") }
        item {
            NovaCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    GradientOrb(size = 104, active = recording, glyph = if (recording) "■" else "🎙") {
                        if (recording) stopRecording()
                        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED) startRecording()
                        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(if (recording) "Merekam… ${RecorderLogic.formatDuration(elapsed)} — tap untuk berhenti"
                         else "Tap untuk merekam (izin mikrofon saat dipakai)",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Audio tersimpan lokal di HP. Identifikasi pembicara tidak diklaim; koreksi transkrip manual tersedia.",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        }
        item {
            OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(),
                placeholder = { Text("Cari rekaman / transkrip…") }, shape = RoundedCornerShape(20.dp), singleLine = true)
        }
        val filtered = state.recordings.filter {
            search.isBlank() || it.title.lowercase().contains(search.lowercase()) ||
                it.transcript.lowercase().contains(search.lowercase()) || it.summary.lowercase().contains(search.lowercase())
        }
        if (filtered.isEmpty()) {
            item { EmptyState("Belum ada rekaman${if (search.isNotBlank()) " yang cocok" else ""}. Tap orb mikrofon untuk rekaman pertama.") }
        }
        items(filtered) { rec ->
            val analysis = remember(rec.transcript) { RecorderLogic.analyze(rec.transcript) }
            NovaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(rec.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("${RecorderLogic.formatDuration(rec.durationMs)} • ${SimpleDateFormat("d MMM yyyy HH:mm", Locale("id", "ID")).format(Date(rec.createdAt))}",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                    }
                    StatusPill(if (rec.transcript.isBlank()) "Belum transkrip" else "Ada transkrip", rec.transcript.isNotBlank())
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(onClick = {
                        if (playingId == rec.id) { player?.stop(); player?.release(); player = null; playingId = null }
                        else {
                            try {
                                player?.release()
                                player = MediaPlayer().apply {
                                    setDataSource(rec.filePath); prepare(); start()
                                    setOnCompletionListener { playingId = null }
                                }
                                playingId = rec.id
                            } catch (e: Exception) { state.toast = "Rekaman ini belum bisa diputar." }
                        }
                    }) { Text(if (playingId == rec.id) "■ Stop" else "▶ Putar") }
                    OutlinedButton(onClick = {
                        speechFor.value = rec; state.listening = true
                        launchSpeech(speech, if (state.prefs.language == "en") "en-US" else "id-ID")
                    }) { Text("🎙 Transkrip suara") }
                }
                if (rec.transcript.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Transkrip", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(rec.transcript.take(900), fontSize = 13.sp)
                    if (analysis.summary.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Ringkasan lokal", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(analysis.summary, fontSize = 13.sp)
                    }
                    if (analysis.keyPoints.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Poin penting", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        analysis.keyPoints.forEach { Text("• $it", fontSize = 13.sp) }
                    }
                    if (analysis.tasks.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Kemungkinan tugas / keputusan", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        analysis.tasks.forEach { task ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("• $task", fontSize = 13.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    state.executeTool("buat_catatan", mapOf("teks" to "Tugas: $task"))
                                    state.toast = "Disimpan sebagai catatan tugas"
                                }) { Text("Catat") }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { editing = rec; editTranscript = rec.transcript }) { Text("Edit transkrip") }
                    if (rec.transcript.isNotBlank() && state.aiConfigured()) {
                        TextButton(enabled = !aiBusy, onClick = {
                            if (!consentAi) { state.toast = "Centang persetujuan kirim transkrip ke layanan AI dulu (di bawah daftar)."; return@TextButton }
                            aiBusy = true
                            state.scope.launch {
                                try {
                                    val key = state.secrets.get("provider_key") ?: throw IllegalStateException("kunci AI tidak terbaca")
                                    val reply = withContext(Dispatchers.IO) {
                                        AiClient(state.provider, key).chat(
                                            "Ringkas transkrip berikut dalam bahasa Indonesia: ringkasan singkat, poin penting, keputusan, dan daftar tugas. Jangan mengarang nama pembicara.",
                                            listOf(ChatTurn("user", rec.transcript.take(20000))),
                                        )
                                    }
                                    withContext(Dispatchers.IO) {
                                        state.dao.updateRecording(rec.copy(summary = reply.content)); state.refresh()
                                    }
                                    state.logSkill("ai_recorder", "Ringkasan AI dibuat")
                                } catch (e: Exception) { state.toast = "Ringkasan AI belum berhasil. Periksa kunci AI dan internetmu ya." }
                                aiBusy = false
                            }
                        }) { Text(if (aiBusy) "Meringkas…" else "Ringkasan AI") }
                    }
                    TextButton(onClick = {
                        state.scope.launch(Dispatchers.IO) {
                            File(rec.filePath).delete(); state.dao.deleteRecording(rec); state.refresh()
                        }
                    }) { Text("Hapus") }
                }
            }
        }
        if (state.aiConfigured()) {
            item {
                NovaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(consentAi, { consentAi = it })
                        Text("Saya setuju transkrip yang saya pilih dikirim ke ${Providers.preset(state.provider.providerId).name} untuk ringkasan AI. Audio tidak dikirim.",
                            fontSize = 12.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
    editing?.let { rec ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit transkrip") },
            text = {
                OutlinedTextField(editTranscript, { editTranscript = it },
                    Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    placeholder = { Text("Tulis / koreksi transkrip di sini…") }, shape = RoundedCornerShape(16.dp))
            },
            confirmButton = {
                TextButton(onClick = {
                    val analysis = RecorderLogic.analyze(editTranscript)
                    state.scope.launch(Dispatchers.IO) {
                        state.dao.updateRecording(rec.copy(transcript = editTranscript.trim(), summary = analysis.summary))
                        state.refresh()
                    }
                    editing = null
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Batal") } },
        )
    }
}

// ---------- AI SEARCH ----------
@Composable
fun SearchScreen(state: NovaState) {
    var query by remember { mutableStateOf("") }
    val hits = remember(query, state.notes, state.memories, state.chat, state.documents, state.recordings) {
        if (query.isBlank()) emptyList() else state.searchHits(query)
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 18.dp),
    ) {
        item { ScreenTitle("Cari di Jovi Mate", "Bahasa alami, hanya data di dalam Jovi Mate") }
        item {
            NovaCard {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("cth: catatan pengeluaran bulan lalu") },
                    shape = RoundedCornerShape(20.dp), singleLine = true)
                Spacer(Modifier.height(8.dp))
                Text("Mencari di obrolan, catatan, memori, dokumen tersimpan, dan rekaman. Skor kata + sinonim sederhana, semua lokal.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("pengeluaran", "jadwal shift", "rekaman", "dokumen").forEach { ex ->
                        FilterChip(selected = query == ex, onClick = { query = ex }, label = { Text(ex, fontSize = 11.sp) })
                    }
                }
            }
        }
        if (query.isNotBlank() && hits.isEmpty()) {
            item { EmptyState("Tidak ditemukan \"$query\" di data Jovi Mate. Coba kata lain, atau buat catatan/dokumen dulu.") }
        }
        items(hits) { hit ->
            Card(
                Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(hit.kind, true)
                        Spacer(Modifier.width(8.dp))
                        Text(hit.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(SimpleDateFormat("d MMM HH:mm", Locale("id", "ID")).format(Date(hit.createdAt)),
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(SemanticSearch.snippetAround(hit.snippet, query), fontSize = 13.sp)
                }
            }
        }
    }
}
