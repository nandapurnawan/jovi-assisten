package com.novaai.app.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Logika murni v5 (tanpa Android) agar bisa di-unit-test. */

// ---------- Ringkasan notifikasi: kelompok per kategori ----------
data class NotifGroup(
    val category: NotifCategory,
    val items: List<NotifSummary>,
) {
    val count: Int get() = items.size
    fun header(): String = "${category.label} ($count)"
}

object NotificationGrouping {
    /** Urutan tampil tetap: paket, jadwal, tagihan, pesan, lainnya. Grup kosong dibuang. */
    private val order = listOf(
        NotifCategory.PAKET, NotifCategory.JADWAL, NotifCategory.TAGIHAN,
        NotifCategory.PESAN, NotifCategory.LAIN,
    )

    fun groups(items: List<NotifSummary>): List<NotifGroup> =
        order.mapNotNull { cat ->
            val inCat = items.filter { it.category == cat }.sortedByDescending { it.atMillis }
            if (inCat.isEmpty()) null else NotifGroup(cat, inCat)
        }

    /** Contoh: "2 paket • 1 tagihan • 3 pesan" — hanya kategori yang ada. */
    fun summaryLine(items: List<NotifSummary>): String {
        val short = mapOf(
            NotifCategory.PAKET to "paket", NotifCategory.JADWAL to "jadwal",
            NotifCategory.TAGIHAN to "tagihan", NotifCategory.PESAN to "pesan",
            NotifCategory.LAIN to "lainnya",
        )
        return groups(items).joinToString(" • ") { "${it.count} ${short[it.category]}" }
    }
}

// ---------- Agenda kalender perangkat (hari ini & besok, lokal saja) ----------
data class DeviceEvent(
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
    val allDay: Boolean = false,
    val location: String = "",
)

data class AgendaSection(val label: String, val events: List<DeviceEvent>)

object CalendarAgenda {
    private fun startOfDay(now: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** Jendela query: awal hari ini sampai akhir besok (eksklusif). */
    fun window(now: Long): Pair<Long, Long> {
        val start = startOfDay(now)
        val c = Calendar.getInstance()
        c.timeInMillis = start
        c.add(Calendar.DAY_OF_YEAR, 2)
        return start to c.timeInMillis
    }

    /** 0 = hari ini, 1 = besok, selain itu null (di luar jendela agenda). */
    fun dayOffset(eventBegin: Long, now: Long): Int? {
        val start = startOfDay(now)
        val dayMs = 24L * 3600_000
        // Acara yang sedang berjalan (mulai kemarin, belum selesai) tetap hari ini.
        return when {
            eventBegin < start -> 0
            eventBegin < start + dayMs -> 0
            eventBegin < start + 2 * dayMs -> 1
            else -> null
        }
    }

    fun sections(events: List<DeviceEvent>, now: Long): List<AgendaSection> {
        val today = mutableListOf<DeviceEvent>()
        val tomorrow = mutableListOf<DeviceEvent>()
        events.sortedWith(compareBy({ it.beginMillis }, { it.title.lowercase() })).forEach { e ->
            when (dayOffset(e.beginMillis, now)) {
                0 -> today.add(e)
                1 -> tomorrow.add(e)
            }
        }
        return listOf(
            AgendaSection("Hari ini", today),
            AgendaSection("Besok", tomorrow),
        )
    }

    fun formatEvent(e: DeviceEvent): String {
        val time = if (e.allDay) "Sepanjang hari" else {
            val fmt = SimpleDateFormat("HH:mm", Locale("id", "ID"))
            val end = if (e.endMillis > e.beginMillis) "–${fmt.format(Date(e.endMillis))}" else ""
            "${fmt.format(Date(e.beginMillis))}$end"
        }
        val loc = if (e.location.isNotBlank()) " • ${e.location}" else ""
        return "$time  ${e.title.ifBlank { "(tanpa judul)" }}$loc"
    }
}

// ---------- Percakapan suara berkelanjutan (bukan always-listening) ----------
enum class VoicePhase { IDLE, LISTENING, THINKING, SPEAKING, STOPPED }

/**
 * State machine percakapan suara: dengar → pikir → bicara → dengar lagi,
 * sampai user menekan berhenti, pengenalan suara dibatalkan, atau batas
 * putaran tercapai. Mikrofon hanya aktif setelah jawaban TTS selesai.
 */
data class VoiceConversationState(
    val phase: VoicePhase = VoicePhase.IDLE,
    val round: Int = 0,
    val maxRounds: Int = MAX_ROUNDS,
) {
    val active: Boolean get() = phase == VoicePhase.LISTENING ||
        phase == VoicePhase.THINKING || phase == VoicePhase.SPEAKING

    fun start(): VoiceConversationState =
        if (active) this else copy(phase = VoicePhase.LISTENING, round = 1)

    fun onHeard(): VoiceConversationState =
        if (phase == VoicePhase.LISTENING) copy(phase = VoicePhase.THINKING) else this

    fun onAnswerReady(): VoiceConversationState =
        if (phase == VoicePhase.THINKING) copy(phase = VoicePhase.SPEAKING) else this

    /** TTS selesai: dengar lagi bila putaran masih di bawah batas, selain itu berhenti rapi. */
    fun onTtsDone(): VoiceConversationState = when {
        !active -> this
        round >= maxRounds -> copy(phase = VoicePhase.STOPPED)
        else -> copy(phase = VoicePhase.LISTENING, round = round + 1)
    }

    /** User membatalkan pengenalan suara / tidak ada suara: berhenti, jangan memaksa dengar lagi. */
    fun onCancelled(): VoiceConversationState =
        if (active) copy(phase = VoicePhase.STOPPED) else this

    fun stop(): VoiceConversationState =
        if (phase == VoicePhase.IDLE) this else copy(phase = VoicePhase.STOPPED)

    fun statusText(): String = when (phase) {
        VoicePhase.IDLE -> "Mode percakapan suara belum aktif"
        VoicePhase.LISTENING -> "Mendengarkan… (putaran $round dari $maxRounds)"
        VoicePhase.THINKING -> "Jovi Mate sedang berpikir… (putaran $round dari $maxRounds)"
        VoicePhase.SPEAKING -> "Jovi Mate sedang bicara… setelah selesai akan mendengarkan lagi"
        VoicePhase.STOPPED -> "Percakapan suara berhenti"
    }

    companion object { const val MAX_ROUNDS = 8 }
}

// ---------- Chip saran perintah (Beranda & overlay) ----------
object SuggestionChips {
    fun forHome(aiConfigured: Boolean, hasReminders: Boolean): List<String> {
        val base = mutableListOf(
            "Jam berapa sekarang?",
            "Tanggal berapa hari ini?",
            "Ingatkan 30 menit lagi minum",
            "Catat …",
            "Nyalakan senter",
        )
        if (hasReminders) base.add(2, "Tambah tugas …")
        if (aiConfigured) base.add("Ringkas hariku")
        else base.add("Bantuan")
        return base
    }

    fun forOverlay(): List<String> = listOf(
        "Jam berapa sekarang?",
        "Nyalakan senter",
        "Matikan senter",
        "Buka wifi",
        "Bantuan",
    )
}
