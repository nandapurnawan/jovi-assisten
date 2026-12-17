package com.novaai.app

import com.novaai.app.core.*
import org.junit.Assert.*
import org.junit.Test

class NovaCoreTest {

    @Test fun jsonRoundTrip() {
        val original = mapOf("a" to 1.0, "b" to listOf("x", true, null), "c" to mapOf("d" to "halo \"dunia\"\n"))
        val parsed = Json.parse(Json.stringify(original)).asMap()
        assertEquals(1.0, parsed["a"])
        assertEquals("x", parsed["b"].asList()[0])
        assertEquals("halo \"dunia\"\n", parsed["c"].asMap()["d"])
    }

    @Test fun providerUrls() {
        assertEquals("https://api.openai.com/v1/chat/completions", Providers.chatUrl("https://api.openai.com/v1/"))
        assertEquals("https://openrouter.ai/api/v1/models", Providers.modelsUrl("https://openrouter.ai/api/v1"))
        assertEquals("gemini", Providers.preset("gemini").id)
    }

    @Test fun buildChatBodyHasSystemAndTools() {
        val body = AiProtocol.buildChatBody(
            "m1", "sistem", listOf(ChatTurn("user", "halo")), stream = false,
            tools = ToolRegistry.openAiToolDefinitions(setOf("buat_catatan")),
        )
        val root = Json.parse(body).asMap()
        assertEquals("m1", root["model"])
        assertEquals(2, root["messages"].asList().size)
        assertEquals("system", root["messages"].asList()[0].asMap()["role"])
        val fn = root["tools"].asList()[0].asMap()["function"].asMap()
        assertEquals("buat_catatan", fn["name"])
    }

    @Test fun parseChatResponseContentAndToolCalls() {
        val json = """{"choices":[{"message":{"content":"siap","tool_calls":[
            {"id":"1","function":{"name":"buat_pengingat","arguments":"{\"menit\":30,\"teks\":\"minum\"}"}}]}}]}"""
        val reply = AiProtocol.parseChatResponse(json)
        assertEquals("siap", reply.content)
        assertEquals(1, reply.toolCalls.size)
        assertEquals("buat_pengingat", reply.toolCalls[0].name)
        assertTrue(reply.toolCalls[0].argumentsJson.contains("minum"))
    }

    @Test fun parseChatResponseErrorThrows() {
        try {
            AiProtocol.parseChatResponse("""{"error":{"message":"key salah"}}""")
            fail("harusnya throw")
        } catch (e: IllegalStateException) {
            assertEquals("key salah", e.message)
        }
    }

    @Test fun parseStreamLine() {
        assertEquals("halo", AiProtocol.parseStreamLine("""data: {"choices":[{"delta":{"content":"halo"}}]}"""))
        assertNull(AiProtocol.parseStreamLine("data: [DONE]"))
        assertNull(AiProtocol.parseStreamLine(": ping"))
        assertNull(AiProtocol.parseStreamLine("""data: {"choices":[{"delta":{}}]}"""))
    }

    @Test fun parseModelsAndFriendlyErrors() {
        assertEquals(listOf("a", "b"), AiProtocol.parseModelsResponse("""{"data":[{"id":"b"},{"id":"a"}]}"""))
        assertTrue(AiProtocol.friendlyHttpError(401, "{}").contains("Kunci AI ditolak"))
        assertTrue(AiProtocol.friendlyHttpError(429, """{"error":{"message":"quota"}}""").contains("quota"))
    }

    @Test fun commandReminderMinutesAndHours() {
        val a = CommandParser.parse("ingatkan 30 menit lagi minum")
        assertTrue(a is LocalCommand.ReminderIn)
        assertEquals(30, (a as LocalCommand.ReminderIn).minutes)
        assertEquals("minum", a.text)
        val b = CommandParser.parse("ingatkan dalam 2 jam pulang")
        assertEquals(120, (b as LocalCommand.ReminderIn).minutes)
    }

    @Test fun commandReminderAtTime() {
        val cmd = CommandParser.parse("ingatkan jam 19:30 pulang")
        assertTrue(cmd is LocalCommand.ReminderAt)
        assertEquals(19, (cmd as LocalCommand.ReminderAt).hour)
        assertEquals(30, cmd.minute)
        assertEquals("pulang", cmd.text)
    }

    @Test fun commandNoteMemorySearchOpen() {
        assertEquals("beli kopi", (CommandParser.parse("catat beli kopi") as LocalCommand.Note).text)
        val mem = CommandParser.parse("ingat bahwa aku shift pagi")
        assertTrue(mem is LocalCommand.SaveMemory)
        assertEquals("aku shift pagi", (mem as LocalCommand.SaveMemory).text)
        assertEquals("kopi", (CommandParser.parse("cari kopi") as LocalCommand.SearchData).query)
        assertEquals("WhatsApp", (CommandParser.parse("buka WhatsApp") as LocalCommand.OpenApp).appName)
        assertEquals("Telegram", (CommandParser.parse("buka aplikasi Telegram") as LocalCommand.OpenApp).appName)
    }

    @Test fun commandTimeDateHelpUnknown() {
        assertEquals(LocalCommand.AskTime, CommandParser.parse("jam berapa sekarang"))
        assertEquals(LocalCommand.AskDate, CommandParser.parse("tanggal berapa hari ini"))
        assertEquals(LocalCommand.Help, CommandParser.parse("bantuan"))
        assertEquals(LocalCommand.Unknown, CommandParser.parse("ceritakan tentang bulan"))
        assertEquals(LocalCommand.Unknown, CommandParser.parse(""))
    }

    @Test fun toolRegistrySensitivityAndDescribe() {
        assertFalse(ToolRegistry.byId("cari_data")!!.sensitive)
        assertTrue(ToolRegistry.byId("buka_aplikasi")!!.sensitive)
        assertTrue(ToolRegistry.byId("buat_pengingat")!!.sensitive)
        val desc = ToolRegistry.describeCall("buat_pengingat", """{"menit":30,"teks":"minum"}""")
        assertTrue(desc.contains("Buat pengingat"))
        assertTrue(desc.contains("minum"))
        assertEquals(2, ToolRegistry.openAiToolDefinitions(setOf("buat_catatan", "cari_data")).size)
        assertEquals(0, ToolRegistry.openAiToolDefinitions(emptySet()).size)
    }

    @Test fun memoryExportGroupsByCategory() {
        val text = MemoryLogic.exportText(listOf(
            Triple("PROFIL", "nama panggilan Nanda", 0L),
            Triple("CATATAN", "beli kopi", 0L),
        ))
        assertTrue(text.contains("Pengaturan & preferensi"))
        assertTrue(text.contains("nama panggilan Nanda"))
        assertTrue(text.contains("Catatan pengguna"))
    }

    @Test fun localSummaryPicksRelevantSentences() {
        val text = "Kopi adalah minuman dari biji kopi sangrai. " +
            "Banyak orang minum kopi di pagi hari sebelum bekerja. " +
            "Harga kopi naik karena panen kopi menurun tahun ini. " +
            "Teh juga minuman populer di Indonesia. " +
            "Warung kopi buka sampai malam untuk pelanggan. " +
            "Sepeda motor adalah kendaraan umum di kota."
        val summary = LocalSummary.summarize(text, maxSentences = 3)
        assertTrue(summary.contains("kopi"))
        assertTrue(summary.split(".").size <= 4)
        assertEquals("", LocalSummary.summarize(""))
        assertEquals(3, LocalSummary.wordCount("satu dua tiga"))
    }

    @Test fun greetingByHour() {
        assertEquals("Selamat pagi, Nanda", Greeting.forHour(7, "Nanda"))
        assertEquals("Selamat malam", Greeting.forHour(21, ""))
        assertEquals("Selamat sore, Nanda", Greeting.forHour(16, "Nanda"))
    }
}

class NovaPremiumTest {

    @Test fun markdownBlocks() {
        val blocks = MarkdownLite.parse("# Judul\nHalo **dunia**\n- satu\n- dua\n1. pertama\n```\ncode()\n```")
        assertTrue(blocks[0] is MdBlock.Heading)
        assertTrue(blocks.any { it is MdBlock.Bullet && it.text == "satu" })
        assertTrue(blocks.any { it is MdBlock.Numbered && it.number == "1" })
        assertTrue(blocks.any { it is MdBlock.Code && it.text.contains("code()") })
    }

    @Test fun markdownInline() {
        val seg = MarkdownLite.inline("halo **tebal** dan *miring* biasa")
        assertTrue(seg.any { it.first == "tebal" && it.second })
        assertTrue(seg.any { it.first == "miring" && it.third })
        assertEquals("polos", MarkdownLite.inline("polos")[0].first)
    }

    @Test fun discoverAndGoogleCatalogHonest() {
        assertEquals(10, DiscoverCatalog.items.size)
        assertTrue(DiscoverCatalog.byId("image")!!.configured) // v3: OCR lokal ML Kit
        assertTrue(DiscoverCatalog.byId("files")!!.configured)
        assertEquals(6, GoogleCatalog.services.size)
        assertTrue(GoogleCatalog.services.any { it.id == "gmail" })
    }

    @Test fun suggestionsAndFollowUps() {
        val s = Suggestions.smart(0, 0, 0, null, aiConfigured = false)
        assertTrue(s.first().contains("kunci AI"))
        assertTrue(s.size <= 4)
        val f = Suggestions.followUps("x".repeat(300))
        assertTrue(f.contains("Ringkas jawaban itu"))
        assertTrue(Suggestions.followUps("").isEmpty())
    }

    @Test fun activityFilterAndClassify() {
        assertEquals(ActivityKind.VOICE, ActivityLogic.classifyActivityText("Suara: halo"))
        assertEquals(ActivityKind.DOCUMENT, ActivityLogic.classifyActivityText("Membuka dokumen a.pdf"))
        val items = listOf(
            ActivityItem(ActivityKind.CHAT, "Kamu", "halo kopi", 2L),
            ActivityItem(ActivityKind.TASK, "Pengingat", "minum", 3L),
        )
        assertEquals(1, ActivityLogic.filter(items, ActivityKind.CHAT, "").size)
        assertEquals(1, ActivityLogic.filter(items, ActivityKind.ALL, "kopi").size)
        assertEquals(3L, ActivityLogic.filter(items, ActivityKind.ALL, "")[0].createdAt)
    }

    @Test fun imageAttachmentPayload() {
        val url = AttachmentLogic.imageDataUrl("image/png", "abc")
        assertEquals("data:image/png;base64,abc", url)
        val body = AiProtocol.buildChatBody(
            "vision-model", "", listOf(ChatTurn("user", "apa ini?", url)), stream = false,
        )
        val root = Json.parse(body).asMap()
        val content = root["messages"].asList()[0].asMap()["content"].asList()
        assertEquals("image_url", content[1].asMap()["type"])
        assertTrue(AttachmentLogic.isImageName("foto.JPG"))
        assertFalse(AttachmentLogic.isImageName("dokumen.pdf"))
    }

    @Test fun textChatBodyUnchangedWithoutImage() {
        val body = AiProtocol.buildChatBody("m", "", listOf(ChatTurn("user", "halo")), stream = true)
        val root = Json.parse(body).asMap()
        assertEquals("halo", root["messages"].asList()[0].asMap()["content"])
    }
}
