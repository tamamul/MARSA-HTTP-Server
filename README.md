# MARSA HTTP Server

Aplikasi Android native (Kotlin + Jetpack Compose + Ktor Server CIO) untuk menjadikan HP Android sebagai HTTP File Server lokal di jaringan Wi-Fi yang sama.

## Fitur Utama
- Dashboard modern dengan status ON/OFF, IP otomatis, port 8080, token akses, jumlah file, dan QR Code.
- Berjalan sebagai Foreground Service.
- Akses file aman menggunakan Storage Access Framework (SAF).
- Browser UI responsif (Putih, Biru, Hijau): Grid/List view, thumbnail & preview foto, streaming video (HTTP Range), upload multipart, download, buat folder, rename, delete, search, filter, dan sorting.

## Cara Build APK
1. Push semua file ke repositori GitHub Anda.
2. GitHub Actions (`.github/workflows/android-build.yml`) akan otomatis menjalankan build dan menghasilkan artifact `marsa-http-server-debug-apk`.
3. Atau buka proyek di Android Studio dan jalankan **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Cara Penggunaan
1. Buka aplikasi **MARSA HTTP Server** di HP.
2. Tekan **Pilih** untuk memilih folder yang akan dibagikan.
3. Tekan **START**.
4. Scan **QR Code** dari perangkat lain di jaringan Wi-Fi yang sama atau salin URL yang tampil.