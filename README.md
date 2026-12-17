# Jovi Assisten

Asisten AI pribadi untuk Android, berbahasa Indonesia, dibuat untuk HP yang
tidak punya aplikasi asisten bawaan. Nama tampilan di aplikasi: **Jovi Mate**
(package `com.novaai.app`, versi 8.0.0).

> **Catatan:** proyek pribadi/komunitas, **bukan aplikasi resmi vivo/Jovi**
> dan tidak berafiliasi dengan vivo. Tidak ada aset, logo, atau kode resmi
> vivo di repo ini, dan aplikasi ini tidak punya hak istimewa sistem vivo.

## Fitur

- 3 tab saja: **Beranda, Asisten, Pengaturan**, bahasa Indonesia ramah.
- Desain gelap AMOLED dengan kartu kaca bertepi gradasi biru–ungu,
  mode terang lavender, dan pilihan tema Terang / Gelap AMOLED / Ikut HP.
- Tombol tepi melayang + lembar bantuan di atas aplikasi lain
  (izin "tampil di atas aplikasi" opsional, diaktifkan pengguna sendiri).
- Baca layar saat diminta pengguna (izin aksesibilitas opsional) dan
  pindai gambar/screenshot dengan OCR ML Kit di perangkat.
- Kartu aksi kontekstual: ringkas, terjemahkan, balas pesan, buat catatan,
  buka Maps, simpan ke kalender.
- Ringkasan notifikasi lokal (izin akses notifikasi opsional), agenda
  kalender perangkat, cuaca, langkah, dan pengingat minum.
- Penyedia AI pilihan pengguna: Gemini, endpoint OpenAI-compatible,
  OpenRouter, atau webhook n8n. Tanpa kunci AI, mode lokal tetap bisa
  dipakai untuk fungsi dasar.
- 75 unit test.

## Privasi

- Semua izin sensitif (baca layar, notifikasi, tampil di atas aplikasi,
  kalender) bersifat opsional dan diaktifkan sendiri oleh pengguna.
- Isi layar dan notifikasi hanya dikirim ke penyedia AI setelah pengguna
  menekan aksinya secara eksplisit.
- Kunci API hanya dimasukkan dan disimpan di dalam aplikasi
  (terenkripsi AES-GCM dengan Android Keystore). Jangan pernah menaruh
  kunci API, keystore, atau file `google-services.json` di repo ini —
  `.gitignore` sudah mengecualikannya.

## Status

- Versi 8.0.0 (versionCode 8), minSdk 29 (Android 10), targetSdk 35.
- Belum teruji menyeluruh di perangkat nyata dan ke penyedia AI sungguhan.
- Belum ada: Google Calendar/Tasks OAuth, Health Connect, CameraX,
  Google Home.

## Build

Proyek Kotlin + Jetpack Compose + Material 3 + Room. Buka folder ini di
Android Studio, lalu build modul `app`. Gradle wrapper belum disertakan
di repo ini.

## Lisensi

Belum ditentukan. Sampai ada file lisensi, semua hak cipta dipegang
pemilik repo; silakan baca dan pelajari kodenya, tapi jangan
mendistribusikan ulang tanpa izin.
