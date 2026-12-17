# Jovi Assisten

Aplikasi asisten AI Android berbahasa Indonesia dengan antarmuka Liquid Glass. Target perangkatnya vivo V40 Lite 5G; aplikasi ini adalah proyek pihak ketiga dan bukan produk resmi vivo atau Jovi.

## Teknologi

- Kotlin, Jetpack Compose, Material 3
- Gemini API untuk chat dan analisis gambar
- Google Calendar dan Google Tasks melalui OAuth
- Health Connect, CameraX, ML Kit, DataStore
- Layanan Android opsional: akses notifikasi, aksesibilitas, dan foreground service

## Konfigurasi lokal

Buat `local.properties` di direktori proyek:

```properties
sdk.dir=/lokasi/Android/Sdk
GEMINI_API_KEY=isi_kunci_gemini_di_sini
```

Buat API key di [Google AI Studio](https://aistudio.google.com/apikey). Ketersediaan free tier dan kuota bergantung pada akun/proyek; periksa batas penggunaan di dashboard. Jangan commit API key atau `local.properties`. Key yang dipakai langsung oleh aplikasi akan tertanam di APK dan dapat diekstrak; cara ini hanya untuk build pribadi. Untuk distribusi, pindahkan panggilan API ke backend milik sendiri.

Untuk fitur Calendar dan Tasks, aktifkan API Google terkait dan konfigurasi OAuth Android client untuk paket `com.jovi.assistant` serta SHA-1 sertifikat penandatanganan.

## Build

Buka proyek di Android Studio dengan Android SDK 36 dan JDK 17, lalu sinkronkan Gradle dan pilih **Build > Build APK(s)**. Pengaturan Gradle wrapper tersedia di `gradle/wrapper/gradle-wrapper.properties`.

## Izin

Kamera, mikrofon, notifikasi, Health Connect, aksesibilitas, overlay, dan layanan latar hanya berfungsi setelah konfigurasi dan izin sistem terkait diaktifkan. Berikan izin secara selektif sesuai fitur yang digunakan.

## Status proyek

Struktur dasar aplikasi, Activity, layar, service, dan repository Gemini untuk chat dan analisis gambar sudah tersedia di branch `main`. Google Calendar/Tasks baru memiliki alur akun, belum menjalankan operasi API; Health Connect belum membaca data; layar Vision masih placeholder. Proyek belum diverifikasi dengan build APK. Sinkronkan Gradle dan selesaikan integrasi tersebut sebelum menganggap aplikasi siap dipakai atau dirilis.
