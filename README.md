# EscapeMaster Auto Clicker

START → hitung mundur 50 detik → screenshot terbaru → OCR → klik angka terkecil → 350 ms → klik lokasi tanda → selesai.

Android 11+ (minSdk 30), Kotlin, ML Kit Text Recognition (model di dalam APK), tanpa root.

## Status build
APK **belum pernah dikompilasi**: server Google (Android Gradle Plugin, ML Kit) tidak bisa diakses
dari lingkungan tempat proyek ini dibuat. Yang sudah diperiksa:
- 13 unit test logika angka, timer, dan urutan klik: lulus.
- Kode Kotlin dikompilasi terhadap Android API 23 dengan stub buatan untuk API baru dan ML Kit:
  tanpa error (PlatformCompat.kt tidak ikut diperiksa).
- Resource XML: diperiksa aapt2 (atribut khusus API 24+ dikecualikan).
- Gradle Sync, build asli, dan uji di HP: belum.

## Cara membuat APK

### A. GitHub Actions (tanpa komputer)
1. Buat repository baru di GitHub.
2. Unggah **isi** folder ini (termasuk folder tersembunyi `.github`) ke repository.
3. Buka tab **Actions** → **Build APK** → tunggu selesai.
4. Unduh artifact `EscapeMaster-debug-apk`, ekstrak, lalu pasang `app-debug.apk`.

### B. Android Studio
1. Open → pilih folder ini → tunggu Gradle Sync.
2. Build → Build APK(s). Hasil: `app/build/outputs/apk/debug/app-debug.apk`.
   Lewat terminal: `./gradlew testDebugUnitTest assembleDebug`.

## Pemasangan
1. Pasang APK (izinkan "Instal aplikasi tidak dikenal").
2. Buka aplikasi → **AKTIFKAN LAYANAN** → aktifkan di Pengaturan Aksesibilitas.
3. Android 13+: jika tombol terkunci, buka Info aplikasi → ⋮ → **Izinkan setelan terbatas**.

## Pemakaian
1. **TAMPILKAN PANEL MELAYANG**, lalu buka layar target.
2. **TANDAI LOKASI** → geser tanda silang → **SIMPAN LOKASI**.
3. Tekan **START** di panel. **STOP** membatalkan kapan saja.

## Aturan deteksi
- Dibaca: `7`, `-3`, `1.000` / `1,000` (seribu), `1,5` / `1.5`, `Rp25.000`, `40%`, `x3`.
- Diabaikan: jam `12:30`, `1/2`, teks campur huruf (`5G`, `1K`, `2.5M`).
- Status bar, panel, dan tanda silang tidak ikut dibaca.
- Angka sama kecil: dipilih yang paling atas, lalu paling kiri.
- Semua angka lain di layar ikut dibandingkan (level, skor, navigasi, dan sebagainya).

## Tidak akan mengeklik jika
OCR/screenshot gagal atau tidak merespons, tidak ada angka, lokasi belum ditandai, layar mati atau
terkunci, aplikasi ini sendiri yang sedang tampil, atau orientasi berbeda dari saat menandai.

## Batasan
- ML Kit kadang melewatkan satu digit yang berdiri sendiri, font dekoratif, atau teks sangat kecil.
  Jika angka terkecil terlewat, angka terkecil berikutnya yang diklik. Cek dulu "Angka terkecil".
- Layar yang memblokir screenshot (FLAG_SECURE) tidak bisa dibaca.
- Saat klik, panel disembunyikan sebentar bila menutupi target.

## Daftar uji di HP
- [ ] Layanan aktif dan panel tampil.
- [ ] Lokasi tetap tersimpan setelah aplikasi ditutup.
- [ ] "Angka terkecil" benar selama timer berjalan.
- [ ] Kedua klik tepat sasaran (aktifkan Opsi pengembang → Lokasi penunjuk).
- [ ] STOP membatalkan; START dua kali tidak membuat dua timer.
- [ ] Layar tanpa angka tidak menghasilkan klik.

## Struktur
`app/src/main/java/com/escapemaster/autoclicker/`
`MainActivity`, `AutoClickAccessibilityService`, `OCRManager`, `TimerManager`, `CoordinateManager`,
`OverlayController`, `PlatformCompat`, `AppState`, dan `core/` (logika murni yang diuji).
