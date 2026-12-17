# Jovi Assisten

Aplikasi asisten AI Android berbahasa Indonesia dengan antarmuka Liquid Glass. Target perangkatnya vivo V40 Lite 5G; aplikasi ini adalah proyek pihak ketiga dan bukan produk resmi vivo atau Jovi.

## Teknologi

- Kotlin, Jetpack Compose, Material 3
- Gemini untuk percakapan dan analisis gambar
- Google Calendar dan Google Tasks melalui OAuth
- Health Connect, CameraX, ML Kit, DataStore
- Layanan Android opsional: akses notifikasi, aksesibilitas, dan foreground service

## Konfigurasi lokal

Buat `local.properties` di direktori proyek:

```properties
sdk.dir=/lokasi/Android/Sdk
GEMINI_API_KEY=isi_kunci_gemini_di_sini
```

Jangan commit API key, `local.properties`, keystore, atau kredensial OAuth. Kunci yang ditanam ke APK tetap dapat diekstrak; untuk distribusi publik, pindahkan panggilan AI ke backend milik sendiri.

Untuk fitur Calendar dan Tasks, aktifkan API Google terkait dan konfigurasi OAuth Android client untuk paket `com.jovi.assistant` serta SHA-1 sertifikat penandatanganan.

## Build

Buka proyek di Android Studio dengan Android SDK 36 dan JDK 17, lalu sinkronkan Gradle dan pilih **Build > Build APK(s)**. Pengaturan Gradle wrapper tersedia di `gradle/wrapper/gradle-wrapper.properties`.

## Izin

Kamera, mikrofon, notifikasi, Health Connect, aksesibilitas, overlay, dan layanan latar hanya berfungsi setelah konfigurasi dan izin sistem terkait diaktifkan. Berikan izin secara selektif sesuai fitur yang digunakan.

## Status proyek

Struktur dasar aplikasi, Activity, layar, service, dan repository Gemini sudah tersedia di branch `main`. Google Calendar/Tasks baru memiliki alur akun, belum menjalankan operasi API; Health Connect belum membaca data; layar Vision masih placeholder. Proyek belum diverifikasi dengan build APK. Sinkronkan Gradle dan selesaikan integrasi tersebut sebelum menganggap aplikasi siap dipakai atau dirilis.
