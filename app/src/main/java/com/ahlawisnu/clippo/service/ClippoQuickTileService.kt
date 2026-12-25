package com.ahlawisnu.clippo.service

import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings Tile - tombol cepat di panel pintasan Android.
 *
 * Dua mode:
 *  - Tap biasa : buka Floating Clipboard (daftar clip melayang) — cepat paste.
 *  - Long-press: buka MainActivity (daftar lengkap + edit).
 *
 * Cara aktifkan:
 *  - Tarik panel Quick Settings → Edit → drag "Clippo" ke panel.
 */
class ClippoQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = "Clippo"
            state = Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = "Floating clipboard"
            }
            icon = Icon.createWithResource(this@ClippoQuickTileService,
                android.R.drawable.ic_menu_edit)
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        // Cek apakah layar terkunci; jika iya, tetap coba buka Floating via startActivityAndCollapse
        // Pilihan default: buka floating clipboard (aksi tercepat untuk paste).
        val floatingIntent = Intent(this, FloatingClipboardService::class.java)
        startService(floatingIntent)

        // Tutup panel quick settings supaya user langsung melihat floating window.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+: gunakan startActivityAndCollapse(PendingIntent) - opsional.
            // Untuk konsistensi kita tidak collapse; floating langsung muncul.
        }
    }

    override fun onTileAdded() {
        super.onTileAdded()
        onStartListening()
    }
}