package com.opentranslator.tv.epg

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class Program(val channel: String, val start: String, val title: String)

object EpgManager {
    // مصادر XMLTV عامة — استبدلها بمصادرك الخاصة
    val DEFAULT_EPG_URLS = listOf(
        "https://iptv-epg.org/files/guide.xml",
    )
    private val http = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS).build()

    suspend fun fetchNow(url: String, channelId: String): Program? =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder().url(url).get().build()
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext null
                    // تبسيط: ابحث عن أول programme يخص القناة (تحليل كامل يُضاف لاحقا)
                    val xml = res.body!!.string()
                    val i = xml.indexOf(channelId)
                    if (i < 0) return@withContext null
                    val t = xml.indexOf("<title", i)
                    val tEnd = xml.indexOf("</title>", t)
                    val title = if (t > 0 && tEnd > t)
                        xml.substring(xml.indexOf(">", t) + 1, tEnd).trim() else channelId
                    Program(channelId, "now", title)
                }
            } catch (_: Exception) { null }
        }
}
