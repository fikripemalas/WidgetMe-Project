# WidgetMe 0.1.0 (@pikripemalas)
## Build
Unggah isi folder ini ke repo GitHub (termasuk `.github`), buka Actions > Build APK, unduh artifact `WidgetMe-apk`.
Lokal: JDK 17 + Android SDK 35 + Gradle 8.9, lalu `gradle assembleDebug`.
APK debug dari Actions bisa berbeda tanda tangan tiap build, jadi pemasangan ulang mungkin perlu uninstall (data hilang).
## Sudah dibuat
Photo Picker, zoom/posisi/putar, ukuran 2x2/4x2/4x4 (bisa di-resize), sudut, jarak tepi, bingkai, latar,
preview, simpan/edit/duplikat/hapus, widget per instance, tema (DataStore), bagikan aplikasi.
## Belum
Blur, font Google Sans, ukuran Wide/Custom, tipe widget, Gallery/Slideshow, shadow, halaman terpisah
(Settings, About, Support), QRIS, bahasa EN/JA, pengaturan lain, ikon dinamis.
## Uji di HP
Pasang widget, tutup aplikasi, restart HP, resize, edit, hapus.
