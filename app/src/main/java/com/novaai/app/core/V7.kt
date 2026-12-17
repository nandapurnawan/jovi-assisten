package com.novaai.app.core

/**
 * v7: katalog Kemampuan (semua bawaan dan nyata) + saran Beranda.
 * Setiap kemampuan terhubung ke perilaku/fitur yang sudah ada; mematikan
 * sakelarnya benar-benar menonaktifkan perilaku terkait (lihat gating di
 * NovaState, overlay, dan ringkasan notifikasi).
 */
data class CapabilityDef(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val glyph: String,
    /** Nama halaman tujuan tombol "Buka", atau null bila tidak ada halaman. */
    val page: String? = null,
)

object CapabilityCatalog {
    val categories = listOf("Semua", "Layar", "Produktivitas", "Media", "Perangkat", "AI")

    val capabilities = listOf(
        CapabilityDef("baca_layar", "Baca Layar",
            "Membaca teks layar saat kamu membuka bantuan, supaya bisa diringkas atau ditanyakan. Hanya bila izin Baca Layar kamu aktifkan sendiri.",
            "Layar", "▣"),
        CapabilityDef("ringkas_layar", "Ringkas Layar",
            "Meringkas isi layar terakhir menjadi poin singkat, di HP atau dengan AI bila kamu menekan tombolnya.",
            "Layar", "☰"),
        CapabilityDef("terjemah_layar", "Terjemahkan Layar",
            "Menerjemahkan isi layar atau teks gambar ke Bahasa Indonesia.",
            "Layar", "文"),
        CapabilityDef("balas_pesan", "Draf Balas Pesan",
            "Membuat draf balasan sopan untuk pesan di layar. Draf tidak pernah dikirim otomatis.",
            "Layar", "✎"),
        CapabilityDef("notifikasi_ringkas", "Ringkasan Notifikasi",
            "Meringkas notifikasi penting hari ini dan menyimpannya di HP saja. Hanya bila akses notifikasi kamu aktifkan sendiri.",
            "Layar", "🔔"),
        CapabilityDef("catatan", "Catatan",
            "Menyimpan catatan dari perintah, isi layar, dan hasil pindai.",
            "Produktivitas", "✎", "MEMORY"),
        CapabilityDef("ingatan", "Ingatan",
            "Menyimpan fakta dan kebiasaan yang kamu minta untuk diingat.",
            "Produktivitas", "◎", "MEMORY"),
        CapabilityDef("pengingat", "Pengingat & Jadwal",
            "Pengingat lokal, jadwal, dan tugas dari perintah suara atau tulisan.",
            "Produktivitas", "⏰"),
        CapabilityDef("dokumen", "Dokumen",
            "Membaca dokumen pilihanmu, meringkas, dan menjawab pertanyaan tentang isinya.",
            "Produktivitas", "▤", "FILES"),
        CapabilityDef("cari_data", "Cari di Jovi Mate",
            "Mencari di catatan, ingatan, obrolan, dokumen, dan rekaman yang tersimpan di HP.",
            "Produktivitas", "⌕", "SEARCH"),
        CapabilityDef("pindai_gambar", "Pindai Gambar & Kode",
            "Membaca teks dan kode QR dari foto secara lokal di HP.",
            "Media", "▣", "VISION"),
        CapabilityDef("perekam", "Perekam Cerdas",
            "Merekam suara lalu membuat transkrip, ringkasan, dan daftar tugas.",
            "Media", "🎙", "RECORDER"),
        CapabilityDef("suara", "Asisten Suara",
            "Bicara Bahasa Indonesia untuk memberi perintah dan bertanya.",
            "Media", "🎙", "VOICE"),
        CapabilityDef("bacakan_jawaban", "Bacakan Jawaban",
            "Membacakan jawaban Jovi Mate dengan suara.",
            "Media", "🔊"),
        CapabilityDef("tombol_tepi", "Tombol Tepi Melayang",
            "Bilah tipis di tepi layar untuk membuka bantuan di atas aplikasi lain. Butuh izin Tampil di Atas Aplikasi darimu.",
            "Perangkat", "◐"),
        CapabilityDef("buka_aplikasi", "Buka Aplikasi",
            "Membuka aplikasi lain dari perintah, misalnya \"buka WhatsApp\".",
            "Perangkat", "▦"),
        CapabilityDef("kontrol_perangkat", "Kontrol Perangkat",
            "Senter, pengaturan Wi-Fi dan Bluetooth, serta alarm dari perintah.",
            "Perangkat", "⚙"),
        CapabilityDef("obrolan_ai", "Obrolan AI",
            "Bertanya ke layanan AI pilihanmu. Tanpa ini, perintah lokal tetap jalan dan tidak ada yang dikirim keluar HP.",
            "AI", "✦"),
        CapabilityDef("lampiran", "Lampiran Gambar & Dokumen",
            "Melampirkan gambar atau dokumen ke obrolan. Dikirim hanya setelah kamu menyetujuinya.",
            "AI", "＋"),
    )

    fun byId(id: String): CapabilityDef? = capabilities.firstOrNull { it.id == id }

    /** Saring berdasarkan kategori dan kata pencarian (judul, isi, kategori). */
    fun filter(query: String, category: String): List<CapabilityDef> {
        val q = query.trim().lowercase()
        return capabilities.filter { cap ->
            (category == "Semua" || cap.category == category) &&
                (q.isEmpty() || cap.title.lowercase().contains(q) ||
                    cap.description.lowercase().contains(q) ||
                    cap.category.lowercase().contains(q))
        }
    }
}

/** Saran di Beranda: id aksi nyata + label yang ditampilkan. */
data class HomeSuggestion(val actionId: String, val label: String)

object HomeSuggestions {
    /**
     * Tiga saran relevan berdasarkan keadaan nyata: ada isi layar, AI siap
     * atau belum, izin baca layar, notifikasi hari ini, pengingat.
     */
    fun pick(
        hasScreenText: Boolean,
        aiReady: Boolean,
        readScreenOn: Boolean,
        notificationCount: Int,
        reminderCount: Int,
    ): List<HomeSuggestion> {
        val out = mutableListOf<HomeSuggestion>()
        if (hasScreenText) {
            out += HomeSuggestion("ringkas_layar", "Ringkas isi layar terakhir jadi poin singkat")
            out += HomeSuggestion("balas_pesan", "Buatkan draf balasan untuk pesan di layar")
        } else if (!readScreenOn) {
            out += HomeSuggestion("aktifkan_baca_layar", "Aktifkan Baca Layar supaya aku bisa membantu dari isi layar")
        }
        if (!aiReady) {
            out += HomeSuggestion("pasang_kunci", "Pasang kunci AI untuk obrolan penuh, atau tetap pakai mode lokal")
        }
        if (notificationCount > 0) {
            out += HomeSuggestion("lihat_notifikasi",
                "Lihat ringkasan $notificationCount notifikasi penting hari ini")
        }
        if (reminderCount > 0) {
            out += HomeSuggestion("lihat_pengingat", "Lihat pengingat terdekatmu")
        }
        out += HomeSuggestion("pindai_gambar", "Pindai gambar atau kode QR untuk kubaca teksnya")
        out += HomeSuggestion("buat_pengingat", "Buatkan pengingat, misalnya 30 menit lagi minum")
        out += HomeSuggestion("cari_data", "Cari catatan, ingatan, atau dokumen yang pernah kamu simpan")
        out += HomeSuggestion("kemampuan", "Lihat kemampuan yang bisa kunyalakan atau kumatikan")
        return out.distinctBy { it.actionId }.take(3)
    }

    /** Subjudul jujur di bawah sapaan Beranda. */
    fun subtitle(aiReady: Boolean, notificationCount: Int, reminderCount: Int): String {
        val parts = mutableListOf(if (aiReady) "AI siap dipakai" else "Mode lokal siap")
        if (notificationCount > 0) parts += "$notificationCount notifikasi penting hari ini"
        if (reminderCount > 0) parts += "$reminderCount pengingat mendatang"
        if (notificationCount == 0 && reminderCount == 0) parts += "mau kubantu apa hari ini?"
        return parts.joinToString(" • ")
    }
}
