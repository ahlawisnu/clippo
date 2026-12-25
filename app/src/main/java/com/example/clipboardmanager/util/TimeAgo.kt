package com.example.clipboardmanager.util

import java.util.concurrent.TimeUnit

fun timeAgo(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val diff = now - timestamp
    val sec = TimeUnit.MILLISECONDS.toSeconds(diff)
    val min = TimeUnit.MILLISECONDS.toMinutes(diff)
    val hr = TimeUnit.MILLISECONDS.toHours(diff)
    val day = TimeUnit.MILLISECONDS.toDays(diff)
    return when {
        sec < 5 -> "baru saja"
        sec < 60 -> "$sec detik lalu"
        min < 60 -> "$min menit lalu"
        hr < 24 -> "$hr jam lalu"
        day < 7 -> "$day hari lalu"
        day < 30 -> "${day / 7} minggu lalu"
        day < 365 -> "${day / 30} bulan lalu"
        else -> "${day / 365} tahun lalu"
    }
}