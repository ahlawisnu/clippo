package com.example.clipboardmanager.util

import com.example.clipboardmanager.data.model.ClipboardItem
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Client untuk sync antar device di WiFi yang sama.
 * User memberi list IP peer (mis. 192.168.1.10:8765) lalu kita pull.
 */
object SyncClient {

    private val client = OkHttpClient()
    private val gson = Gson()

    suspend fun pull(ip: String, port: Int = 8765): List<ClipboardItem> =
        withContext(Dispatchers.IO) {
            val url = "http://$ip:$port/list"
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: return@use emptyList()
                val type = object : TypeToken<List<ClipboardItem>>() {}.type
                gson.fromJson<List<ClipboardItem>>(body, type)
            }
        }

    suspend fun push(ip: String, item: ClipboardItem, port: Int = 8765) =
        withContext(Dispatchers.IO) {
            val json = gson.toJson(item)
            val req = Request.Builder()
                .url("http://$ip:$port/push")
                .post(json.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().close()
        }
}