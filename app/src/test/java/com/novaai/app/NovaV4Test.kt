package com.novaai.app

import com.novaai.app.core.*
import org.junit.Assert.*
import org.junit.Test

class NovaV4Test {

    @Test fun notifFilterClassifiesPackageAndBill() {
        val now = 1_700_000_000_000L
        assertEquals(NotifCategory.PAKET,
            NotificationFilter.classify("Shopee", "Paketmu", "Kurir sedang mengantar paket", now)?.category)
        assertEquals(NotifCategory.TAGIHAN,
            NotificationFilter.classify("Bank", "Tagihan", "Jatuh tempo besok", now)?.category)
        assertEquals(NotifCategory.JADWAL,
            NotificationFilter.classify("AirAsia", "Boarding", "Penerbanganmu 1 jam lagi", now)?.category)
        assertEquals(NotifCategory.PESAN,
            NotificationFilter.classify("WhatsApp", "Manager", "Besok shift pagi ya", now)?.category)
    }

    @Test fun notifFilterNeverStoresOtpOrNoise() {
        val now = 1_700_000_000_000L
        assertNull(NotificationFilter.classify("Bank", "OTP", "Kode verifikasi 123456", now))
        assertNull(NotificationFilter.classify("Game", "Bonus harian", "Klaim sekarang", now))
    }

    @Test fun notifSummaryRoundTripAndPrune() {
        val now = 1_700_000_000_000L
        val item = NotifSummary(NotifCategory.PAKET, "Shopee", "Paket", "Sampai", now)
        assertEquals(item, NotifSummary.deserialize(item.serialize()))
        val old = item.copy(atMillis = now - 49L * 3600_000)
        assertEquals(1, NotificationFilter.prune(listOf(item, old), now).size)
    }

    @Test fun habitWaterAndSteps() {
        assertEquals(250, HabitLogic.addWater(0, 250))
        assertEquals(1f, HabitLogic.waterProgress(2500), 0.001f)
        assertEquals(0.5f, HabitLogic.waterProgress(1000), 0.001f)
        assertEquals(1200, HabitLogic.stepsToday(5000, 3800))
        assertEquals(0, HabitLogic.stepsToday(100, 3800)) // sensor reset setelah reboot
        assertTrue(HabitLogic.dayKey(0).matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
    }

    @Test fun screenTextCleanDedupes() {
        val cleaned = ScreenText.clean(listOf("  Halo   dunia ", "Halo dunia", "x", "Shift besok jam 7"))
        assertEquals("Halo dunia\nShift besok jam 7", cleaned)
        assertTrue(ScreenText.promptFor(cleaned).contains("Ringkas"))
    }

    @Test fun deviceCommandsParse() {
        assertEquals(DeviceFeature.SENTER_NYALA, DeviceCommands.parse("nyalakan senter"))
        assertEquals(DeviceFeature.SENTER_MATI, DeviceCommands.parse("matikan senter"))
        assertEquals(DeviceFeature.WIFI, DeviceCommands.parse("buka wifi"))
        assertEquals(DeviceFeature.BLUETOOTH, DeviceCommands.parse("bluetooth"))
        assertEquals(DeviceFeature.ALARM, DeviceCommands.parse("alarm"))
        assertNull(DeviceCommands.parse("halo apa kabar"))
    }

    @Test fun localCommandsV4() {
        assertTrue(CommandParser.parse("nyalakan senter") is LocalCommand.Device)
        val task = CommandParser.parse("tambah tugas beli kopi") as LocalCommand.AddTask
        assertEquals("beli kopi", task.text)
        val sched = CommandParser.parse("tambah jadwal shift dalam 60 menit") as LocalCommand.AddSchedule
        assertEquals(60, sched.minutes)
        // perintah lama tetap jalan
        assertTrue(CommandParser.parse("buka WhatsApp") is LocalCommand.OpenApp)
        assertTrue(CommandParser.parse("catat kopi") is LocalCommand.Note)
    }

    @Test fun toolsV4RegisteredWithConfirmation() {
        val ids = ToolRegistry.tools.map { it.id }
        assertTrue(ids.containsAll(listOf("tambah_jadwal", "tambah_tugas", "kontrol_perangkat")))
        assertTrue(ToolRegistry.byId("kontrol_perangkat")!!.sensitive)
        assertTrue(ToolRegistry.byId("tambah_jadwal")!!.sensitive)
        val defs = ToolRegistry.openAiToolDefinitions(setOf("kontrol_perangkat"))
        assertEquals(1, defs.size)
    }
}
