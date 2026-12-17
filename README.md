# Jovi Assisten

Aplikasi asisten AI Android berbahasa Indonesia dengan antarmuka Liquid Glass. Target perangkatnya vivo V40 Lite 5G; proyek ini pihak ketiga dan bukan produk resmi vivo atau Jovi.

## Teknologi

- Kotlin, Jetpack Compose, Material 3
- Gemini API untuk chat dan analisis gambar
- Google Calendar dan Google Tasks melalui OAuth
- Health Connect, CameraX, DataStore
- Layanan Android opsional: akses notifikasi, aksesibilitas, dan foreground service

## Konfigurasi lokal

Buat `local.properties` di direktori proyek:

```properties
sdk.dir=/lokasi/Android/Sdk
GEMINI_API_KEY=isi_kunci_gemini_di_sini
```

Buat API key di [Google AI Studio](https://aistudio.google.com/apikey). Ketersediaan free tier dan kuota bergantung pada akun/proyek; periksa batas penggunaan di dashboard. Jangan commit API key atau `local.properties`. Key yang dipakai langsung oleh aplikasi akan tertanam di APK dan dapat diekstrak; cara ini hanya untuk build pribadi. Untuk distribusi, pindahkan panggilan API ke backend milik sendiri.

Untuk Calendar dan Tasks, aktifkan Google Calendar API serta Google Tasks API dan konfigurasi OAuth Android client untuk paket `com.jovi.assistant` serta SHA-1 sertifikat penandatanganan.

## Build

Buka proyek di Android Studio dengan Android SDK 36 dan JDK 17, sinkronkan Gradle, lalu pilih **Build > Build APK(s)**. Pengaturan Gradle wrapper ada di `gradle/wrapper/gradle-wrapper.properties`.

## Izin

Kamera, mikrofon, notifikasi, Health Connect, aksesibilitas, overlay, dan layanan latar hanya berfungsi setelah izin sistem terkait diaktifkan. Berikan izin secara selektif sesuai fitur yang digunakan.

## Status proyek

- Chat Gemini dan analisis gambar melalui kamera sudah diimplementasikan.
- Health Connect membaca jumlah langkah dan kalori harian setelah izin diberikan.
- Google Workspace dapat membaca agenda dan Tasks, menambahkan Tasks, serta menandai Tasks selesai setelah OAuth/API dikonfigurasi.
- Gemini belum menjalankan aksi otomatis ke Calendar/Tasks atau kontrol sistem.
- Build APK belum diverifikasi; sinkronkan Gradle dan build di Android Studio untuk menemukan masalah kompatibilitas yang tersisa.
