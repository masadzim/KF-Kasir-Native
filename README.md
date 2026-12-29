# KF Kasir — Native Android (Kotlin + Jetpack Compose)

Aplikasi kasir native untuk **The Kebab Factory (Ponorogo)**, hasil rewrite dari PWA
`kasir.html` + `login.html` (`https://www.thekebabfactory.biz.id`) menjadi aplikasi Android
Kotlin + Jetpack Compose.

- **Package / applicationId**: `id.thekebabfactory.kasir`
- **Nama aplikasi**: KF Kasir
- **Versi**: 1.1.0 (versionCode 2)
- **Min SDK**: 26 (Android 8.0) · **Target/Compile SDK**: 34 · **Kotlin**: 1.9.24 · **AGP**: 8.5.2

## Status

- APK debug & release sudah berhasil dibangun.
- Unit test logika (`./gradlew testDebugUnitTest`): 10 test lulus.
- Release APK sudah di-install dan dibuka di HP fisik yang terhubung (`CPH2591`, Android 15)
  lewat `adb`. ADB awalnya berstatus `unauthorized`; setelah otorisasi USB debugging diberikan,
  instalasi dan peluncuran berhasil.
- Jika Avast Mobile Security menampilkan peringatan *"Suspicious app found"* saat APK sideload
  dipasang/di-update, itu false-positive umum untuk APK di luar Play Store — pilih **Cancel**
  (jangan Uninstall), atau tambahkan KF Kasir ke pengecualian Avast.

## Fitur (paritas PWA)

- **Welcome splash** `kasir_welcome.jpg` (1600 ms lalu fade 650 ms) setiap aplikasi dibuka.
- **Login native**:
  - Kasir/KDS: username + password → OTP 6 digit → pilih cabang (jika lebih dari satu) → mulai bekerja.
  - Admin: kirim OTP ke WhatsApp/email admin → verifikasi → langsung masuk.
  - Token reCAPTCHA v3 (`action: login`) diambil lewat WebView tersembunyi yang memuat
    `{server}/login.html` dan memanggil `grecaptcha.execute` via bridge `KFAndroid`.
  - Fallback **"Login lewat halaman web"**: WebView penuh ke `{server}/login.html`, sesi diambil
    dari `localStorage.kf_session`.
  - Server API bisa diubah dari layar login (default `https://www.thekebabfactory.biz.id`).
- **Shell responsif**:
  - HP (< 768 dp): top bar + drawer + bottom nav (POS, Online, Keranjang dengan badge, Riwayat,
    Laporan, Atur) + keranjang bottom sheet.
  - Tablet/lebar (≥ 768 dp): sidebar + panel pesanan kanan.
- **Point of Sale**: chip kategori ("Semua Menu" + kategori), toggle Grid/List, kartu produk dengan
  badge, harga `fmtR`, tombol 3D "Pesan"; modal varian (opsi pertama terpilih, catatan, qty stepper),
  penggabungan item keranjang dengan `id + varianLabel + note` yang sama.
- **Keranjang**: tambah/kurang qty (qty 0 menghapus), Hapus, Reset (toast "Keranjang direset"),
  total, "Bayar Sekarang" nonaktif saat kosong.
- **Pembayaran**: nama/WA opsional, Tunai (input nominal + Kembalian "(kurang)") atau QRIS
  (`qrisbayar.jpg` + catatan), tombol hijau "Proses & Cetak Struk".
  - Kirim `newOrderKasir` ke server; bila sukses → toast "Transaksi sukses!".
  - Bila gagal → transaksi tetap disimpan `synced=false`, masuk antrean `kf_order_queue`, muncul
    dialog peringatan; bila pesan error mengandung `sesi|expired|login` → logout setelah OK.
  - Uang tunai kurang → toast "Uang tidak cukup!".
- **Antrean offline**: order gagal terkirim otomatis dikirim ulang saat login/bootstrap, sinkronisasi
  manual (pill Online/Offline di top bar), dan setelah `verifySession`.
- **Riwayat**: filter Hari Ini / Kemarin / Minggu Ini / Bulan Ini / Semua / Tanggal Tertentu (rentang
  tanggal), tombol "Kirim Ulang Trx Belum Masuk Server (n)" dengan konfirmasi dan laporan hasil,
  kartu transaksi (Cetak ulang, status "Belum masuk server"), Hapus dengan konfirmasi + izin admin
  (`verifyAdminApproval`, minta kredensial admin bila role bukan admin).
- **Laporan**: filter yang sama; "Total Omset: Rp ..." dan "Total Nota: n".
- **Pesanan Online**: tarik `getAllOrders`, badge pesanan `Baru` non-KASIR, kartu aktif dengan
  warna status (Baru merah, Diproses oranye, Siap hijau), tombol Proses (mencatat transaksi online +
  cetak struk), toggle "Tampilkan/Sembunyikan selesai/batal hari ini (n)".
- **Pengaturan Struk**: logo (Upload File → data URL base64 maks 2 MB, atau Link URL) + preview
  (logo / default mascot + wordmark), Nama Toko, Tagline/Alamat, No. WhatsApp, Catatan Footer,
  "Simpan Pengaturan Struk" → toast "Pengaturan struk disimpan!".
- **Printer Thermal**:
  - BLE GATT (service UUID sama dengan PWA: `18f0`, `e7810a71-…`, `49535343-…`, `ff00`), koneksi
    dipertahankan, tulis chunk 512 byte.
  - Bluetooth Classic SPP (RFCOMM) untuk printer yang sudah di-pair.
  - USB host bulk OUT (daftar vendor ID sama dengan PWA) + permintaan izin USB.
  - Perintah ESC/POS 32 kolom di-port langsung dari `buildEscPos()` PWA (header, item, fee `Rp{price/1000}rb`,
    footer, cut).
  - Fallback: dialog **Print Android** dengan PDF struk 58 mm (pengganti `window.print()` PWA),
    lengkap dengan logo/mascot/wordmark.
- **Penyimpanan lokal**: `SharedPreferences` `kf_kasir` dengan key & bentuk JSON yang sama seperti
  `localStorage` PWA (`kf_session`, `kf_transactions`, `kf_order_queue`, `kf_struk_settings`) plus
  `kf_base_url`.

## Perbedaan / catatan teknis

- Session PWA di WebAPK/Chrome tidak bisa dibaca langsung oleh aplikasi native (sandbox berbeda),
  jadi pengguna perlu login sekali di aplikasi native.
- Web Bluetooth diganti BLE GATT native; Web Serial/USB diganti USB Host API; `window.print()`
  diganti `PrintManager` PDF 58 mm.
- Font **Inter** (SIL Open Font License, lihat `assets/Inter-OFL.txt`) dibundel agar tipografi
  setara PWA.
- Server default HTTPS; cleartext HTTP diizinkan lewat `network_security_config.xml` agar URL server
  lokal (uji coba/LAN) tetap bisa dipakai dari dialog Server.
- Orientasi dikunci portrait seperti manifest PWA (`portrait-primary`).
- Status bar & navigation bar berwarna oranye `#FF6B00` seperti `theme_color` PWA.

## Struktur utama

```
app/src/main/java/id/thekebabfactory/kasir/
├── MainActivity.kt
├── KasirViewModel.kt            # state + seluruh logika PWA (cart, payment, antrean, recovery, online, struk, sesi)
├── data/
│   ├── Models.kt                # Session, Product, CartItem, Transaction, QueuedOrder, StrukSettings, dll
│   ├── Prefs.kt                 # SharedPreferences (key mirip localStorage PWA)
│   └── Api.kt                   # OkHttp client + parser menu/cabang/orders
├── util/Format.kt               # fmtR, format tanggal/waktu, filter transaksi, helper JSON
├── print/
│   ├── EscPos.kt                # generator ESC/POS 32 kolom (port buildEscPos PWA)
│   ├── ReceiptPdf.kt            # fallback PrintManager PDF 58 mm
│   └── PrinterManager.kt        # BLE GATT, SPP, USB, state printer
└── ui/
    ├── theme/Theme.kt           # warna & tipografi Inter
    ├── Components.kt            # tombol 3D, chip, text field, card, toast, dialog host
    ├── LoginScreen.kt           # login native + reCAPTCHA WebView + fallback web login
    ├── KasirApp.kt              # splash, shell responsif, top bar, sidebar, bottom nav
    ├── PosScreen.kt             # katalog, kategori, grid/list, modal varian
    ├── CartUi.kt                # keranjang (sheet/panel) + dialog pembayaran
    ├── OnlineScreen.kt
    ├── HistoryScreen.kt         # riwayat + laporan + filter tanggal
    ├── SettingsScreen.kt        # struk, printer, server
    └── Images.kt                # pemuat logo data URL / HTTP
app/src/main/assets/             # gambar dari situs PWA (welcome, qris, mascot, wordmark, logo)
app/src/main/res/font/inter.ttf  # font Inter variable
app/src/test/.../LogicTest.kt    # unit test
reference-kasir.html, reference-login.html  # salinan sumber PWA sebagai acuan
```

## Build

Prasyarat: JDK 17, Android SDK (platform 34), Gradle wrapper sudah disertakan.

> Penting: `JAVA_HOME` lingkungan saat ini menunjuk ke Java 25, yang belum didukung parser
> Kotlin DSL Gradle 8.13. Jalankan Gradle dengan JDK 17:

```bash
cd /home/asus/KFKasirNative
export JAVA_HOME=/home/asus/.jdks/jbr-17.0.14
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew assembleDebug      # → app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # → app/build/outputs/apk/release/app-release.apk  (sudah ditandatangani)
./gradlew testDebugUnitTest  # unit test
```

Release ditandatangani dengan keystore `kfkasir-release.jks` (alias `kfkasir`).
Kredensial signing tidak di-commit: diambil dari environment variable
(`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEYSTORE_ALIAS`) saat CI, atau dari `keystore.properties`
(file lokal, ada di `.gitignore`) untuk build lokal. File `.jks` juga ada di `.gitignore`.

## Instal & buka di HP

```bash
adb devices                          # pastikan HP berstatus "device" (USB debugging diizinkan)
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -n id.thekebabfactory.kasir/.MainActivity
```

Saat pertama dibuka: splash → layar login. Login butuh kredensial kasir + OTP WhatsApp, atau
gunakan "Login lewat halaman web" bila verifikasi reCAPTCHA native bermasalah.

## Pengujian

- `LogicTest` (10 test): format rupiah, parseRupiah, `padLR` 32 kolom, `feeLabel`, footer newline,
  format order ID `KF-yyMMdd-4digit`, format tanggal Indonesia, filter transaksi (hari ini/kemarin/
  semua/bulanan/rentang khusus), parser timestamp ISO.
- Uji UI di emulator memakai server mock lokal (`http://10.0.2.2:8765`) untuk login (reCAPTCHA
  tiruan), menu, keranjang, pembayaran, antrean, pesanan online, riwayat, laporan, dan pengaturan.

## Rilis & auto-update (tanpa Play Store)

Aplikasi mengecek update sendiri saat dibuka dan tiap 6 jam: membaca
`https://github.com/masadzim/KF-Kasir-Native/releases/latest/download/version.json`,
membandingkan `versionCode` dengan versi terpasang, lalu menampilkan dialog
update. Pengguna menekan **Update Sekarang**, APK diunduh (checksum sha256
diverifikasi), dan installer Android dibuka. Sekali saja pengguna perlu
mengizinkan "install unknown apps" untuk KF Kasir; aplikasi mengarahkan ke
pengaturan itu bila belum diizinkan. Update bertanda `mandatory` tidak bisa
ditunda. Offline/gagal cek tidak mengganggu kasir.

Cara merilis versi baru:

1. Naikkan `versionCode` (+1) dan `versionName` di `app/build.gradle.kts`
   (mis. `3` / `"1.2.0"`), commit, merge ke `main`.
2. Buat dan push tag yang sama persis dengan versionName:

   ```bash
   git tag v1.2.0
   git push origin v1.2.0
   ```

   Workflow `release.yml` build APK/AAB bertanda tangan, membuat GitHub
   Release `v1.2.0`, dan mengunggah `KF-Kasir-v1.2.0.apk` + `version.json`.
   Tag yang tidak cocok dengan versionName membuat workflow gagal.
3. Alternatif manual: tab **Actions → Build Release APK/AAB → Run workflow**,
   isi catatan rilis dan centang *mandatory* bila update wajib. Untuk rilis
   tag, update wajib ditandai dengan `[mandatory]` di pesan commit terakhir.

> **Repo private:** URL `releases/latest/download/...` hanya bisa diakses
> tanpa login bila repo publik. Selama repo ini private, aplikasi di HP
> tidak bisa membaca version.json/APK. Pilihan: jadikan repo publik (pastikan
> tidak ada rahasia di repo — signing tetap di secrets), buat repo rilis
> publik terpisah, atau sajikan version.json + APK lewat proxy publik
> (mis. thekebabfactory.biz.id) lalu ubah `UPDATE_JSON_URL` di
> `update/UpdateManager.kt`. Jangan pernah menaruh token GitHub di aplikasi.
