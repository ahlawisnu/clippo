package com.ahlawisnu.clippo

import android.app.Application
import android.content.Intent
import android.os.Build
import com.ahlawisnu.clippo.service.ClipboardMonitorService
import com.ahlawisnu.clippo.shizuku.ShizukuHelper

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val i = Intent(this, ClipboardMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i)
        else startService(i)
        if (ShizukuHelper.isAvailable()) ShizukuHelper.requestPermission()
    }
}