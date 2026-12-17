# Jovi Assisten

Asisten AI Android pribadi berbahasa Indonesia, bergaya Liquid Glass/OriginOS dan ditujukan untuk vivo V40 Lite 5G. Proyek ini bukan aplikasi resmi vivo atau Jovi.

## Teknologi
- Kotlin, Jetpack Compose, Material 3
- Gemini 2.5 Flash
- Google Calendar, Google Tasks, Health Connect
- CameraX dan ML Kit untuk OCR serta QR/barcode
- DataStore untuk preferensi lokal

## Konfigurasi
Buat local.properties di root proyek dan tambahkan GEMINI_API_KEY=kunci_api_anda. Jangan commit file local.properties, API key, keystore, atau google-services.json.

Untuk Calendar dan Tasks, aktifkan API terkait di Google Cloud Console dan daftarkan OAuth Android client untuk paket com.jovi.assistant dengan SHA-1 sertifikat build.

## Build
Buka repo di Android Studio, sinkronkan Gradle, lalu jalankan konfigurasi app. Build terminal memerlukan Gradle wrapper atau instalasi Gradle yang kompatibel.

Fitur yang memerlukan Gemini, OAuth Google, Health Connect, kamera, atau izin sistem perlu konfigurasi dan persetujuan pengguna masing-masing.

## Status
Proyek masih dalam pengerjaan dan belum diverifikasi dengan build Android. Jangan anggap APK siap rilis sampai sinkronisasi dan build berhasil.
