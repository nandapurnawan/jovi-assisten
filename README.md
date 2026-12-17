# Jovi Assisten

Aplikasi asisten AI Android berbahasa Indonesia dengan antarmuka Liquid Glass. Target perangkatnya vivo V40 Lite 5G; proyek ini pihak ketiga dan bukan produk resmi vivo atau Jovi.

## Teknologi

- Kotlin, Jetpack Compose, Material 3
- Gemini API untuk chat dan analisis gambar
- ML Kit GenAI Prompt API untuk pemeriksaan dukungan Gemini Nano/AICore pada perangkat
- Google Calendar dan Google Tasks melalui OAuth
- Health Connect, CameraX, DataStore

## Konfigurasi lokal

Buat `local.properties` di direktori proyek:

```properties
sdk.dir=/lokasi/Android/Sdk
GEMINI_API_KEY=isi_kunci_gemini_di_sini
```

Buat API key di [Google AI Studio](https://aistudio.google.com/apikey). Pemeriksaan di aplikasi memastikan key terisi dan internet tersedia, tetapi tidak memvalidasi key, kuota, atau tagihan. Jangan commit API key atau `local.properties`. Key yang dipakai langsung oleh aplikasi akan tertanam di APK dan dapat diekstrak; cara ini hanya untuk build pribadi. Untuk distribusi, pindahkan panggilan API ke backend milik sendiri.

Untuk Calendar dan Tasks, aktifkan Google Calendar API serta Google Tasks API dan konfigurasi OAuth Android client untuk paket `com.jovi.assistant` serta SHA-1 sertifikat penandatanganan.

## Build

Buka proyek di Android Studio dengan Android SDK 36 dan JDK 17, sinkronkan Gradle, lalu pilih **Build > Build APK(s)**. Pengaturan Gradle wrapper ada di `gradle/wrapper/gradle-wrapper.properties`.

## Status proyek

- Chat Gemini dan analisis gambar melalui kamera sudah diimplementasikan.
- Pengaturan kini memeriksa ketersediaan Gemini Nano secara runtime melalui ML Kit/AICore, status key dan jaringan Gemini cloud, serta kelayakan awal perangkat untuk model lokal.
- Pemeriksaan cloud tidak mengirim permintaan uji, jadi key yang salah atau kuota habis tetap bisa terlihat “siap”.
- Inferensi model lokal LiteRT-LM belum diintegrasikan; pemeriksaan perangkat hanya diagnostik dan tidak menjalankan model.
- Health Connect membaca langkah dan kalori harian setelah izin diberikan.
- Google Workspace dapat membaca agenda dan Tasks, menambahkan Tasks, serta menandai Tasks selesai setelah OAuth/API dikonfigurasi.
- Build APK belum diverifikasi.
