# Arsitektur NOVA AI

## Lapisan

```
ui/      MainActivity.kt  — Activity, tema premium, navigasi 4 tab + halaman dalam,
                            NovaState (state + orkestrasi chat/tool/voice/lampiran)
         PremiumScreens.kt— Home asisten (+Smart Scene, input melayang, chip), Discover, Activity timeline, Profile, Voice (+percakapan berkelanjutan), MarkdownText
         V3Screens.kt     — Smart Vision/Snap Note/QR, AI Recorder, AI Search, Skill System
         V4Screens.kt     — kartu Smart Scene (agenda v5, kebiasaan, notifikasi berkelompok, Vision), Panduan Izin, overlay asisten
         Screens.kt       — AI Chat premium, Agent/AI Tools & Skills
         Screens2.kt      — Files, Smart Memory, Automation Center
         SettingsScreen.kt— provider, profil, tampilan, privasi
core/    Json.kt          — JSON minimal tanpa dependensi (parse/stringify)
         Core.kt          — preset provider, protokol OpenAI-compatible (body/parse/SSE/error,
                            termasuk pesan gambar vision), memori, ringkasan, sapaan
         Commands.kt      — parser perintah lokal bahasa Indonesia + tool registry
         Premium.kt       — markdown lite, katalog Discover/Google, saran/follow-up,
                            filter Activity, payload lampiran gambar
         V3.kt            — Smart Scene, cuaca Open-Meteo parse, AI Search semantik lokal,
         V4.kt            — saring notifikasi, kebiasaan minum/langkah, teks layar, perintah perangkat
         V5.kt            — kelompok notifikasi, agenda kalender hari ini/besok, state percakapan suara, chip saran
                            katalog skill, analisis recorder, gabung/ekspor dokumen, klasifikasi QR
data/    Db.kt            — Room v2: chat, memories, notes, activity, tool_runs + reminders, documents, recordings, skill_runs (migrasi 1→2)
         Stores.kt        — SecretStore (AES-GCM + Android Keystore), AppPrefs
         AiClient.kt      — HttpURLConnection: /models, /chat/completions, streaming SSE
         AndroidHelpers.kt— AlarmManager pengingat + laporan harian, cuaca Open-Meteo,
         V5Data.kt        — DeviceCalendar: baca CalendarContract.Instances hari ini/besok (opt-in READ_CALENDAR)
                            buka aplikasi via Intent, ekstraksi teks PDF sederhana
```

`core/` tidak bergantung Android sehingga bisa di-unit-test di JVM (49 test, `run_tests.sh`).
Dokumen desain v2: `docs/DESAIN-V2.md`. Database Room versi 2 sejak app v3 dan tidak berubah di v4/v5; migrasi 1→2 hanya CREATE TABLE baru, data lama utuh.

## Alur chat

1. Pesan user disimpan ke Room.
2. `CommandParser` mencoba perintah lokal dulu — bila cocok, langsung dijalankan (tanpa key/internet).
3. Bila bukan perintah lokal dan AI belum terpasang → jawaban jujur Not Configured + arahan.
4. Bila AI terpasang:
   - Streaming nyala → SSE, teks tampil bertahap, lalu disimpan.
   - Streaming mati → request non-streaming dengan definisi tool yang aktif;
     tool tidak sensitif jalan langsung, tool sensitif menunggu konfirmasi user (dialog).
5. Semua hasil tool dicatat ke `tool_runs` + `activity`.

## Keamanan

- API key: AES-256-GCM, kunci di Android Keystore, ciphertext di SharedPreferences privat.
  Tidak ada key di source, log, atau chat.
- Izin: INTERNET (provider pilihan user), RECORD_AUDIO (saat tombol mikrofon),
  POST_NOTIFICATIONS (pengingat), READ_CALENDAR (opt-in, diminta hanya saat user tap
  aktifkan agenda; acara hari ini/besok dibaca lokal, tidak disimpan/dikirim),
  ACTIVITY_RECOGNITION (sensor langkah opt-in). Akses notifikasi dan Accessibility
  Baca Layar hanya bila user mengaktifkan sendiri di Pengaturan sistem.
  Tidak ada lokasi, kontak, SMS, kamera.
- Dokumen: hanya file pilihan user (SAF); kirim ke cloud butuh checkbox persetujuan per dokumen.
- `allowBackup=false`; hapus semua data tersedia di Settings.

## Keputusan teknis Fase 1

- Compose + Material 3 + Room dipakai sungguhan (tersedia di cache offline).
- ML Kit OCR + barcode bundled diunduh dari Google Maven (2026-12-15) dan dibundel di APK
  agar offline tanpa Play services; konsekuensinya APK membesar. WorkManager tidak dipakai;
  pengingat + laporan harian via AlarmManager inexact.
- Tanpa SDK AI eksternal: satu klien OpenAI-compatible melayani OpenAI/Gemini/OpenRouter/custom.
- Build manual offline (aapt2/KSP/kotlinc/d8/apksigner) karena Gradle daemon terblokir di VM;
  file Gradle tetap ada untuk Android Studio.

## Roadmap fase berikutnya

- Fase 2: tool calling + streaming bersamaan, daftar model dari provider di UI, multi-percakapan.
- Selesai v3: OCR/QR lokal, Snap Note, AI Recorder, Smart Scene + cuaca kota + laporan
  terjadwal, AI Search, skill system bawaan, dokumen gabung/ekspor.
- Selesai v5: agenda kalender perangkat opt-in, percakapan suara berkelanjutan
  (maks 8 putaran, tombol berhenti), notifikasi berkelompok, Home/overlay asisten bawaan.
- Fase berikutnya: pengenalan objek, transkrip file audio penuh.
- Fase 5: integrasi n8n/MCP/Hermes/Google OAuth penuh.
