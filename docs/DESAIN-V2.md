# NOVA AI v2 Premium — Dokumen Desain

Spec: premium personal AI assistant terinspirasi pengalaman asisten bawaan HP modern (referensi UX saja).
Branding, ikon, dan aset NOVA orisinal; tanpa logo/aset/kode vendor mana pun.
Fase 1 (chat provider, perintah lokal, tool registry, memory, files, voice, automation form)
dipertahankan; database Room versi 1 tidak diubah agar data user utuh saat install-over.

## 1. Screen map

```
Bottom navigation (4 tujuan)
├─ Home (centerpiece)
│  ├─ branding NOVA AI + sapaan personal + tanggal
│  ├─ indikator status AI dinamis (terhubung / Not Configured / sedang berpikir)
│  ├─ orb AI besar (gradien biru→violet) → tap = Voice Assistant
│  ├─ input teks + lampiran (gambar/dokumen) + tombol voice menonjol
│  ├─ quick action cards (8)
│  ├─ saran cerdas dari aktivitas lokal (catatan/memori/chat terakhir)
│  └─ percakapan terakhir
├─ Discover (hub kemampuan)
│  ├─ AI Search → cari data lokal NOVA
│  ├─ File Intelligence / Document Assistant → Files (SAF, ringkasan, tanya dokumen)
│  ├─ Image Understanding → Not Configured jujur (OCR/vision lokal belum; lampiran gambar
│  │  di Chat dikirim ke provider vision hanya dengan persetujuan)
│  ├─ Smart Notes → Memory/Catatan
│  ├─ Translation / AI Writing → Chat dengan prompt awal (butuh provider; jujur bila belum)
│  ├─ AI Tools → Agent/tool registry
│  └─ Custom Skills → registry skill = tool yang bisa diaktifkan/dimatikan
├─ Activity
│  ├─ cari + filter (Semua/Chat/Tugas/Automation/Dokumen/Voice)
│  ├─ percakapan terakhir, tugas/tool selesai, riwayat automation,
│  ├─ analisis dokumen terakhir, aktivitas voice (dari log aktivitas lokal)
├─ Profile
│  ├─ akun NOVA (lokal), provider AI + model, system prompt
│  ├─ Google integration center per layanan (Account/Gmail/Drive/Calendar/Tasks/Contacts):
│  │  status masing-masing Not Configured, OAuth belum; login Google ≠ akses semua layanan
│  ├─ Smart Memory center, Automation center, Agent/tools
│  ├─ voice settings, memory enable/disable, permissions, privasi/keamanan
│  ├─ tema (terang/gelap/sistem), bahasa, About
└─ Halaman dalam (dari Home/Discover/Profile, tombol kembali)
   ├─ AI Chat premium (streaming, markdown, lampiran, regenerate, follow-up)
   ├─ Voice Assistant (orb animasi, waveform, interrupt TTS, riwayat suara)
   ├─ Files, Memory, Agent, Automation, Settings (fungsi Fase 1 dipertahankan)
```

## 2. Navigation flow

- 4 tab bawah selalu terlihat di halaman utama; halaman dalam menampilkan tombol
  "‹ Kembali" dan tetap di dalam tab asal (state `mainTab` + `page`).
- Setiap fitur utama ≤3 tap: Home quick action → halaman/tindakan langsung;
  Discover kartu → halaman fitur; Profile baris → pusat terkait.
- Quick action yang belum berfungsi (Analyze image lokal) membuka penjelasan
  Not Configured + jalur nyata (lampiran gambar di Chat dengan persetujuan),
  bukan tombol palsu.
- Konfirmasi wajib sebelum: tool sensitif AI, kirim dokumen/gambar ke cloud,
  hapus semua data.

## 3. Design system

- Primary electric blue `#2563EB` (terang) / `#5B8CFF` (gelap);
  secondary soft violet `#8B7CF6`; gradien aksen biru→violet dipakai hemat
  (orb, ikon, tombol kirim/voice, indikator terpilih).
- Background terang putih bersih `#FFFFFF`/`#F7F8FC`; gelap deep charcoal
  `#101216`; kartu tonal kontras halus, radius 20–28dp, elevasi rendah.
- Tipografi besar: sapaan 30sp bold, judul layar 28sp, isi 14–15sp,
  label 11–12sp; hierarki lewat ukuran/berat, bukan warna berlebihan.
- Ikon: glyph teks konsisten dalam lingkaran tonal (tanpa dependensi ikon baru,
  ringan); ikon launcher orisinal: bintang NOVA putih di atas gradien biru-violet.
- Animasi: orb bernapas (skala/alpha lambat), waveform bar saat listening/speaking,
  transisi tab sederhana; tidak ada blur mahal — aman untuk HP kelas menengah.
- Aksesibilitas: kontras teks ≥4.5:1 pada permukaan utama, target sentuh ≥44dp,
  label teks selalu menyertai glyph.

## 4. Komponen reusable

- `NovaCard` (kartu rounded tonal), `ScreenTitle`, `SectionLabel`
- `GradientOrb(size, active)` — orb AI Home/Voice
- `StatusPill(text, ok)` — status AI / Not Configured / Completed / Pending
- `QuickActionCard(glyph, title, subtitle, onClick)`
- `DiscoverCard(...)`, `ProfileRow(glyph, title, subtitle, status, onClick)`
- `MarkdownText(text)` — bold/italic/list/code block sederhana, tanpa library
- `ChatBubble`, `FollowUpChips`, `Waveform(active)`
- `EmptyState(text)`, dialog konfirmasi tool sensitif (Fase 1 dipertahankan)

## 5. Spesifikasi interaksi

- Home input: ketik → Kirim membuka Chat dan menjalankan (perintah lokal dulu,
  lalu provider bila terpasang). Lampiran: pilih gambar/dokumen, chip lampiran
  tampil, persetujuan kirim ke cloud wajib dicentang sebelum terkirim.
- Chat: streaming SSE tampil bertahap; markdown dirender; Salin/Bagikan/Dengarkan/
  Ulangi (regenerate jawaban terakhir dari prompt user terakhir); saran tindak
  lanjut kontekstual sederhana (ringkas, jelaskan lebih sederhana, buat catatan,
  terjemahkan) yang benar-benar mengirim prompt lanjutan.
- Voice: tap mic → RecognizerIntent id-ID (izin RECORD_AUDIO saat dipakai);
  hasil bicara dikirim sebagai chat dan dijawab TTS bila aktif; tombol Stop
  menginterupsi TTS; indikator listening selama recognizer terbuka, speaking
  selama TTS bunyi (UtteranceProgressListener). Tidak ada klaim realtime/
  always-listening; riwayat suara = pesan yang masuk lewat voice (ditandai di log).
- Activity: pencarian teks + chip filter menyaring gabungan chat/tool/aktivitas.
- Loading: indikator berpikir di Chat, status "Membaca…" di Files, skeleton
  sederhana berupa kartu placeholder saat data lokal kosong/belum dimuat.
- Error: pesan jelas per kode HTTP provider; Not Configured selalu disertai
  langkah menghubungkan.

## 6. Rencana implementasi (v2 ini)

1. `core/Premium.kt`: parser markdown blok, katalog Discover/Google,
   saran cerdas & follow-up, filter Activity, payload lampiran gambar
   (OpenAI-compatible `image_url` data URL) — semua ter-unit-test.
2. `AiProtocol.buildChatBody` mendukung `ChatTurn.imageDataUrl` opsional
   (kompatibel mundur; teks biasa tidak berubah).
3. UI: navigasi 4 tab + halaman dalam; Home/Discover/Activity/Profile baru;
   Chat premium; Voice screen; Files/Memory/Agent/Automation/Settings
   Fase 1 dipindah ke struktur baru tanpa menghilangkan fungsi.
4. Preferensi baru: bahasa, memory enable/disable, kecepatan TTS.
5. Ikon launcher gradien biru-violet; tema electric blue/soft violet,
   putih/charcoal; versionCode 2, versionName `2.0.0-premium`,
   APK `NovaAI-v2.apk`, signer sama (install-over, data utuh).
6. Unit test lama + baru; README/arsitektur diperbarui jujur.

Di luar v2 (jujur): OCR/Image Understanding lokal, Google OAuth penuh,
n8n/MCP/Hermes integrasi penuh, AI Recorder, Smart Scene, skill pihak ketiga,
streaming+tool calling bersamaan.
