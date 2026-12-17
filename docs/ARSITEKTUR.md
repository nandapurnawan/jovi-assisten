# Arsitektur Jovi Assisten

Paket aplikasi: `com.jovi.assistant`  
Nama proyek Gradle: `JoviAssisten`

## Lapisan aplikasi

- `ui/theme`: palet gelap dan tema Compose.
- `ui/components`: kartu Liquid Glass, orb, dan gelombang animasi.
- `ui/screens`: dashboard, asisten, kamera, dan pengaturan izin.
- `viewmodel`: state layar dan alur interaksi.
- `data/model`: model agenda, tugas, notifikasi, kesehatan, dan percakapan.
- `data/local`: preferensi lokal menggunakan DataStore.
- `data/repository`: integrasi Gemini, Google Workspace, dan Health Connect.
- `service`: listener notifikasi, pembaca layar, dan foreground service.

## Alur asisten

1. UI mengirim teks pengguna ke ViewModel.
2. Repository meneruskan prompt ke model Gemini.
3. Jika model meminta tool, aplikasi menjalankan aksi lokal atau layanan Google yang telah dikonfigurasi.
4. Hasil aksi dikembalikan ke percakapan sebagai jawaban dan status tool.

Aksi yang memerlukan izin atau akun hanya tersedia setelah pengguna mengaktifkannya di Android atau menyambungkan akun terkait.

## Privasi dan konfigurasi

- Kunci Gemini diambil dari `local.properties` untuk build lokal. Jangan masukkan kunci nyata ke Git.
- Akses layar dan notifikasi memerlukan persetujuan khusus dari Pengaturan Android.
- Izin kamera, mikrofon, dan Health Connect diminta hanya untuk fitur terkait.
- Proyek ini masih dalam pengerjaan. Daftar komponen pada konfigurasi/manifest harus cocok dengan kelas yang tersedia sebelum build dinyatakan siap.
