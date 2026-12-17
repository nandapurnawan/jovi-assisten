package com.novaai.app

import com.novaai.app.core.*
import org.junit.Assert.*
import org.junit.Test

class NovaV7Test {

    // ---------- Katalog Kemampuan ----------
    @Test fun capabilityCatalogCompleteAndUnique() {
        val caps = CapabilityCatalog.capabilities
        assertTrue(caps.size >= 15)
        assertEquals(caps.size, caps.map { it.id }.distinct().size)
        caps.forEach {
            assertTrue(it.title.isNotBlank())
            assertTrue(it.description.isNotBlank())
            assertTrue(it.category in CapabilityCatalog.categories)
            assertTrue(it.glyph.isNotBlank())
        }
        // Kemampuan kunci v6/v7 semuanya ada.
        listOf("baca_layar", "ringkas_layar", "terjemah_layar", "balas_pesan",
            "notifikasi_ringkas", "pindai_gambar", "perekam", "dokumen",
            "cari_data", "suara", "tombol_tepi", "obrolan_ai", "lampiran")
            .forEach { assertNotNull("hilang: $it", CapabilityCatalog.byId(it)) }
    }

    @Test fun capabilityFilterByCategoryAndQuery() {
        assertEquals(CapabilityCatalog.capabilities.size,
            CapabilityCatalog.filter("", "Semua").size)
        val layar = CapabilityCatalog.filter("", "Layar")
        assertTrue(layar.isNotEmpty())
        assertTrue(layar.all { it.category == "Layar" })
        val ringkas = CapabilityCatalog.filter("ringkas", "Semua")
        assertTrue(ringkas.any { it.id == "ringkas_layar" })
        assertTrue(ringkas.any { it.id == "notifikasi_ringkas" })
        // Pencarian + kategori sekaligus.
        val mediaSuara = CapabilityCatalog.filter("suara", "Media")
        assertTrue(mediaSuara.isNotEmpty())
        assertTrue(mediaSuara.all { it.category == "Media" })
        assertTrue(CapabilityCatalog.filter("tidak-ada-yang-cocok-xyz", "Semua").isEmpty())
        assertTrue(CapabilityCatalog.filter("", "KategoriNgawur").isEmpty())
    }

    @Test fun capabilityPagesAreRealDestinations() {
        val pages = setOf("VISION", "RECORDER", "FILES", "SEARCH", "VOICE", "MEMORY")
        CapabilityCatalog.capabilities.forEach {
            if (it.page != null) assertTrue(it.page in pages)
        }
    }

    // ---------- Saran Beranda ----------
    @Test fun suggestionsAlwaysThreeAndRelevant() {
        val withScreen = HomeSuggestions.pick(
            hasScreenText = true, aiReady = true, readScreenOn = true,
            notificationCount = 3, reminderCount = 1)
        assertEquals(3, withScreen.size)
        assertEquals("ringkas_layar", withScreen[0].actionId)
        assertEquals(3, withScreen.map { it.actionId }.distinct().size)

        val fresh = HomeSuggestions.pick(
            hasScreenText = false, aiReady = false, readScreenOn = false,
            notificationCount = 0, reminderCount = 0)
        assertEquals(3, fresh.size)
        assertEquals("aktifkan_baca_layar", fresh[0].actionId)
        assertEquals("pasang_kunci", fresh[1].actionId)

        val quiet = HomeSuggestions.pick(
            hasScreenText = false, aiReady = true, readScreenOn = true,
            notificationCount = 0, reminderCount = 0)
        assertEquals(3, quiet.size)
        assertTrue(quiet.none { it.actionId == "pasang_kunci" })
    }

    @Test fun subtitleIsHonestAboutState() {
        assertTrue(HomeSuggestions.subtitle(true, 0, 0).contains("AI siap"))
        assertTrue(HomeSuggestions.subtitle(false, 0, 0).contains("Mode lokal"))
        val full = HomeSuggestions.subtitle(true, 4, 2)
        assertTrue(full.contains("4 notifikasi"))
        assertTrue(full.contains("2 pengingat"))
    }
}
