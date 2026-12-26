# Clippo — Clipboard Manager

Aplikasi Android clipboard manager yang mendukung **Shizuku** dan **Accessibility Service** untuk menangkap clipboard dari semua aplikasi, dengan UI **Material Design 3 (Jetpack Compose)**.

**Package:** `com.ahlawisnu.clippo`

## ✨ Fitur

- 📋 **Auto-capture** clipboard dari semua aplikasi (Accessibility Service + Monitor Service dengan polling)
- ✏️ **Edit clipboard** — ubah konten clip kapan saja
- 🪟 **Floating clipboard panel** — daftar clipboard melayang, tap untuk paste langsung
- ⚡ **Quick Settings Tile** — tombol cepat di panel pintasan Android
- 🔗 **Merge multi clipboard** — gabungkan beberapa clip dengan separator pilihan
- 🗑️ **Hapus dengan gestur** & seleksi multiple
- 📌 **Pin** clipboard (tetap di atas list)
- 🔒 **Lock** clipboard (tidak bisa dihapus / tidak ikut sync)
- 📡 **Sync antar perangkat** dalam WiFi yang sama (HTTP LAN server + client)
- 🚫 **Anti-duplikat** clipboard
- 🔍 **Pencarian** & **filter** (pinned / locked)
- 🕐 **Time ago** (bukan jam)
- 🎨 **Material Design 3** dengan Jetpack Compose
- ⚡ **Shizuku support** untuk operasi system-level

## 📦 Download

Lihat [Releases](https://github.com/ahlawisnu/clippo/releases) untuk APK siap pakai.

## 🔧 Izin yang dibutuhkan

| Izin | Kegunaan |
|---|---|
| Accessibility Service | Deteksi copy dari semua aplikasi |
| Display over other apps | Floating clipboard panel |
| Notification (Android 13+) | Foreground service |
| Shizuku (opsional) | Operasi system-level |
| Quick Settings Tile | Aktifkan dari Edit panel Quick Settings → drag **Clippo** |

## 🚀 Build

```bash
git clone https://github.com/ahlawisnu/clippo.git
cd clippo
./gradlew assembleDebug      # debug build
./gradlew assembleRelease    # release build (butuh keystore.properties)
```

### Release signing

Buat file `keystore.properties` di root project (jangan di-commit):

```properties
storeFile=../clippo-release.jks
storePassword=yourpassword
keyAlias=clippo
keyPassword=yourpassword
```

Jika file tidak ada, release build otomatis memakai debug signing (APK tetap bisa di-install).

## 📁 Struktur

```
app/src/main/java/com/ahlawisnu/clippo/
├── App.kt
├── data/
│   ├── model/ClipboardItem.kt
│   ├── db/  (Room: AppDatabase, ClipboardDao, Converters)
│   └── repository/ClipboardRepository.kt
├── service/
│   ├── ClipboardAccessibilityService.kt   # deteksi copy dari app lain
│   ├── ClipboardMonitorService.kt         # fallback monitoring + polling
│   ├── FloatingClipboardService.kt        # floating panel
│   ├── SyncServerService.kt               # LAN sync server
│   └── ClippoQuickTileService.kt          # Quick Settings Tile
├── shizuku/ShizukuHelper.kt
├── ui/
│   ├── MainActivity.kt
│   ├── ClipboardViewModel.kt
│   ├── ClipboardAdapter.kt
│   ├── MergeDialog.kt
│   ├── EditDialog.kt
│   └── theme/Theme.kt
└── util/
    ├── TimeAgo.kt
    ├── ClipboardHelper.kt
    └── SyncClient.kt
```

## 📝 Changelog

### v1.6.0
- 🐛 **Fix tombol Lock** — sebelumnya tombol Lock=Copy (hanya bisa unlock setelah lock). Sekarang dipisah: tombol Copy + tombol Lock terpisah yang selalu bisa di-toggle
- 🔊 **Suara notifikasi** saat konten benar-benar tersimpan (ToneGenerator + vibrate)
- ⌨️ **Fix deteksi keyboard** — gabungan IME window + field focus editable; cek di semua event window-related & polling
- 📥 **Fix clipboard capture real-time** — polling dipercepat 400ms, cek clipboard di semua event (TYPE_VIEW_FOCUSED ditambah, TYPE_WINDOW_CONTENT_CHANGED dipertahankan)

### v1.5.0
- 🐛 **Fix tombol Tempel** — capture focused field SEBELUM panel dibuka, jadi paste benar-benar masuk ke kolom target
- 🐛 **Fix floating panel tidak real-time** — panel sekarang `collectAsState` langsung dari DAO, item baru muncul seketika
- 🔄 Prevent feedback loop: copy dari panel tidak lagi menambah duplikat di DB
- 📭 Empty state "Belum ada clipboard" saat list kosong

### v1.4.0
- 🐛 **Fix clipboard real-time detection** — polling internal di Accessibility Service (tiap 700ms), tidak lagi bergantung pada event copy
- ⚡ Kini konten yang disalin langsung tersimpan tanpa perlu buka/tutup aplikasi Clippo
- 🔄 Dedup tetap aktif (anti-duplikat) — berdasarkan konten

### v1.3.0
- 🎈 **Floating bubble** — balon chat mengambang yang bisa di-drag ke tepi layar
- ⌨️ **Auto-show saat keyboard muncul** — deteksi IME via Accessibility Service
- 📋 **Tombol Tempel** — set clipboard + `ACTION_PASTE` ke kolom yang fokus
- 📄 **Tombol Salin** — copy konten ke clipboard saja
- 🖱️ Tap bubble → buka panel, long-press bubble → tutup

### v1.2.0
- 🗑️ **Tombol hapus** di setiap kartu clipboard
- ✅ **Seleksi manual multi-clip** untuk hapus massal (long-press → pilih → tombol Hapus)
- 🔘 **Pilih Semua** saat mode seleksi (hanya clip unlocked yang bisa dipilih)
- 🌟 **Highlight clip terbaru** — warna + border + label "TERBARU"
- ⚠️ Dialog konfirmasi hapus (single & bulk)

### v1.1.0
- 🐛 **Fix clipboard detection** — perbaikan pada Accessibility Service (event detection lebih robust, debounce, deteksi tombol copy via contentDescription) dan Monitor Service (polling 600ms sebagai fallback)
- ✨ **Edit clipboard** — dialog untuk mengubah konten clip yang sudah tersimpan
- ⚡ **Quick Settings Tile** — tombol cepat Clippo di panel pintasan Android
- 📦 **Release build** — R8 minify + resource shrinking (APK 1.7 MB), signing config, versi 1.1.0

### v1.0.0
- Rilis awal: auto-capture, floating panel, merge, pin/lock, sync WiFi, anti-duplikat, pencarian, filter, time ago

## 📄 Lisensi

MIT