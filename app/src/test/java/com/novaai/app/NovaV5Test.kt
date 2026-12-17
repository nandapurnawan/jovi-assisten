package com.novaai.app

import com.novaai.app.core.*
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class NovaV5Test {

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        val c = Calendar.getInstance()
        c.set(year, month - 1, day, hour, minute, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    // ---------- Pengelompokan notifikasi ----------
    @Test fun notifGroupingOrdersAndCounts() {
        val now = 1_700_000_000_000L
        val items = listOf(
            NotifSummary(NotifCategory.PESAN, "WhatsApp", "Manager", "Shift pagi", now - 1000),
            NotifSummary(NotifCategory.PAKET, "Shopee", "Paket", "Diantar kurir", now - 2000),
            NotifSummary(NotifCategory.PAKET, "Tokopedia", "Paket", "Sampai", now - 500),
            NotifSummary(NotifCategory.TAGIHAN, "Bank", "Tagihan", "Jatuh tempo", now - 3000),
        )
        val groups = NotificationGrouping.groups(items)
        assertEquals(
            listOf(NotifCategory.PAKET, NotifCategory.TAGIHAN, NotifCategory.PESAN),
            groups.map { it.category },
        )
        assertEquals(2, groups[0].count)
        assertEquals("Paket & pengiriman (2)", groups[0].header())
        // dalam grup: terbaru dulu
        assertEquals("Tokopedia", groups[0].items.first().app)
        assertEquals("2 paket • 1 tagihan • 1 pesan", NotificationGrouping.summaryLine(items))
    }

    @Test fun notifGroupingEmptyAndSingle() {
        assertTrue(NotificationGrouping.groups(emptyList()).isEmpty())
        assertEquals("", NotificationGrouping.summaryLine(emptyList()))
        val one = listOf(NotifSummary(NotifCategory.JADWAL, "AirAsia", "Boarding", "", 1L))
        assertEquals("1 jadwal", NotificationGrouping.summaryLine(one))
    }

    // ---------- Agenda kalender perangkat ----------
    @Test fun agendaWindowCoversTodayAndTomorrow() {
        val now = at(2026, 12, 16, 9, 30)
        val (start, end) = CalendarAgenda.window(now)
        assertEquals(at(2026, 12, 16, 0), start)
        assertEquals(at(2026, 12, 18, 0), end)
    }

    @Test fun agendaSectionsSplitTodayTomorrowAndDropOutside() {
        val now = at(2026, 12, 16, 9, 30)
        val events = listOf(
            DeviceEvent("Shift besok", at(2026, 12, 17, 7), at(2026, 12, 17, 19)),
            DeviceEvent("Shift hari ini", at(2026, 12, 16, 7), at(2026, 12, 16, 19)),
            DeviceEvent("Lusa", at(2026, 12, 18, 7), at(2026, 12, 18, 8)),
            DeviceEvent("Libur", at(2026, 12, 17, 0), at(2026, 12, 18, 0), allDay = true),
        )
        val sections = CalendarAgenda.sections(events, now)
        assertEquals(listOf("Hari ini", "Besok"), sections.map { it.label })
        assertEquals(listOf("Shift hari ini"), sections[0].events.map { it.title })
        assertEquals(listOf("Libur", "Shift besok"), sections[1].events.map { it.title })
        assertEquals(0, CalendarAgenda.dayOffset(at(2026, 12, 16, 23, 59), now))
        assertEquals(1, CalendarAgenda.dayOffset(at(2026, 12, 17, 0), now))
        assertNull(CalendarAgenda.dayOffset(at(2026, 12, 18, 0), now))
    }

    @Test fun agendaFormatEvent() {
        val timed = DeviceEvent("Shift pagi", at(2026, 12, 16, 7), at(2026, 12, 16, 19), location = "Hotel")
        assertEquals("07:00–19:00  Shift pagi • Hotel", CalendarAgenda.formatEvent(timed))
        val allDay = DeviceEvent("", at(2026, 12, 17, 0), at(2026, 12, 18, 0), allDay = true)
        assertEquals("Sepanjang hari  (tanpa judul)", CalendarAgenda.formatEvent(allDay))
        val noEnd = DeviceEvent("Rapat", at(2026, 12, 16, 10), at(2026, 12, 16, 10))
        assertEquals("10:00  Rapat", CalendarAgenda.formatEvent(noEnd))
    }

    // ---------- Percakapan suara berkelanjutan ----------
    @Test fun voiceConversationLoopsUntilStop() {
        var s = VoiceConversationState()
        assertFalse(s.active)
        s = s.start()
        assertEquals(VoicePhase.LISTENING, s.phase)
        assertEquals(1, s.round)
        s = s.onHeard()
        assertEquals(VoicePhase.THINKING, s.phase)
        s = s.onAnswerReady()
        assertEquals(VoicePhase.SPEAKING, s.phase)
        s = s.onTtsDone() // jawaban selesai -> dengar lagi
        assertEquals(VoicePhase.LISTENING, s.phase)
        assertEquals(2, s.round)
        s = s.stop()
        assertEquals(VoicePhase.STOPPED, s.phase)
        assertFalse(s.active)
        // setelah berhenti, callback telat tidak menghidupkan lagi
        assertEquals(VoicePhase.STOPPED, s.onTtsDone().phase)
    }

    @Test fun voiceConversationStopsAtMaxRounds() {
        var s = VoiceConversationState(maxRounds = 2).start()
        s = s.onHeard().onAnswerReady().onTtsDone()
        assertEquals(VoicePhase.LISTENING, s.phase)
        assertEquals(2, s.round)
        s = s.onHeard().onAnswerReady().onTtsDone()
        assertEquals(VoicePhase.STOPPED, s.phase)
        assertEquals(8, VoiceConversationState.MAX_ROUNDS)
    }

    @Test fun voiceConversationCancelAndInvalidTransitions() {
        val idle = VoiceConversationState()
        assertEquals(VoicePhase.IDLE, idle.onHeard().phase)
        assertEquals(VoicePhase.IDLE, idle.onTtsDone().phase)
        assertEquals(VoicePhase.IDLE, idle.stop().phase)
        val listening = idle.start()
        assertEquals(VoicePhase.STOPPED, listening.onCancelled().phase)
        // start saat aktif tidak mereset putaran
        val thinking = listening.onHeard()
        assertEquals(thinking, thinking.start())
        assertTrue(thinking.statusText().contains("putaran 1"))
    }

    // ---------- Chip saran ----------
    @Test fun suggestionChipsAreRealCommands() {
        val chips = SuggestionChips.forHome(aiConfigured = false, hasReminders = true)
        assertTrue(chips.contains("Jam berapa sekarang?"))
        assertTrue(chips.contains("Bantuan"))
        assertTrue(CommandParser.parse("Jam berapa sekarang?") is LocalCommand.AskTime)
        assertTrue(CommandParser.parse("Nyalakan senter") is LocalCommand.Device)
        assertTrue(SuggestionChips.forHome(aiConfigured = true, hasReminders = false).contains("Ringkas hariku"))
        SuggestionChips.forOverlay().forEach { chip ->
            assertTrue("$chip harus perintah lokal", CommandParser.parse(chip) !is LocalCommand.Unknown)
        }
    }
}
