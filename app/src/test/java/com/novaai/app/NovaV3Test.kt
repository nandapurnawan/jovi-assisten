package com.novaai.app

import com.novaai.app.core.*
import org.junit.Assert.*
import org.junit.Test
import java.util.Date

class NovaV3Test {

    @Test fun smartSceneCardsWithReminderAndWeather() {
        val now = 1_700_000_000_000L
        val cards = SmartScene.cards(9, "minum", now + 30 * 60000, 2, "George Town: 31°C, cerah", true, now)
        assertEquals(3, cards.size)
        assertTrue(cards[0].body.contains("30 menit lagi"))
        assertTrue(cards[1].body.contains("31°C"))
    }

    @Test fun smartSceneWeatherNotConfiguredHonest() {
        val cards = SmartScene.cards(20, null, null, 0, null, false)
        assertTrue(cards[1].body.contains("Isi nama kota"))
        assertTrue(cards[0].body.contains("Belum ada pengingat"))
    }

    @Test fun dailyReportContainsSections() {
        val r = SmartScene.dailyReport(Date(0), listOf("07:00 shift"), listOf("catatan A"), 4)
        assertTrue(r.contains("Pengingat aktif (1)"))
        assertTrue(r.contains("catatan A"))
        assertTrue(r.contains("Aktivitas tercatat: 4"))
    }

    @Test fun weatherParse() {
        val geo = WeatherLogic.parseGeocode(
            """{"results":[{"name":"George Town","admin1":"Penang","latitude":5.41,"longitude":100.33}]}""")
        assertNotNull(geo); assertEquals("George Town, Penang", geo!!.first)
        val text = WeatherLogic.parseForecast("George Town",
            """{"current":{"temperature_2m":31.2,"relative_humidity_2m":70.0,"weather_code":61,"wind_speed_10m":9.0}}""")
        assertTrue(text!!.contains("31°C")); assertTrue(text.contains("hujan"))
        assertEquals("cerah", WeatherLogic.codeLabel(0))
        assertNull(WeatherLogic.parseGeocode("""{"results":[]}"""))
    }

    @Test fun semanticSearchRanksAndSynonyms() {
        val items = listOf(
            SearchHit("Catatan", "belanja", "bayar makan RM12 di kantin", 0.0, 100),
            SearchHit("Chat", "Kamu", "halo apa kabar", 0.0, 200),
            SearchHit("Dokumen", "jadwal", "shift pagi jam tujuh di hotel", 0.0, 300),
        )
        val hits = SemanticSearch.search("pengeluaran", items)
        assertEquals(1, hits.size); assertEquals("Catatan", hits[0].kind)
        val hits2 = SemanticSearch.search("jadwal kerja", items)
        assertTrue(hits2.isNotEmpty()); assertEquals("Dokumen", hits2[0].kind)
        assertTrue(SemanticSearch.snippetAround("x".repeat(300) + " kopi enak", "kopi").contains("kopi"))
    }

    @Test fun skillCatalogComplete() {
        assertEquals(8, SkillCatalog.skills.size)
        SkillCatalog.skills.forEach {
            assertTrue(it.input.isNotBlank() && it.output.isNotBlank() && it.permissionLabel.isNotBlank())
        }
        assertEquals("VISION", SkillCatalog.byId("snap_note")!!.page)
    }

    @Test fun recorderAnalysisTasksAndSummary() {
        val a = RecorderLogic.analyze(
            "Hari ini rapat membahas jadwal kamar hotel untuk besok pagi. " +
            "Kita harus cek laundry sebelum jam tiga sore nanti. " +
            "Jangan lupa kirim laporan ke manajer setelah shift selesai. " +
            "Cuaca di Penang cerah dan tamu hotel cukup ramai hari ini.")
        assertTrue(a.summary.isNotBlank())
        assertTrue(a.tasks.any { it.contains("harus cek laundry") })
        assertTrue(a.tasks.any { it.contains("Jangan lupa") })
        assertEquals("1:05", RecorderLogic.formatDuration(65000))
    }

    @Test fun docMergeAndExport() {
        val merged = DocLogic.merge(listOf("a.txt" to "isi A", "b.txt" to "isi B"))
        assertTrue(merged.contains("## a.txt")); assertTrue(merged.contains("isi B"))
        val md = DocLogic.exportMarkdown("Ringkasan", "poin", listOf("a.txt"), Date(0))
        assertTrue(md.startsWith("# Ringkasan")); assertTrue(md.contains("Sumber: a.txt"))
        assertFalse(DocLogic.exportText("Ringkasan", "poin", listOf("a.txt"), Date(0)).contains("#"))
    }

    @Test fun qrClassify() {
        assertEquals("Tautan web", QrLogic.classify("https://example.com"))
        assertEquals("Wi-Fi", QrLogic.classify("WIFI:T:WPA;S:HotelWifi;P:rahasia;;"))
        assertEquals("HotelWifi", QrLogic.wifiSsid("WIFI:T:WPA;S:HotelWifi;P:x;;"))
        assertEquals("Barcode angka (produk)", QrLogic.classify("8991234567890"))
        assertEquals("Teks", QrLogic.classify("halo dunia"))
    }

    @Test fun discoverHasVisionAndRecorderReady() {
        assertTrue(DiscoverCatalog.byId("image")!!.configured)
        assertTrue(DiscoverCatalog.byId("recorder")!!.configured)
    }
}
