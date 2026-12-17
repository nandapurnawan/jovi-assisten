package com.novaai.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.novaai.app.core.*
import com.novaai.app.data.*
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

enum class MainTab(val label: String, val glyph: String) {
    HOME("Beranda", "⌂"), ASISTEN("Asisten", "✦"), PENGATURAN("Pengaturan", "◎")
}

enum class Page { MAIN, CHAT, VOICE, FILES, MEMORY, AGENT, AUTOMATION, SETTINGS, VISION, RECORDER, SEARCH, SKILLS, PERMISSIONS }

class NovaState(private val context: Context) {
    val dao = NovaDatabase.get(context).dao()
    val prefs = AppPrefs(context)
    val secrets = SecretStore(context)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var mainTab by mutableStateOf(MainTab.HOME)
    var page by mutableStateOf(Page.MAIN)
    var chatDraft by mutableStateOf("")
    var speaking by mutableStateOf(false)
    var listening by mutableStateOf(false)

    /** Kemampuan yang menggerbangi halaman; null bila halaman selalu boleh dibuka. */
    private fun pageCapability(target: Page): String? = when (target) {
        Page.VISION -> "pindai_gambar"
        Page.RECORDER -> "perekam"
        Page.FILES -> "dokumen"
        Page.SEARCH -> "cari_data"
        Page.VOICE -> "suara"
        Page.MEMORY -> "catatan"
        else -> null
    }

    fun open(target: Page) {
        val capId = pageCapability(target)
        if (capId != null && !prefs.capabilityEnabled(capId)) {
            toast = "Kemampuan ${CapabilityCatalog.byId(capId)?.title ?: ""} sedang mati. " +
                "Nyalakan lagi di Kemampuan ya."
            page = Page.SKILLS
            return
        }
        page = target
    }
    fun goMain(tab: MainTab) { mainTab = tab; page = Page.MAIN }
    fun back() { page = Page.MAIN }
    var chat by mutableStateOf<List<ChatMessageEntity>>(emptyList())
    var memories by mutableStateOf<List<MemoryEntity>>(emptyList())
    var notes by mutableStateOf<List<NoteEntity>>(emptyList())
    var activity by mutableStateOf<List<ActivityEntity>>(emptyList())
    var toolRuns by mutableStateOf<List<ToolRunEntity>>(emptyList())
    var reminders by mutableStateOf<List<ReminderEntity>>(emptyList())
    var documents by mutableStateOf<List<DocumentEntity>>(emptyList())
    var recordings by mutableStateOf<List<RecordingEntity>>(emptyList())
    var skillRuns by mutableStateOf<List<SkillRunEntity>>(emptyList())
    var notifications by mutableStateOf<List<NotificationEntity>>(emptyList())
    var screenScans by mutableStateOf<List<ScreenScanEntity>>(emptyList())
    var weatherText by mutableStateOf<String?>(null)
    var weatherBusy by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var streamingText by mutableStateOf<String?>(null)
    var provider by mutableStateOf(prefs.provider())
    var hasKey by mutableStateOf(secrets.has("provider_key"))
    var darkMode by mutableStateOf(prefs.darkMode)
    var ttsEnabled by mutableStateOf(prefs.ttsEnabled)
    var pendingToolCall by mutableStateOf<ToolCallRequest?>(null)
    var toast by mutableStateOf<String?>(null)

    var tts: TextToSpeech? = null
    var ttsReady = false
    private var afterSpeech: (() -> Unit)? = null

    fun initTts() {
        if (tts != null) return
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale("id", "ID"))
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ttsReady) tts?.setLanguage(Locale.getDefault())
                tts?.setSpeechRate(prefs.ttsRate)
                tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(id: String?) { scope.launch(Dispatchers.Main) { speaking = true } }
                    override fun onDone(id: String?) { speechFinished() }
                    @Deprecated("deprecated") override fun onError(id: String?) { speechFinished() }
                })
            }
        }
    }

    private fun speechFinished() {
        scope.launch(Dispatchers.Main) {
            speaking = false
            val cb = afterSpeech; afterSpeech = null
            cb?.invoke()
        }
    }

    /**
     * Bacakan teks. [force] = tetap bicara walau TTS umum mati (mode suara).
     * [after] dipanggil sekali setelah TTS selesai/gagal — dipakai percakapan
     * suara berkelanjutan untuk mendengarkan lagi. Tidak pernah always-listening.
     */
    fun speak(text: String, force: Boolean = false, after: (() -> Unit)? = null) {
        if (!ttsEnabled && !force) { after?.invoke(); return }
        initTts()
        afterSpeech = after
        scope.launch(Dispatchers.Main) {
            // Tunggu mesin TTS siap sebentar agar ucapan pertama tidak hilang.
            var waited = 0
            while (!ttsReady && waited < 1500) { delay(100); waited += 100 }
            val result = tts?.speak(text.take(500), TextToSpeech.QUEUE_FLUSH, null, "nova")
            if (result == TextToSpeech.ERROR || tts == null) speechFinished()
        }
    }

    fun stopSpeaking() { afterSpeech = null; tts?.stop(); speaking = false }

    fun refresh() {
        scope.launch(Dispatchers.IO) {
            val c = dao.allChat(); val m = dao.allMemories(); val n = dao.allNotes()
            val a = dao.recentActivity(); val t = dao.recentToolRuns()
            val r = dao.upcomingReminders(System.currentTimeMillis())
            val d = dao.allDocuments(); val rec = dao.allRecordings(); val sk = dao.recentSkillRuns()
            val notif = try { dao.notificationsToday(startOfToday()) } catch (e: Exception) { emptyList() }
            val scans = try { dao.recentScreenScans() } catch (e: Exception) { emptyList() }
            withContext(Dispatchers.Main) {
                chat = c; memories = m; notes = n; activity = a; toolRuns = t
                reminders = r; documents = d; recordings = rec; skillRuns = sk; notifications = notif; screenScans = scans
                hasKey = secrets.has("provider_key")
            }
        }
    }

    fun logActivity(text: String) {
        scope.launch(Dispatchers.IO) { dao.insertActivity(ActivityEntity(text = text)); refresh() }
    }

    /** AI benar-benar boleh dipakai: terpasang DAN kemampuan Obrolan AI menyala. */
    fun aiUsable(): Boolean = aiConfigured() && prefs.capabilityEnabled("obrolan_ai")

    fun aiConfigured(): Boolean = (hasKey && provider.baseUrl.isNotBlank() && provider.model.isNotBlank()) ||
        (provider.providerId == "webhook" && prefs.webhookUrl.isNotBlank())
    fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    fun styledPrompt(): String = prefs.systemPrompt + "\n" + AnswerStyle.instruction(prefs.answerStyle)

    fun searchHits(query: String): List<SearchHit> {
        val items = mutableListOf<SearchHit>()
        notes.forEach { items.add(SearchHit("Catatan", it.text.take(60), it.text, 0.0, it.createdAt)) }
        memories.forEach {
            val cat = MemoryCategory.entries.firstOrNull { c -> c.name == it.category }?.label ?: it.category
            items.add(SearchHit("Memori", cat, it.text, 0.0, it.updatedAt))
        }
        chat.forEach { items.add(SearchHit("Obrolan", if (it.role == "user") "Kamu" else "Jovi Mate", it.content, 0.0, it.createdAt)) }
        documents.forEach { items.add(SearchHit("Dokumen", it.name, it.summary.ifBlank { it.text.take(600) }, 0.0, it.createdAt)) }
        recordings.forEach { items.add(SearchHit("Rekaman", it.title, it.summary.ifBlank { it.transcript }, 0.0, it.createdAt)) }
        return SemanticSearch.search(query, items)
    }

    fun searchData(query: String): String {
        val hits = searchHits(query).take(8)
        return if (hits.isEmpty()) "Tidak ditemukan \"$query\" di catatan, memori, obrolan, dokumen, atau rekaman Jovi Mate."
        else "Hasil cari \"$query\":\n" + hits.joinToString("\n• ", prefix = "• ") {
            "${it.kind}: ${SemanticSearch.snippetAround(it.snippet, query, 50)}"
        }
    }

    fun logSkill(skillId: String, detail: String) {
        scope.launch(Dispatchers.IO) {
            dao.insertSkillRun(SkillRunEntity(skillId = skillId, detail = detail.take(200)))
            dao.insertActivity(ActivityEntity(text = "Kemampuan ${SkillCatalog.byId(skillId)?.name ?: skillId}: ${detail.take(110)}"))
            refresh()
        }
    }

    fun fetchWeather() {
        val city = prefs.weatherCity.trim()
        if (city.isBlank() || weatherBusy) return
        weatherBusy = true
        scope.launch {
            try {
                weatherText = withContext(Dispatchers.IO) { WeatherClient.fetch(city) }
            } catch (e: Exception) {
                weatherText = "Cuaca belum bisa diambil. Periksa internet lalu coba lagi ya."
            }
            weatherBusy = false
        }
    }

    /** Jalankan tool; kembalikan pesan hasil. Tool sensitif dari AI harus lewat konfirmasi dulu. */
    fun executeTool(name: String, args: Map<String, Any?>): String {
        val capId = when (name) {
            "buat_catatan" -> "catatan"
            "buat_pengingat", "tambah_jadwal", "tambah_tugas" -> "pengingat"
            "buka_aplikasi" -> "buka_aplikasi"
            "cari_data" -> "cari_data"
            "simpan_memori" -> "ingatan"
            "kontrol_perangkat" -> "kontrol_perangkat"
            else -> null
        }
        if (capId != null && !prefs.capabilityEnabled(capId)) {
            return "Kemampuan ${CapabilityCatalog.byId(capId)?.title ?: ""} sedang mati, " +
                "jadi tidak kujalankan. Nyalakan lagi di Kemampuan ya."
        }
        val result = when (name) {
            "buat_catatan" -> {
                val teks = args["teks"].asString().ifBlank { return "Catatan kosong, tidak disimpan." }
                scope.launch(Dispatchers.IO) { dao.insertNote(NoteEntity(text = teks)); refresh() }
                "Catatan disimpan: $teks"
            }
            "buat_pengingat" -> {
                val menit = (args["menit"] as? Double)?.toInt() ?: args["menit"].asString().toIntOrNull() ?: return "Menit pengingat tidak valid."
                val teks = args["teks"].asString().ifBlank { "Pengingat" }
                if (menit !in 1..10080) return "Pengingat harus 1 menit sampai 7 hari."
                val at = ReminderScheduler.scheduleInMinutes(context, menit, teks)
                scope.launch(Dispatchers.IO) { dao.insertReminder(ReminderEntity(text = teks, atMillis = at)); refresh() }
                "Pengingat dibuat untuk ${SimpleDateFormat("HH:mm", Locale("id","ID")).format(Date(at))}: $teks"
            }
            "buka_aplikasi" -> {
                val nama = args["nama"].asString()
                val opened = AppLauncher.openByName(context, nama)
                if (opened != null) "Membuka $opened." else "Aplikasi \"$nama\" tidak ditemukan di HP ini."
            }
            "cari_data" -> searchData(args["kata"].asString())
            "simpan_memori" -> {
                if (!prefs.memoryEnabled) return "Memori sedang dimatikan di Pengaturan. Aktifkan dulu untuk menyimpan memori."
                val teks = args["teks"].asString().ifBlank { return "Memori kosong, tidak disimpan." }
                val cat = MemoryCategory.entries.firstOrNull { it.name == args["kategori"].asString() } ?: MemoryCategory.PENTING
                scope.launch(Dispatchers.IO) { dao.insertMemory(MemoryEntity(category = cat.name, text = teks)); refresh() }
                "Disimpan ke memori (${cat.label}): $teks"
            }
            "tambah_jadwal" -> {
                val teks = args["teks"].asString().ifBlank { return "Jadwal kosong, tidak disimpan." }
                val menit = (args["menit"] as? Double)?.toInt() ?: args["menit"].asString().toIntOrNull()
                if (menit != null && menit in 1..10080) {
                    val at = ReminderScheduler.scheduleInMinutes(context, menit, teks)
                    scope.launch(Dispatchers.IO) { dao.insertReminder(ReminderEntity(text = teks, atMillis = at)); refresh() }
                    "Jadwal lokal ditambah untuk ${SimpleDateFormat("EEEE HH:mm", Locale("id","ID")).format(Date(at))}: $teks (lokal di Jovi Mate, bukan Google Calendar)"
                } else {
                    scope.launch(Dispatchers.IO) { dao.insertNote(NoteEntity(text = "Jadwal: $teks")); refresh() }
                    "Jadwal lokal disimpan sebagai catatan agenda: $teks (lokal di Jovi Mate, bukan Google Calendar)"
                }
            }
            "tambah_tugas" -> {
                val teks = args["teks"].asString().ifBlank { return "Tugas kosong, tidak disimpan." }
                scope.launch(Dispatchers.IO) { dao.insertNote(NoteEntity(text = "Tugas: $teks")); refresh() }
                "Tugas lokal ditambah: $teks (lokal di Jovi Mate, bukan Google Tasks)"
            }
            "kontrol_perangkat" -> {
                val f = DeviceFeature.entries.firstOrNull { it.name == args["fitur"].asString() }
                    ?: DeviceCommands.parse(args["fitur"].asString())
                    ?: return "Fitur perangkat tidak dikenal."
                DeviceControl.run(context, f)
            }
            else -> "Alat bantu \"$name\" tidak dikenal."
        }
        scope.launch(Dispatchers.IO) {
            dao.insertToolRun(ToolRunEntity(toolId = name, detail = result.take(200)))
            dao.insertActivity(ActivityEntity(text = "Alat bantu ${ToolRegistry.byId(name)?.name ?: name}: ${result.take(120)}"))
            refresh()
        }
        return result
    }

    /** Perintah lokal; null bila bukan perintah lokal (lanjut ke AI / pesan bantuan). */
    fun runLocalCommand(raw: String): String? {
        return when (val cmd = CommandParser.parse(raw)) {
            is LocalCommand.OpenApp -> executeTool("buka_aplikasi", mapOf("nama" to cmd.appName))
            is LocalCommand.ReminderIn -> executeTool("buat_pengingat", mapOf("menit" to cmd.minutes.toDouble(), "teks" to cmd.text))
            is LocalCommand.ReminderAt -> {
                if (!prefs.capabilityEnabled("pengingat"))
                    return "Kemampuan Pengingat & Jadwal sedang mati, jadi pengingat tidak kubuat. Nyalakan lagi di Kemampuan ya."
                val at = ReminderScheduler.scheduleAtTime(context, cmd.hour, cmd.minute, cmd.text)
                scope.launch(Dispatchers.IO) { dao.insertReminder(ReminderEntity(text = cmd.text, atMillis = at)); refresh() }
                logActivity("Pengingat jam ${cmd.hour}:${"%02d".format(cmd.minute)}: ${cmd.text}")
                "Pengingat dibuat untuk ${SimpleDateFormat("EEEE HH:mm", Locale("id","ID")).format(Date(at))}: ${cmd.text}"
            }
            is LocalCommand.Note -> executeTool("buat_catatan", mapOf("teks" to cmd.text))
            is LocalCommand.SaveMemory -> executeTool("simpan_memori", mapOf("teks" to cmd.text, "kategori" to cmd.category.name))
            is LocalCommand.SearchData ->
                if (!prefs.capabilityEnabled("cari_data"))
                    "Kemampuan Cari di Jovi Mate sedang mati. Nyalakan lagi di Kemampuan ya."
                else searchData(cmd.query)
            is LocalCommand.Device -> executeTool("kontrol_perangkat", mapOf("fitur" to cmd.feature.name))
            is LocalCommand.AddTask -> executeTool("tambah_tugas", mapOf("teks" to cmd.text))
            is LocalCommand.AddSchedule -> executeTool("tambah_jadwal",
                mapOf("teks" to cmd.text, "menit" to (cmd.minutes?.toDouble() ?: "")))
            LocalCommand.AskTime -> "Sekarang jam ${SimpleDateFormat("HH:mm", Locale("id","ID")).format(Date())}."
            LocalCommand.AskDate -> "Hari ini ${SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id","ID")).format(Date())}."
            LocalCommand.Help -> CommandParser.helpText
            LocalCommand.Unknown -> null
        }
    }

    fun sendChat(raw: String, imageDataUrl: String? = null, fromVoice: Boolean = false,
                 speakAnswer: Boolean = false, onAnswerDone: (() -> Unit)? = null) {
        val text = raw.trim()
        if (text.isEmpty() || busy) return
        busy = true
        if (fromVoice) logActivity("Suara: $text")
        var answerCallbackFired = false
        fun deliverAnswer(answer: String?) {
            if (answerCallbackFired) return
            answerCallbackFired = true
            if (answer != null) speak(answer, force = speakAnswer, after = onAnswerDone)
            else onAnswerDone?.invoke()
        }
        scope.launch {
            val storedText = if (imageDataUrl != null) "$text\n[📎 gambar terlampir — dikirim ke layanan AI dengan persetujuan]" else text
            withContext(Dispatchers.IO) { dao.insertChat(ChatMessageEntity(role = "user", content = storedText)) }
            refresh()
            delay(60)
            val local = if (imageDataUrl == null) runLocalCommand(text) else null
            if (local != null) {
                withContext(Dispatchers.IO) { dao.insertChat(ChatMessageEntity(role = "assistant", content = local)) }
                refresh(); deliverAnswer(local); busy = false
                return@launch
            }
            if (imageDataUrl != null && !prefs.capabilityEnabled("lampiran")) {
                val msg = "Kemampuan Lampiran sedang mati, jadi gambar tidak kukirim. Nyalakan lagi di Kemampuan ya."
                withContext(Dispatchers.IO) { dao.insertChat(ChatMessageEntity(role = "assistant", content = msg)) }
                refresh(); deliverAnswer(msg); busy = false
                return@launch
            }
            if (!aiConfigured()) {
                val msg = "Itu di luar perintah lokal, dan AI belum terpasang. " +
                    "Pasang kunci AI di Pengaturan untuk obrolan AI penuh, atau ketik \"bantuan\" untuk perintah lokal."
                withContext(Dispatchers.IO) { dao.insertChat(ChatMessageEntity(role = "assistant", content = msg)) }
                refresh(); deliverAnswer(msg); busy = false
                return@launch
            }
            if (!prefs.capabilityEnabled("obrolan_ai")) {
                val msg = "Kemampuan Obrolan AI sedang mati, jadi pertanyaanmu tidak kukirim ke mana pun. " +
                    "Perintah lokal tetap bisa, atau nyalakan lagi di Kemampuan."
                withContext(Dispatchers.IO) { dao.insertChat(ChatMessageEntity(role = "assistant", content = msg)) }
                refresh(); deliverAnswer(msg); busy = false
                return@launch
            }
            try {
                if (provider.providerId == "webhook") {
                    val answer = withContext(Dispatchers.IO) {
                        WebhookClient(prefs.webhookUrl).chat(styledPrompt(), text, prefs.answerStyle)
                    }.ifBlank { "Jawaban kosong dari layananmu. Coba lagi ya." }
                    withContext(Dispatchers.IO) { dao.insertChat(ChatMessageEntity(role = "assistant", content = answer)) }
                    refresh(); deliverAnswer(answer); busy = false
                    return@launch
                }
                val key = secrets.get("provider_key") ?: throw IllegalStateException("Kunci AI tidak bisa dibaca. Pasang ulang di Pengaturan.")
                val client = AiClient(provider, key)
                val history = withContext(Dispatchers.IO) {
                    dao.allChat().takeLast(20).map { ChatTurn(it.role, it.content) }
                }.toMutableList()
                if (imageDataUrl != null && history.isNotEmpty()) {
                    history[history.lastIndex] = ChatTurn("user", text, imageDataUrl)
                }
                val enabledTools = ToolRegistry.tools.filter { prefs.toolEnabled(it.id) }.map { it.id }.toSet()
                if (prefs.streamEnabled) {
                    streamingText = ""
                    val full = withContext(Dispatchers.IO) {
                        client.chatStream(styledPrompt(), history) { delta ->
                            scope.launch(Dispatchers.Main) { streamingText = (streamingText ?: "") + delta }
                        }
                    }
                    streamingText = null
                    val answer = full.ifBlank { "Jawaban kosong. Coba tanya lagi ya." }
                    withContext(Dispatchers.IO) { dao.insertChat(ChatMessageEntity(role = "assistant", content = answer)) }
                    refresh(); deliverAnswer(answer)
                } else {
                    val reply = withContext(Dispatchers.IO) {
                        client.chat(styledPrompt(), history, ToolRegistry.openAiToolDefinitions(enabledTools))
                    }
                    if (reply.content.isNotBlank()) {
                        withContext(Dispatchers.IO) { dao.insertChat(ChatMessageEntity(role = "assistant", content = reply.content)) }
                        deliverAnswer(reply.content)
                    }
                    // Tool calling: yang tidak sensitif jalan langsung, yang sensitif minta konfirmasi.
                    for (call in reply.toolCalls) {
                        val def = ToolRegistry.byId(call.name)
                        if (def == null || call.name !in enabledTools) {
                            withContext(Dispatchers.IO) {
                                dao.insertChat(ChatMessageEntity(role = "assistant", content = "AI meminta alat bantu \"${call.name}\" yang tidak aktif, jadi tidak dijalankan."))
                            }
                        } else if (def.sensitive) {
                            pendingToolCall = call
                        } else {
                            val args = try { Json.parse(call.argumentsJson).asMap() } catch (e: Exception) { emptyMap() }
                            val result = executeTool(call.name, args)
                            withContext(Dispatchers.IO) {
                                dao.insertChat(ChatMessageEntity(role = "assistant", content = result))
                            }
                        }
                    }
                    if (reply.content.isBlank() && reply.toolCalls.isEmpty()) {
                        withContext(Dispatchers.IO) {
                            dao.insertChat(ChatMessageEntity(role = "assistant", content = "Jawaban kosong. Coba tanya lagi ya."))
                        }
                    }
                    deliverAnswer(null) // jawaban tool/kosong: percakapan suara tetap lanjut
                    refresh()
                }
            } catch (e: Exception) {
                streamingText = null
                // Hanya pesan ramah yang sudah disiapkan yang ditampilkan, bukan error mentah.
                val msg = (e as? IllegalStateException)?.message?.takeIf { it.isNotBlank() }
                    ?: "AI sedang tidak bisa dihubungi. Coba lagi sebentar lagi, atau pakai perintah lokal."
                withContext(Dispatchers.IO) { dao.insertChat(ChatMessageEntity(role = "assistant", content = msg)) }
                refresh(); deliverAnswer(msg)
            }
            busy = false
        }
    }

    /** Ulangi jawaban: kirim ulang prompt user terakhir (tanpa lampiran). */
    fun regenerate() {
        val lastUser = chat.lastOrNull { it.role == "user" }?.content
            ?.substringBefore("\n[📎")?.trim()
        if (lastUser.isNullOrBlank() || busy) { toast = "Belum ada prompt untuk diulangi."; return }
        sendChat(lastUser)
    }

    fun confirmPendingTool(approved: Boolean) {
        val call = pendingToolCall ?: return
        pendingToolCall = null
        scope.launch {
            val msg = if (!approved) {
                "Baik, tindakan \"${ToolRegistry.byId(call.name)?.name ?: call.name}\" dibatalkan."
            } else {
                val args = try { Json.parse(call.argumentsJson).asMap() } catch (e: Exception) { emptyMap() }
                executeTool(call.name, args)
            }
            withContext(Dispatchers.IO) { dao.insertChat(ChatMessageEntity(role = "assistant", content = msg)) }
            refresh()
        }
    }

    fun requestNotificationPermissionIfNeeded(activity: ComponentActivity) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = NovaState(this)
        state.refresh()
        if (state.prefs.edgeEnabled) EdgeOverlayService.start(this)
        val overlayQ = intent?.getStringExtra("overlay_question")
            ?: getSharedPreferences("nova_prefs", MODE_PRIVATE).getString("overlay_question", null)
        if (!overlayQ.isNullOrBlank()) {
            val ctxText = getSharedPreferences("nova_prefs", MODE_PRIVATE)
                .getString("overlay_question_context", "") ?: ""
            getSharedPreferences("nova_prefs", MODE_PRIVATE).edit()
                .remove("overlay_question").remove("overlay_question_context").apply()
            state.goMain(MainTab.ASISTEN)
            state.sendChat(if (ctxText.isBlank()) overlayQ
                else "$overlayQ\n\nIsi layar:\n${ctxText.take(4000)}")
        }
        setContent { NovaApp(state) }
    }
}


// v8: biru elektrik -> ungu neon di atas hitam AMOLED pekat.
val NovaBlue = Color(0xFF3B82F6)
val NovaBlueDark = Color(0xFF60A5FA)
val NovaViolet = Color(0xFF8B5CF6)
val NovaSparkle = Color(0xFFF5B921)
val NovaGradient = Brush.linearGradient(listOf(NovaBlue, NovaViolet))
val NovaGlassBorder = Brush.linearGradient(
    listOf(NovaBlue.copy(alpha = 0.55f), NovaViolet.copy(alpha = 0.55f)))

@Composable
fun NovaApp(state: NovaState) {
    val systemDark = isSystemInDarkTheme()
    val dark = state.darkMode ?: systemDark // "Ikut HP" benar-benar mengikuti HP
    val colors = if (dark) darkColorScheme(
        primary = NovaBlue, secondary = NovaViolet,
        background = Color(0xFF050508), surface = Color(0xFF101018),
        surfaceVariant = Color(0xFF181824), onBackground = Color(0xFFF2F4FA), onSurface = Color(0xFFF2F4FA),
        onSurfaceVariant = Color(0xFFA7ABB8), outline = Color(0xFF2A2F4A),
        onPrimary = Color.White,
    ) else lightColorScheme(
        primary = NovaBlue, secondary = NovaSparkle,
        background = Color(0xFFF3F4FA), surface = Color.White,
        surfaceVariant = Color(0xFFECEEF6), onBackground = Color(0xFF111318), onSurface = Color(0xFF111318),
        onSurfaceVariant = Color(0xFF7A7F8C), outline = Color(0xFFE2E4EF),
        onPrimary = Color.White,
    )
    MaterialTheme(colorScheme = colors) {
        val context = LocalContext.current
        LaunchedEffect(state.toast) {
            state.toast?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show(); state.toast = null }
        }
        Scaffold(
            bottomBar = {
                val haptic = LocalHapticFeedback.current
                Surface(shadowElevation = 10.dp,
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.94f)) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = state.mainTab == tab && state.page == Page.MAIN
                            Column(
                                Modifier.clip(RoundedCornerShape(18.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                                    .clickable { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.goMain(tab) }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(tab.glyph, fontSize = 20.sp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                                Text(tab.label, fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                            }
                        }
                    }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                // Cahaya ambient biru-ungu lembut di belakang kartu kaca.
                // Blur sungguhan mahal di HP kelas menengah; ini pendekatan
                // gradasi radial yang ringan.
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(NovaBlue.copy(alpha = 0.16f), Color.Transparent)),
                        radius = size.width * 0.75f,
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.06f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(NovaViolet.copy(alpha = 0.14f), Color.Transparent)),
                        radius = size.width * 0.70f,
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.92f, size.height * 0.34f),
                    )
                }
                DynamicGlowWave(
                    active = state.listening || state.busy || state.speaking,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(96.dp),
                )
                AnimatedContent(
                    targetState = state.page to state.mainTab,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 24 }) togetherWith
                            fadeOut(tween(160))
                    },
                    label = "pageTransition",
                ) { (page, tab) ->
                    when (page) {
                        Page.MAIN -> when (tab) {
                            MainTab.HOME -> BerandaV7Screen(state)
                            MainTab.ASISTEN -> AsistenV6Screen(state)
                            MainTab.PENGATURAN -> PengaturanV7Screen(state)
                        }
                        Page.CHAT -> InnerPage(state, "Obrolan") { ChatScreen(state) }
                        Page.VOICE -> InnerPage(state, "Asisten Suara") { VoiceScreen(state) }
                        Page.FILES -> InnerPage(state, "Dokumen") { FilesScreen(state) }
                        Page.MEMORY -> InnerPage(state, "Ingatan") { MemoryScreen(state) }
                        Page.AGENT -> InnerPage(state, "Alat & Kemampuan") { AgentScreen(state) }
                        Page.AUTOMATION -> InnerPage(state, "Pengaturan") { PengaturanV7Screen(state) }
                        Page.SETTINGS -> InnerPage(state, "Pengaturan") { PengaturanV7Screen(state) }
                        Page.VISION -> InnerPage(state, "Pindai Gambar") { VisionScreen(state) }
                        Page.RECORDER -> InnerPage(state, "Perekam Cerdas") { RecorderScreen(state) }
                        Page.SEARCH -> InnerPage(state, "Cari di Jovi Mate") { SearchScreen(state) }
                        Page.SKILLS -> InnerPage(state, "Kemampuan") { KemampuanScreen(state) }
                        Page.PERMISSIONS -> InnerPage(state, "Panduan Izin") { PermissionGuideScreen(state) }
                    }
                }
            }
        }
        state.pendingToolCall?.let { call ->
            AlertDialog(
                onDismissRequest = { state.confirmPendingTool(false) },
                title = { Text("Konfirmasi tindakan AI") },
                text = { Text("AI meminta menjalankan:\n\n${ToolRegistry.describeCall(call.name, call.argumentsJson)}\n\nJalankan?") },
                confirmButton = { TextButton(onClick = { state.confirmPendingTool(true) }) { Text("Jalankan") } },
                dismissButton = { TextButton(onClick = { state.confirmPendingTool(false) }) { Text("Batal") } },
            )
        }
    }
}

@Composable
fun InnerPage(state: NovaState, title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { state.back() }) { Text("‹ Kembali", fontSize = 15.sp) }
            Spacer(Modifier.weight(1f))
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
fun NovaCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    // Kartu kaca: permukaan semi-transparan + tepi gradasi biru->ungu.
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Card(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.72f else 0.92f)),
        border = BorderStroke(1.dp, if (dark) NovaGlassBorder
            else Brush.linearGradient(listOf(
                MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.outline))),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) { Column(Modifier.padding(18.dp), content = content) }
}

/** Gelombang cahaya biru halus di bawah layar; bereaksi saat mendengar/berpikir/berbicara. */
@Composable
fun DynamicGlowWave(active: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "glow")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 1400 else 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ), label = "glowPhase",
    )
    androidx.compose.foundation.Canvas(modifier) {
        val amp = if (active) size.height * 0.34f else size.height * 0.14f
        val baseY = size.height * 0.78f
        for (layer in 0..2) {
            val path = androidx.compose.ui.graphics.Path()
            path.moveTo(0f, size.height)
            var x = 0f
            while (x <= size.width) {
                val y = baseY + kotlin.math.sin((x / size.width * 2.2f * Math.PI + phase + layer * 1.1f).toDouble()).toFloat() * amp * (1f - layer * 0.22f)
                path.lineTo(x, y)
                x += 14f
            }
            path.lineTo(size.width, size.height)
            path.close()
            drawPath(
                path,
                brush = Brush.horizontalGradient(
                    listOf(
                        NovaBlue.copy(alpha = if (active) 0.32f - layer * 0.07f else 0.14f - layer * 0.03f),
                        NovaViolet.copy(alpha = if (active) 0.32f - layer * 0.07f else 0.14f - layer * 0.03f),
                    )
                ),
            )
        }
    }
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(bottom = 4.dp)) {
        Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp))
}

@Composable
fun StatusPill(text: String, ok: Boolean) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background((if (ok) Color(0xFF1FA971) else Color(0xFFF39C12)).copy(alpha = 0.15f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            color = if (ok) Color(0xFF1FA971) else Color(0xFFB7791F))
    }
}

enum class OrbMode { IDLE, LISTENING, THINKING, SPEAKING }

fun orbMode(state: NovaState): OrbMode = when {
    state.listening -> OrbMode.LISTENING
    state.speaking -> OrbMode.SPEAKING
    state.busy -> OrbMode.THINKING
    else -> OrbMode.IDLE
}

/**
 * Orb AI gradien biru→violet orisinal Jovi Mate dengan cincin glow.
 * Listening: cincin berdenyut cepat. Thinking: busur berputar.
 * Speaking: denyut sedang. Idle: napas halus.
 */
@Composable
fun GradientOrb(size: Int = 120, active: Boolean = false, glyph: String = "✦",
                mode: OrbMode? = null, onClick: (() -> Unit)? = null) {
    val effective = mode ?: if (active) OrbMode.THINKING else OrbMode.IDLE
    val pulseMs = when (effective) {
        OrbMode.LISTENING -> 620; OrbMode.SPEAKING -> 480
        OrbMode.THINKING -> 1100; OrbMode.IDLE -> 2200
    }
    val transition = rememberInfiniteTransition(label = "orb")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (effective == OrbMode.IDLE) 1.04f else 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(pulseMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "orbScale",
    )
    val ringAlpha by transition.animateFloat(
        initialValue = 0.18f,
        targetValue = if (effective == OrbMode.IDLE) 0.30f else 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(pulseMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ), label = "orbRing",
    )
    val spin by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ), label = "orbSpin",
    )
    Box(Modifier.size((size * 1.28f).dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f - 3.dp.toPx()
            drawCircle(
                brush = NovaGradient, radius = r, alpha = ringAlpha,
                style = Stroke(width = 2.5.dp.toPx()),
            )
            if (effective == OrbMode.THINKING) {
                drawArc(
                    brush = NovaGradient, startAngle = spin, sweepAngle = 110f,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(
                        center.x - r, center.y - r),
                    size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                    style = Stroke(width = 4.dp.toPx()),
                )
            }
        }
        Box(
            Modifier.size(size.dp).scale(scale).clip(CircleShape).background(NovaGradient)
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(glyph, fontSize = (size / 3).sp, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun EmptyState(text: String) {
    NovaCard {
        Text("✦", fontSize = 22.sp, color = NovaSparkle)
        Spacer(Modifier.height(6.dp))
        Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
    }
}

fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Bagikan"))
}

fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText("Jovi Mate", text))
}
