package com.novaai.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.novaai.app.core.*
import com.novaai.app.data.DeviceCalendar
import com.novaai.app.data.PermissionChecks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.novaai.app.data.ScreenContextService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- Kartu Smart Scene v4 (Beranda) ----------
@Composable
fun AgendaCard(state: NovaState) {
    val context = LocalContext.current
    var calGranted by remember { mutableStateOf(DeviceCalendar.hasPermission(context)) }
    var deviceEvents by remember { mutableStateOf<List<DeviceEvent>>(emptyList()) }
    var calBusy by remember { mutableStateOf(false) }

    fun loadDeviceEvents() {
        if (!DeviceCalendar.hasPermission(context)) { calGranted = false; return }
        calBusy = true
        state.scope.launch {
            deviceEvents = withContext(Dispatchers.IO) { DeviceCalendar.eventsTodayTomorrow(context) }
            calGranted = true
            calBusy = false
        }
    }
    // Izin hanya diminta saat user tap tombol aktifkan di kartu ini.
    val calPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) loadDeviceEvents()
        else state.toast = "Izin kalender ditolak. Agenda lokal Jovi Mate tetap bisa dipakai."
    }
    LaunchedEffect(Unit) { if (calGranted) loadDeviceEvents() }

    NovaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🗓 Agenda", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            StatusPill(if (calGranted) "Kalender HP: aktif" else "Lokal Jovi Mate", calGranted)
        }
        Spacer(Modifier.height(8.dp))
        if (calGranted) {
            if (calBusy) {
                Text("Membaca kalender perangkat…", fontSize = 13.sp)
            } else {
                CalendarAgenda.sections(deviceEvents, System.currentTimeMillis()).forEach { section ->
                    Text(section.label, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                    if (section.events.isEmpty()) {
                        Text("Tidak ada acara ${section.label.lowercase()}.", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                    } else {
                        section.events.take(6).forEach { e ->
                            Text("• ${CalendarAgenda.formatEvent(e)}", fontSize = 13.sp)
                        }
                        if (section.events.size > 6)
                            Text("…dan ${section.events.size - 6} acara lagi", fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            Text("Dibaca lokal dari kalender HP ini (hari ini & besok), tidak disimpan, tidak dikirim ke mana pun. " +
                "Matikan kapan saja: Pengaturan > Aplikasi > Jovi Mate > Izin > Kalender.",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
            Row {
                TextButton(onClick = { loadDeviceEvents() }) { Text("Muat ulang") }
                TextButton(onClick = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) { state.toast = "Buka Pengaturan > Aplikasi > Jovi Mate > Izin." }
                }) { Text("Kelola izin") }
            }
        } else {
            Text("Aktifkan agenda kalender perangkat untuk melihat acara hari ini & besok di sini. " +
                "Izin hanya diminta saat kamu menekan tombol di bawah, datanya dibaca lokal saja.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            Spacer(Modifier.height(6.dp))
            Button(onClick = { calPermission.launch(Manifest.permission.READ_CALENDAR) },
                shape = RoundedCornerShape(14.dp)) { Text("Aktifkan agenda kalender perangkat") }
        }
        Spacer(Modifier.height(10.dp))
        Text("Agenda lokal Jovi Mate", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        if (state.reminders.isEmpty()) {
            Text("Belum ada jadwal/pengingat lokal. Coba: \"tambah jadwal shift dalam 60 menit\".",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
        } else {
            state.reminders.take(4).forEach { r ->
                Text("• ${SimpleDateFormat("EEE HH:mm", Locale("id", "ID")).format(Date(r.atMillis))} — ${r.text}", fontSize = 13.sp)
            }
        }
        val tasks = state.notes.filter { it.text.startsWith("Tugas:") }.take(4)
        if (tasks.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Tugas lokal", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            tasks.forEach { Text("☐ ${it.text.removePrefix("Tugas:").trim()}", fontSize = 13.sp) }
        }
        Spacer(Modifier.height(6.dp))
        Text("Google Calendar & Google Tasks: belum terhubung (izin akun Google belum ada). Kalender perangkat di atas adalah kalender yang sudah ada di HP ini.",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        Row {
            TextButton(onClick = { state.chatDraft = "tambah jadwal "; state.open(Page.CHAT) }) { Text("+ Jadwal") }
            TextButton(onClick = { state.chatDraft = "tambah tugas "; state.open(Page.CHAT) }) { Text("+ Tugas") }
        }
    }
}

@Composable
fun HabitCard(state: NovaState) {
    val context = LocalContext.current
    var water by remember { mutableStateOf(state.prefs.waterMlToday()) }
    var steps by remember { mutableStateOf(state.prefs.stepsManualToday()) }
    var stepSource by remember { mutableStateOf("manual") }
    var manualInput by remember { mutableStateOf("") }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) state.toast = "Izin aktivitas ditolak. Langkah tetap bisa diisi manual."
    }

    // Sensor langkah: hanya dibaca saat kartu tampil + izin diberikan
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        var listener: SensorEventListener? = null
        val hasPerm = Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
        if (sensor != null && hasPerm) {
            listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    val total = e.values.firstOrNull()?.toLong() ?: return
                    var base = state.prefs.stepBaseline()
                    if (base < 0 || total < base) { state.prefs.setStepBaseline(total); base = total }
                    steps = HabitLogic.stepsToday(total, base)
                    stepSource = "sensor HP"
                }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { listener?.let { sm?.unregisterListener(it) } }
    }

    NovaCard {
        Text("❤ Kebugaran & kebiasaan", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
                CircularProgressIndicator(
                    progress = { HabitLogic.waterProgress(water) },
                    modifier = Modifier.size(84.dp), strokeWidth = 9.dp,
                    color = NovaBlue, trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$water", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("ml / ${HabitLogic.WATER_TARGET_ML}", fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Minum hari ini", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("Target ${HabitLogic.WATER_TARGET_ML} ml. Data lokal di HP ini saja.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { water = state.prefs.addWater(250) },
                        shape = RoundedCornerShape(14.dp)) { Text("+250 ml") }
                    TextButton(onClick = { state.prefs.resetWater(); water = 0 }) { Text("Reset") }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("👣 Langkah hari ini: $steps  ($stepSource)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(
            "Sensor langkah hanya dibaca saat kartu ini tampil dan setelah kamu memberi izin aktivitas. " +
                "data kesehatan HP belum terhubung (belum terhubung).",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(manualInput, { manualInput = it.filter { c -> c.isDigit() } },
                Modifier.weight(1f), placeholder = { Text("Isi manual, cth: 6500") },
                shape = RoundedCornerShape(14.dp), singleLine = true)
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                val v = manualInput.toIntOrNull()
                if (v != null) { state.prefs.setStepsManual(v); steps = v; stepSource = "manual"; manualInput = "" }
            }, shape = RoundedCornerShape(14.dp)) { Text("Simpan") }
        }
        if (Build.VERSION.SDK_INT >= 29 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            TextButton(onClick = { permLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }) {
                Text("Izinkan sensor langkah (aktivitas fisik)")
            }
        }
    }
}

@Composable
fun NotificationCard(state: NovaState) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(PermissionChecks.notificationAccessEnabled(context)) }
    var items by remember { mutableStateOf(state.prefs.notifSummaries()) }
    LaunchedEffect(Unit) {
        enabled = PermissionChecks.notificationAccessEnabled(context)
        items = state.prefs.notifSummaries()
    }
    NovaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔔 Ringkasan notifikasi pintar", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            StatusPill(if (enabled) "Aktif" else "Mati", enabled)
        }
        Spacer(Modifier.height(8.dp))
        if (!enabled) {
            Text(
                "Mati. Jovi Mate tidak membaca notifikasi apa pun. Bila kamu mengaktifkan sendiri " +
                    "\"Akses notifikasi\" di Pengaturan sistem, Jovi Mate menyaring lokal yang penting saja " +
                    "(paket, jadwal, tagihan, pesan). OTP tidak disimpan, tidak ada yang dikirim ke cloud.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
            TextButton(onClick = { state.open(Page.PERMISSIONS) }) { Text("Lihat panduan izin") }
        } else if (items.isEmpty()) {
            Text("Aktif, belum ada notifikasi penting tersaring. Ringkasan tersimpan lokal maks 48 jam.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
        } else {
            Text(NotificationGrouping.summaryLine(items), fontSize = 12.sp,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            NotificationGrouping.groups(items).forEach { group ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(group.category.label, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    StatusPill("${group.count}", true)
                }
                group.items.take(3).forEach { item ->
                    Text("• ${item.app}: ${item.title}${if (item.text.isNotBlank()) " — ${item.text}" else ""}",
                        fontSize = 12.sp)
                }
                if (group.count > 3) Text("…dan ${group.count - 3} lagi", fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Spacer(Modifier.height(8.dp))
            }
        }
        if (enabled || items.isNotEmpty()) {
            Row {
                TextButton(onClick = {
                    state.prefs.clearNotifSummaries(); items = emptyList()
                    state.toast = "Data ringkasan notifikasi dihapus dari Jovi Mate."
                }) { Text("Hapus data notifikasi") }
                TextButton(onClick = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) { state.toast = "Pengaturan akses notifikasi tidak ditemukan." }
                }) { Text("Matikan di Pengaturan") }
            }
        }
    }
}

@Composable
fun VisionBerandaCard(state: NovaState) {
    NovaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("▣ Pindai Gambar & Rumah Pintar", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            StatusPill("Google Home: belum terhubung", false)
        }
        Spacer(Modifier.height(8.dp))
        Text("Pindai Gambar nyata: baca teks gambar + QR lokal offline, Catatan dari Foto, terjemahan/analisis gambar via layanan AI dengan persetujuanmu.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        Text("Kontrol Google Home belum terhubung (butuh akun + izin akun Google Google). Jovi Mate tidak mengklaim bisa mengontrol perangkat rumah.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        Spacer(Modifier.height(6.dp))
        Button(onClick = { state.open(Page.VISION) }, shape = RoundedCornerShape(14.dp)) {
            Text("Buka Pindai Gambar")
        }
    }
}

// ---------- Panduan izin ----------
@Composable
fun PermissionGuideScreen(state: NovaState) {
    val context = LocalContext.current
    fun openSettings(intent: Intent, fallback: String) {
        try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: Exception) { state.toast = fallback }
    }
    val notifOn = PermissionChecks.notificationAccessEnabled(context)
    val accessOn = ScreenContextService.isEnabled(context)
    val overlayOn = PermissionChecks.canDrawOverlays(context)

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
    ) {
        item {
            ScreenTitle("Panduan Izin", "Semua opsional. Tidak ada yang aktif diam-diam — kamu yang menyalakan di Pengaturan sistem.")
        }
        item {
            GuideCard(
                "1. Asisten digital bawaan", "Belum tentu aktif",
                "Agar Jovi Mate bisa dipanggil seperti asisten bawaan (tahan tombol daya / gestur sudut, tergantung HP). " +
                    "Risiko: asisten bawaan lama tergantikan. Bisa dikembalikan kapan saja di pengaturan yang sama.",
            ) {
                openSettings(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), "Buka Pengaturan > Aplikasi > Aplikasi bawaan > Asisten digital, pilih Jovi Mate.")
            }
        }
        item {
            GuideCard(
                "2. Akses notifikasi", if (notifOn) "Aktif" else "Mati",
                "Untuk kartu Ringkasan notifikasi pintar. Jovi Mate menyaring lokal paket/jadwal/tagihan/pesan penting, " +
                    "OTP tidak disimpan, tidak dikirim ke cloud, data bisa dihapus di kartu Beranda. " +
                    "Risiko: izin ini secara teknis bisa membaca isi notifikasi, jadi hanya aktifkan bila kamu percaya dan memang mau.",
            ) {
                openSettings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Buka Pengaturan > Notifikasi > Akses notifikasi.")
            }
        }
        item {
            GuideCard(
                "3. Baca Layar — Baca Layar Ini", if (accessOn) "Aktif" else "Mati",
                "Hanya untuk tombol \"Baca Layar Ini\" di lembar bantuan asisten. Jovi Mate tidak membaca layar diam-diam: " +
                    "teks diambil hanya saat kamu menekan tombol itu, ditampilkan dulu kepadamu, tidak disimpan, " +
                    "dan dikirim ke layanan AI hanya setelah kamu menyetujui. Risiko: izin Baca Layar itu luas, " +
                    "aktifkan hanya bila kamu mau fitur ini.",
            ) {
                openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), "Buka Pengaturan > Aksesibilitas > Aplikasi terpasang > Baca Layar Ini (Jovi Mate).")
            }
        }
        item {
            GuideCard(
                "4. Tampil di atas aplikasi lain", if (overlayOn) "Aktif" else "Mati",
                "Lembar Bantuan asisten Jovi Mate memakai activity transparan resmi, jadi izin ini sebenarnya tidak wajib. " +
                    "Risiko: aplikasi yang bisa tampil di atas aplikasi lain bisa menutupi layar; Jovi Mate tidak memakainya untuk itu.",
            ) {
                openSettings(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                    "Buka Pengaturan > Aplikasi > Akses khusus > Tampil di atas aplikasi lain.",
                )
            }
        }
        item {
            GuideCard(
                "5. Baterai latar belakang", "Opsional",
                "Agar pengingat dan laporan harian tidak dimatikan sistem penghemat baterai HP. " +
                    "Pilih Jovi Mate lalu izinkan aktivitas latar belakang / konsumsi daya tinggi. " +
                    "Risiko: baterai sedikit lebih boros.",
            ) {
                openSettings(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                    "Buka Pengaturan > Aplikasi > Jovi Mate > Baterai.",
                )
            }
        }
        item {
            val calOn = DeviceCalendar.hasPermission(context)
            GuideCard(
                "6. Kalender perangkat", if (calOn) "Aktif" else "Mati",
                "Untuk kartu Agenda di Beranda: membaca acara hari ini & besok dari kalender yang sudah ada di HP ini. " +
                    "Izin hanya diminta saat kamu tap \"Aktifkan agenda kalender perangkat\" di kartu itu. " +
                    "Data dibaca lokal, tidak disimpan, tidak dikirim. Google Calendar tetap belum terhubung (izin akun Google belum). " +
                    "Risiko: izin ini bisa membaca judul/waktu acara kalender perangkat.",
            ) {
                openSettings(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                    "Buka Pengaturan > Aplikasi > Jovi Mate > Izin > Kalender.",
                )
            }
        }
        item {
            EmptyState("kunci AI Gemini/layanan AI tetap dimasukkan di Pengaturan → Layanan AI AI, terenkripsi penyimpanan aman HP di HP ini. Jangan pernah kirim kunci AI lewat obrolan.")
        }
    }
}

@Composable
private fun GuideCard(title: String, status: String, body: String, onOpen: () -> Unit) {
    NovaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            StatusPill(status, status == "Aktif")
        }
        Spacer(Modifier.height(6.dp))
        Text(body, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
        Spacer(Modifier.height(6.dp))
        Button(onClick = onOpen, shape = RoundedCornerShape(14.dp)) { Text("Buka Pengaturan sistem") }
    }
}

// ---------- Overlay asisten (ASSIST) ----------
class AssistantOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = NovaState(this)
        state.refresh()
        setContent {
            val dark = state.darkMode ?: isSystemInDarkTheme() // bawaan gelap dari prefs; null = ikut HP
            val colors = if (dark) darkColorScheme(
                primary = NovaBlueDark, secondary = NovaViolet,
                background = Color(0xFF050508), surface = Color(0xFF101018),
                surfaceVariant = Color(0xFF181824), onBackground = Color(0xFFF2F4FA),
                onSurface = Color(0xFFF2F4FA), onPrimary = Color.White,
            ) else lightColorScheme(
                primary = NovaBlue, secondary = NovaViolet,
                background = Color(0xFFF7F8FC), surface = Color.White,
                surfaceVariant = Color(0xFFEEF1FA), onBackground = Color(0xFF141826),
                onSurface = Color(0xFF141826), onPrimary = Color.White,
            )
            MaterialTheme(colorScheme = colors) {
                OverlaySheet(state) { finish() }
            }
        }
    }
}

@Composable
fun OverlaySheet(state: NovaState, onClose: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var input by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    var screenText by remember { mutableStateOf<String?>(null) }
    var consentSend by remember { mutableStateOf(false) }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        state.listening = false
        if (!spoken.isNullOrBlank()) {
            input = spoken
            val local = state.runLocalCommand(spoken)
            if (local != null) { answer = local; state.speak(local) }
            else { state.sendChat(spoken, fromVoice = true); answer = "Dikirim ke Jovi Mate. Buka aplikasi untuk jawaban lengkap." }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clickable { onClose() })
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                .padding(20.dp),
        ) {
            DynamicGlowWave(active = state.listening || state.busy || state.speaking,
                modifier = Modifier.fillMaxWidth().height(36.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GradientOrb(size = 44, mode = orbMode(state))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("✦ Jovi Mate", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        when {
                            state.listening -> "Mendengarkan…"
                            state.speaking -> "Sedang bicara…"
                            state.busy -> "Sedang berpikir…"
                            state.aiConfigured() -> "AI terhubung • perintah lokal juga bisa"
                            else -> "Mode lokal • pasang kunci AI untuk obrolan AI penuh"
                        },
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }
                TextButton(onClick = onClose) { Text("Tutup") }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SuggestionChips.forOverlay().forEach { chip ->
                    AssistChip(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val local = state.runLocalCommand(chip)
                            if (local != null) { answer = local; state.speak(local, force = true) }
                            else { state.sendChat(chip); answer = "Dikirim ke Jovi Mate. Buka aplikasi untuk jawaban lengkap." }
                        },
                        label = { Text(chip, fontSize = 12.sp) },
                        shape = RoundedCornerShape(50),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            answer?.let {
                Surface(shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(it.take(600), fontSize = 14.sp, modifier = Modifier.padding(14.dp))
                }
                Spacer(Modifier.height(10.dp))
            }
            screenText?.let { txt ->
                Text("Teks layar saat ini (hanya untukmu, belum dikirim ke mana pun):",
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(txt.take(1200), fontSize = 12.sp, modifier = Modifier.heightIn(max = 180.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(consentSend, { consentSend = it })
                    Text("Saya setuju teks layar ini dikirim ke layanan AI AI untuk diringkas.",
                        fontSize = 11.sp, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(enabled = consentSend && state.aiConfigured(), onClick = {
                        state.sendChat(ScreenText.promptFor(txt))
                        screenText = null; consentSend = false
                        answer = "Teks layar dikirim ke layanan AI dengan persetujuanmu. Buka Jovi Mate untuk ringkasannya."
                    }, shape = RoundedCornerShape(14.dp)) { Text("Ringkas dengan AI") }
                    TextButton(onClick = { copyText(context, txt); state.toast = "Teks layar disalin." }) { Text("Salin") }
                    TextButton(onClick = { screenText = null; consentSend = false }) { Text("Buang") }
                }
                if (!state.aiConfigured()) {
                    Text("AI belum dipasang, jadi ringkasan AI belum bisa. Teks tetap bisa kamu salin.",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
                Spacer(Modifier.height(10.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f),
                    placeholder = { Text("Perintah atau pertanyaan…") },
                    shape = RoundedCornerShape(20.dp), maxLines = 3)
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(NovaGradient)
                        .clickable {
                            val text = input.trim()
                            if (text.isNotEmpty()) {
                                val local = state.runLocalCommand(text)
                                if (local != null) { answer = local; state.speak(local) }
                                else { state.sendChat(text); answer = "Dikirim ke Jovi Mate. Buka aplikasi untuk jawaban lengkap." }
                                input = ""
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { Text("➤", color = Color.White, fontSize = 18.sp) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.listening = true
                    launchSpeech(speechLauncher, if (state.prefs.language == "en") "en-US" else "id-ID")
                }, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                    Text("🎙 Bicara (${if (state.prefs.language == "en") "EN" else "ID"})")
                }
                OutlinedButton(onClick = {
                    val svc = ScreenContextService.instance
                    when {
                        !ScreenContextService.isEnabled(context) -> {
                            answer = "Fitur Baca Layar Ini mati. Aktifkan sendiri di Pengaturan > Aksesibilitas > Baca Layar Ini (Jovi Mate), " +
                                "lalu tekan tombol ini lagi. Jovi Mate tidak membaca layar diam-diam."
                        }
                        svc == null -> answer = "Layanan Baca Layar belum tersambung. Coba matikan-nyalakan di Pengaturan Aksesibilitas."
                        else -> {
                            val txt = svc.captureScreenText()
                            if (txt.isBlank()) answer = "Tidak ada teks terbaca di layar saat ini."
                            else { screenText = txt; consentSend = false }
                        }
                    }
                }, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) {
                    Text("▣ Baca Layar Ini")
                }
            }
            DynamicGlowWave(active = state.listening || state.busy,
                modifier = Modifier.fillMaxWidth().height(54.dp))
        }
    }
    LaunchedEffect(state.toast) {
        state.toast?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); state.toast = null }
    }
}
