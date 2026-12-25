# Clippo — Clipboard Manager

Aplikasi Android clipboard manager yang mendukung **Shizuku** dan **Accessibility Service** untuk menangkap clipboard dari semua aplikasi, dengan UI **Material Design 3 (Jetpack Compose)**.

## ✨ Fitur

- 📋 **Auto-capture** clipboard dari semua aplikasi (Accessibility Service + Monitor Service)
- 🪟 **Floating clipboard panel** — daftar clipboard melayang, tap untuk paste langsung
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

## 🔧 Izin yang dibutuhkan

| Izin | Kegunaan |
|---|---|
| Accessibility Service | Deteksi copy dari semua aplikasi |
| Display over other apps | Floating clipboard panel |
| Notification (Android 13+) | Foreground service |
| Shizuku (opsional) | Operasi system-level |

## 🚀 Build

```bash
git clone https://github.com/ahlawisnu/clippo.git
cd clippo
./gradlew assembleDebug
```

Buka di Android Studio → Sync Gradle → Run.

## 📁 Struktur

```
app/src/main/java/com/example/clipboardmanager/
├── App.kt
├── data/
│   ├── model/ClipboardItem.kt
│   ├── db/  (Room: AppDatabase, ClipboardDao, Converters)
│   └── repository/ClipboardRepository.kt
├── service/
│   ├── ClipboardAccessibilityService.kt   # deteksi copy dari app lain
│   ├── ClipboardMonitorService.kt         # fallback monitoring
│   ├── FloatingClipboardService.kt        # floating panel
│   └── SyncServerService.kt               # LAN sync server
├── shizuku/ShizukuHelper.kt
├── ui/
│   ├── MainActivity.kt
│   ├── ClipboardViewModel.kt
│   ├── ClipboardAdapter.kt
│   ├── MergeDialog.kt
│   └── theme/Theme.kt
└── util/
    ├── TimeAgo.kt
    ├── ClipboardHelper.kt
    └── SyncClient.kt
```

## 📄 Lisensi

MIT
