package com.novaai.app

import com.novaai.app.core.*
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class NovaV6Test {

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        val c = Calendar.getInstance()
        c.set(year, month - 1, day, hour, minute, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    // Rabu, 16 Desember 2026, 09:30 waktu lokal.
    private val now = at(2026, 12, 16, 9, 30)

    // ---------- Gaya jawaban ----------
    @Test fun answerStyleFromNameAndInstruction() {
        assertEquals(AnswerStyle.SANTAI, AnswerStyle.fromName(null))
        assertEquals(AnswerStyle.SANTAI, AnswerStyle.fromName("tidak dikenal"))
        assertEquals(AnswerStyle.FORMAL, AnswerStyle.fromName("formal"))
        assertEquals(AnswerStyle.FORMAL, AnswerStyle.fromName("Formal"))
        assertEquals(AnswerStyle.SINGKAT, AnswerStyle.fromName("SINGKAT"))
        assertTrue(AnswerStyle.instruction("FORMAL").lowercase().contains("formal"))
        assertTrue(AnswerStyle.instruction("SINGKAT").lowercase().contains("singkat"))
        val applied = AnswerStyle.applyTo("Kamu adalah Jovi Mate.", "SINGKAT")
        assertTrue(applied.startsWith("Kamu adalah Jovi Mate."))
        assertTrue(applied.length > "Kamu adalah Jovi Mate.".length)
    }

    // ---------- Deteksi bahasa ----------
    @Test fun languageDetectIndonesiaInggrisAsing() {
        assertEquals(
            DetectedLanguage.INDONESIA,
            LanguageDetect.detect("Terima kasih, nanti saya kabari lagi besok pagi ya"),
        )
        assertEquals(
            DetectedLanguage.INGGRIS,
            LanguageDetect.detect("Thank you very much for your help, please let me know"),
        )
        assertEquals(
            DetectedLanguage.ASING,
            LanguageDetect.detect("Hola, muchas gracias por tu ayuda, hasta manana"),
        )
        assertEquals(DetectedLanguage.ASING, LanguageDetect.detect("こんにちは、ありがとうございます"))
        assertEquals(DetectedLanguage.TIDAK_JELAS, LanguageDetect.detect(""))
        assertTrue(LanguageDetect.isForeign("Please send the report tomorrow morning, thank you"))
        assertFalse(LanguageDetect.isForeign("Tolong kirim laporannya besok pagi, terima kasih"))
    }

    // ---------- Parsing tanggal & jam ----------
    @Test fun eventParserIndonesianDateAndTime() {
        val e = EventDateParser.parse("Rapat 17 Desember 2026 jam 19.30", now)!!
        assertEquals(at(2026, 12, 17, 19, 30), e.atMillis)
        assertTrue(e.hasDate && e.hasTime)
        assertTrue(e.label().contains("Desember"))
    }

    @Test fun eventParserRelativeAndEnglish() {
        assertEquals(at(2026, 12, 17, 19), EventDateParser.parse("Kumpul besok jam 7 malam", now)!!.atMillis)
        assertEquals(at(2026, 12, 18, 9), EventDateParser.parse("Lusa pagi ada acara", now)!!.atMillis)
        assertEquals(
            at(2026, 12, 20, 19),
            EventDateParser.parse("Meeting on December 20, 2026 at 7 pm", now)!!.atMillis,
        )
        assertEquals(at(2026, 12, 17, 9), EventDateParser.parse("Jadwal 17/12/2026", now)!!.atMillis)
        assertEquals(at(2026, 12, 17, 9), EventDateParser.parse("Jadwal 2026-12-17", now)!!.atMillis)
    }

    @Test fun eventParserWeekdayAndTimeOnly() {
        // 16 Des 2026 hari Rabu -> Jumat terdekat 18 Des.
        assertEquals(at(2026, 12, 18, 9), EventDateParser.parse("Latihan hari Jumat", now)!!.atMillis)
        // Hanya jam yang sudah lewat hari ini -> besok.
        val t = EventDateParser.parse("Jam 7 pagi", now)!!
        assertEquals(at(2026, 12, 17, 7), t.atMillis)
        assertFalse(t.hasDate)
        assertTrue(t.hasTime)
        // Jam 12 malam = 00:00, jam 12 siang = 12:00.
        assertEquals(at(2026, 12, 17, 0), EventDateParser.parse("Besok jam 12 malam", now)!!.atMillis)
        assertEquals(at(2026, 12, 16, 12), EventDateParser.parse("Hari ini jam 12 siang", now)!!.atMillis)
    }

    @Test fun eventParserRejectsInvalidAndEmpty() {
        assertNull(EventDateParser.parse("Halo apa kabar", now))
        assertNull(EventDateParser.parse("Rapat 31 Februari 2027", now))
        assertNull(EventDateParser.parse("", now))
    }

    // ---------- Kartu kontekstual ----------
    @Test fun contextCardLongTextRingkas() {
        val long = (1..25).joinToString(" ") {
            "Kegiatan hari ini berjalan lancar dan semua tugas selesai tepat waktu."
        }
        assertTrue(LocalSummary.wordCount(long) > 150)
        val cards = ContextCards.detect(long, now)
        assertTrue(cards.any { it.type == ContextCardType.RINGKAS && it.title == "Ringkas 3 Poin" })
        val short = ContextCards.detect("Teks pendek saja.", now)
        assertFalse(short.any { it.type == ContextCardType.RINGKAS })
    }

    @Test fun contextCardMapsFromAddressAndPlace() {
        val addr = ContextCards.detect("Kirim paket ke Jl. Merdeka No. 10, George Town ya", now)
        val maps = addr.firstOrNull { it.type == ContextCardType.MAPS }
        assertNotNull(maps)
        assertTrue(maps!!.locationQuery.contains("Merdeka"))
        val place = ContextCards.detect("Ketemu di Hotel Melati ya", now)
        assertTrue(place.any { it.type == ContextCardType.MAPS && it.locationQuery.contains("Melati") })
        val none = ContextCards.detect("Terima kasih, nanti saya kabari lagi ya", now)
        assertFalse(none.any { it.type == ContextCardType.MAPS })
    }

    @Test fun contextCardCalendarFromEvent() {
        val cards = ContextCards.detect("Rapat besok jam 7 malam, jangan lupa", now)
        val cal = cards.firstOrNull { it.type == ContextCardType.KALENDER }
        assertNotNull(cal)
        assertEquals(at(2026, 12, 17, 19), cal!!.eventAtMillis)
        // Jam saja tanpa kata acara bukan kartu kalender.
        val timeOnly = ContextCards.detect("Jam 19.30", now)
        assertFalse(timeOnly.any { it.type == ContextCardType.KALENDER })
    }

    @Test fun contextCardTranslateForeignOnly() {
        val en = ContextCards.detect("Thank you very much for your help, please let me know", now)
        assertTrue(en.any { it.type == ContextCardType.TERJEMAHKAN })
        val id = ContextCards.detect("Terima kasih banyak atas bantuannya, nanti saya kabari lagi", now)
        assertFalse(id.any { it.type == ContextCardType.TERJEMAHKAN })
        assertTrue(ContextCards.detect("", now).isEmpty())
    }

    // ---------- Ringkasan ekstraktif 3 poin ----------
    @Test fun extractiveSummaryThreePointsInOrder() {
        val text = listOf(
            "Shift pagi dimulai pukul tujuh dengan membersihkan lobi hotel terlebih dahulu.",
            "Setelah lobi selesai, pekerjaan dilanjutkan ke kamar-kamar di lantai satu dan dua.",
            "Jumlah kamar hari ini cukup banyak sehingga waktu istirahat menjadi lebih singkat.",
            "Manajer membantu membagi tugas agar semua kamar selesai sebelum tamu datang.",
            "Sore hari semua kamar selesai dan laporan shift dikirim ke grup kerja.",
        ).joinToString(" ")
        val points = ExtractiveSummary.threePoints(text)
        assertEquals(3, points.size)
        val positions = points.map { text.indexOf(it.take(30)) }
        assertEquals(positions.sorted(), positions) // urutan asli dipertahankan
        assertTrue(ExtractiveSummary.format(text).startsWith("• "))
        assertEquals(3, ExtractiveSummary.format(text).lines().size)
    }

    @Test fun extractiveSummaryShortAndEmpty() {
        assertTrue(ExtractiveSummary.threePoints("").isEmpty())
        assertEquals(1, ExtractiveSummary.threePoints("Satu kalimat pendek saja di sini.").size)
        assertTrue(ExtractiveSummary.format("").contains("Tidak ada teks"))
    }

    // ---------- Draf balas pesan ----------
    @Test fun replyDraftPoliteAndNoPromises() {
        assertTrue(ReplyDraft.draft("Terima kasih banyak ya!").contains("Sama-sama"))
        val janji = ReplyDraft.draft("Besok bisa ketemu jam berapa?")
        assertTrue(janji.lowercase().contains("cek jadwal"))
        assertFalse(janji.lowercase().contains("pasti bisa"))
        assertTrue(ReplyDraft.draft("Maaf ya, saya terlambat mengabari").contains("Tidak apa-apa"))
        val variants = ReplyDraft.variants("Tolong bantu cek ini ya")
        assertEquals(3, variants.size)
        assertEquals(3, variants.distinct().size)
    }

    // ---------- Pengelompokan notifikasi hari ini ----------
    @Test fun todayGroupsPerAppAndSender() {
        val items = listOf(
            NotifSummary(NotifCategory.PESAN, "WhatsApp", "Manager", "Shift pagi", at(2026, 12, 16, 8)),
            NotifSummary(NotifCategory.PESAN, "WhatsApp", "Manager", "Kamar 201", at(2026, 12, 16, 9)),
            NotifSummary(NotifCategory.PESAN, "WhatsApp", "Budi", "Halo", at(2026, 12, 16, 9, 15)),
            NotifSummary(NotifCategory.PAKET, "Shopee", "Paket", "Diantar kurir", at(2026, 12, 16, 7)),
            NotifSummary(NotifCategory.PESAN, "WhatsApp", "Manager", "Kemarin", at(2026, 12, 15, 20)),
        )
        val groups = TodayNotificationGroups.groups(items, now)
        assertEquals(3, groups.size)
        assertEquals("WhatsApp", groups[0].app)
        assertEquals("Manager", groups[0].sender)
        assertEquals(2, groups[0].count)
        assertEquals("WhatsApp • Manager (2)", groups[0].header())
        // dalam grup: terbaru dulu; notifikasi kemarin tidak ikut
        assertEquals("Kamar 201", groups[0].items.first().text)
        assertEquals(4, TodayNotificationGroups.todayOnly(items, now).size)
        assertTrue(TodayNotificationGroups.summaryLine(items, now).contains("Shopee"))
        assertTrue(TodayNotificationGroups.groups(emptyList(), now).isEmpty())
    }

    // ---------- Webhook: validasi + protokol ----------
    @Test fun webhookUrlValidation() {
        assertNull(WebhookUrl.validate("https://n8n.contoh.com/webhook/chat"))
        assertNull(WebhookUrl.validate("http://localhost:5678/webhook/chat"))
        assertNull(WebhookUrl.validate("http://192.168.1.10:5678/webhook/chat"))
        assertTrue(WebhookUrl.isValid("https://contoh.com/webhook/abc"))
        assertNotNull(WebhookUrl.validate(""))
        assertNotNull(WebhookUrl.validate("bukan alamat"))
        assertNotNull(WebhookUrl.validate("ftp://contoh.com/webhook/chat"))
        assertNotNull(WebhookUrl.validate("https://contoh.com"))
        assertNotNull(WebhookUrl.validate("https://contoh .com/webhook/chat"))
    }

    @Test fun webhookProtocolBodyAndReplyParsing() {
        val body = WebhookProtocol.buildBody("halo", "Kamu Jovi Mate", "FORMAL")
        val parsed = Json.parse(body).asMap()
        assertEquals("halo", parsed["message"])
        assertEquals("Kamu Jovi Mate", parsed["system"])
        assertEquals("formal", parsed["style"])

        assertEquals("siap", WebhookProtocol.parseReply("""{"reply":"siap"}"""))
        assertEquals("siap", WebhookProtocol.parseReply("""{"text":"siap"}"""))
        assertEquals("siap", WebhookProtocol.parseReply("""{"output":"siap"}"""))
        assertEquals("siap", WebhookProtocol.parseReply("""{"message":"siap"}"""))
        assertEquals("siap", WebhookProtocol.parseReply("""[{"output":"siap"}]"""))
        assertEquals("siap", WebhookProtocol.parseReply("""{"output":{"text":"siap"}}"""))
        assertEquals("halo polos", WebhookProtocol.parseReply("halo polos"))
        assertEquals("", WebhookProtocol.parseReply(""))
        assertEquals("", WebhookProtocol.parseReply("""{"lain":"x"}"""))
    }

    @Test fun friendlyErrorsAreSimpleIndonesian() {
        val webhook404 = WebhookProtocol.friendlyError(404)
        assertTrue(webhook404.contains("tidak ditemukan"))
        assertFalse(webhook404.contains("HTTP"))
        val ai401 = AiProtocol.friendlyHttpError(401, "{}")
        assertTrue(ai401.contains("Kunci AI ditolak"))
        assertFalse(ai401.contains("HTTP"))
        val ai429 = AiProtocol.friendlyHttpError(429, """{"error":{"message":"quota"}}""")
        assertTrue(ai429.contains("quota"))
    }
}
