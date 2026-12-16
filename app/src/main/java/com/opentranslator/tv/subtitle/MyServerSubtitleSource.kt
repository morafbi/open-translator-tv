package com.opentranslator.tv.subtitle

import android.content.Context
import android.util.Base64
import com.opentranslator.tv.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * مصدر ملفات الترجمة من سيرفرك الخاص (المحمي بيوزر وباسورد):
 *  Base: https://srt-translation-server.onrender.com
 *
 *  - بحث:    GET /api/search?q=<اسم الفيلم>
 *  - الكل:   GET /api/files
 *  - تنزيل:  GET /api/files/<اسم الملف>
 *
 * اليوزر والباسورد بيتحفظوا على الجهاز في Prefs (من صفحة الإعدادات)،
 * أبدًا ما تحطهمش صلبين في الكود لأن ريبو المشروع Public.
 * ملحوظة: خطة Render المجانية بتنام بعد الخمول، فأول طلب ممكن ياخد
 * لحد ~50 ثانية على ما السيرفر يصحى — عشان كده التايم أوت هنا 90 ثانية.
 */
object MyServerSubtitleSource {

    const val DEFAULT_BASE_URL = "https://srt-translation-server.onrender.com"

    data class SubtitleFile(val name: String, val size: Long = 0, val updatedAt: String = "")

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    fun baseUrl(ctx: Context): String =
        Prefs.sp(ctx).getString(Prefs.K_SERVER_URL, DEFAULT_BASE_URL)
            ?.trimEnd('/') ?: DEFAULT_BASE_URL

    /** هيدر Basic Auth من بيانات الجهاز، أو null لو لسه متسجّلتش. */
    private fun authHeader(ctx: Context): String? {
        val user = Prefs.sp(ctx).getString(Prefs.K_SERVER_USER, "") ?: ""
        val pass = Prefs.sp(ctx).getString(Prefs.K_SERVER_PASS, "") ?: ""
        if (user.isBlank()) return null
        val token = Base64.encodeToString("$user:$pass".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return "Basic $token"
    }

    private fun newRequest(ctx: Context, url: String): Request {
        val b = Request.Builder().url(url).get()
        authHeader(ctx)?.let { b.header("Authorization", it) }
        return b.build()
    }

    private fun parseFiles(json: String): List<SubtitleFile> {
        // السيرفر بيرجع: [{"name":"x.srt","size":123,"updatedAt":"..."}]
        val objRe = Regex("""\{[^{}]*\}""")
        val nameRe = Regex(""""name"\s*:\s*"([^"]+)"""")
        val sizeRe = Regex(""""size"\s*:\s*(\d+)""")
        val updRe = Regex(""""updatedAt"\s*:\s*"([^"]*)"""")
        return objRe.findAll(json).mapNotNull { m ->
            val chunk = m.value
            val name = nameRe.find(chunk)?.groupValues?.get(1) ?: return@mapNotNull null
            SubtitleFile(
                name = name,
                size = sizeRe.find(chunk)?.groupValues?.get(1)?.toLongOrNull() ?: 0,
                updatedAt = updRe.find(chunk)?.groupValues?.get(1) ?: ""
            )
        }.toList()
    }

    private fun fetchList(ctx: Context, url: String): List<SubtitleFile>? {
        return try {
            http.newCall(newRequest(ctx, url)).execute().use { res ->
                if (!res.isSuccessful) null else parseFiles(res.body!!.string())
            }
        } catch (_: Exception) { null }
    }

    /** كل ملفات الترجمة اللي على السيرفر. بيرجع null لو حصل فشل اتصال. */
    suspend fun listFiles(ctx: Context): List<SubtitleFile> = withContext(Dispatchers.IO) {
        fetchList(ctx, baseUrl(ctx) + "/api/files") ?: emptyList()
    }

    /**
     * بحث في سيرفرك باسم الفيلم (أو كلمة جوّه الترجمة).
     * بيجرب مرة، ولو فشل (السيرفر نايم في الخطة المجانية) بيستنى ويعيد المحاولة مرة.
     */
    suspend fun search(ctx: Context, query: String): List<SubtitleFile> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val url = baseUrl(ctx) + "/api/search?q=" + q
        var result = fetchList(ctx, url)
        if (result == null) {
            delay(4000)
            result = fetchList(ctx, url)
        }
        result ?: emptyList()
    }

    /** هل السيرفر شغال وبيرد؟ (من غير احتياج بيانات دخول) */
    suspend fun health(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            http.newCall(Request.Builder().url(baseUrl(ctx) + "/api/health").get().build())
                .execute().use { it.isSuccessful }
        } catch (_: Exception) { false }
    }

    /**
     * ينزّل ملف SRT من سيرفرك ويحفظه في كاش التطبيق.
     * افتراضيًا لو الملف موجود في الكاش بيرجعه فورًا (أوفلاين)،
     * ولو forceRefresh=true بيمسح القديم وينزّل أحدث نسخة من السيرفر
     * (دي اللي تتوافق مع قاعدة: أي اسم جديد على السيرفر هو المعتمد).
     */
    suspend fun download(
        ctx: Context,
        cacheDir: File,
        fileName: String,
        forceRefresh: Boolean = false
    ): File? = withContext(Dispatchers.IO) {
        val safeName = File(fileName).name
        if (safeName.isBlank()) return@withContext null
        val out = File(cacheDir, "myserver_$safeName")
        if (!forceRefresh && out.exists() && out.length() > 0) return@withContext out
        try {
            val encoded = URLEncoder.encode(safeName, "UTF-8").replace("+", "%20")
            val url = baseUrl(ctx) + "/api/files/" + encoded
            http.newCall(newRequest(ctx, url)).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                out.outputStream().use { o -> res.body!!.byteStream().copyTo(o) }
            }
            if (out.length() > 0) out else { out.delete(); null }
        } catch (_: Exception) {
            if (out.exists() && out.length() == 0L) out.delete()
            null
        }
    }

    /** تنزيل أحدث نسخة دايمًا (يمسح نسخة الكاش القديمة). */
    suspend fun downloadFresh(ctx: Context, cacheDir: File, fileName: String): File? =
        download(ctx, cacheDir, fileName, forceRefresh = true)
}
