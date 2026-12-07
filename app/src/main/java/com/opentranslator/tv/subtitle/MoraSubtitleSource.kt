package com.opentranslator.tv.subtitle

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * مصدر ملفات الترجمة Mora من Archive.org.
 * الفكرة: فهرس الأفلام يتحمل مرة واحدة، وملف الـ SRT يتحمل عند أول طلب
 * ثم يتخزن في كاش التطبيق ويشتغل أوفلاين بعدها.
 *
 * Base: https://archive.org/download/mora.25r/
 * مثال: https://archive.org/download/mora.25r/1917.2019.1080p.bluray.mora.25r.srt
 */
object MoraSubtitleSource {
    const val BASE_URL = "https://archive.org/download/mora.25r/"
    const val INDEX_URL = "https://archive.org/download/mora.25r"

    private val http = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS).build()

    /** يجلب أسماء ملفات الـ SRT من صفحة الفهرس (تُستدعى مرة واحدة وتُحفظ). */
    suspend fun fetchIndex(): List<String> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(INDEX_URL).get().build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@withContext emptyList()
            val html = res.body!!.string()
            Regex("""href="([^"]*mora\.25r\.srt)"""")
                .findAll(html).map { it.groupValues[1] }.distinct().toList()
        }
    }

    /** يبحث في الفهرس باسم الفيلم (تجاهل الدقة/الصيغة). */
    fun search(index: List<String>, query: String): List<String> {
        val q = query.lowercase().replace('.', ' ').split(" ").filter { it.length > 2 }
        return index.filter { name ->
            val n = name.lowercase()
            q.all { it in n }
        }.take(50)
    }

    /** يحمل ملف SRT مع كاش أوفلاين: لو موجود محليا يرجعه فورا. */
    suspend fun getSrt(cacheDir: File, fileName: String): File? =
        withContext(Dispatchers.IO) {
            val out = File(cacheDir, "mora_$fileName")
            if (out.exists() && out.length() > 1024) return@withContext out
            try {
                val url = BASE_URL + fileName
                val req = Request.Builder().url(url).get().build()
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext null
                    out.outputStream().use { o -> res.body!!.byteStream().copyTo(o) }
                }
                if (out.length() > 1024) out else null
            } catch (_: Exception) { null }
        }
}
