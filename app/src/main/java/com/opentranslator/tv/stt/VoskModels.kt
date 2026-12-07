package com.opentranslator.tv.stt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/** موديل لغة واحدة (STT أوفلاين). */
data class VoskLang(
    val code: String,      // كود اللغة: en, ar, fr ...
    val labelAr: String,   // الاسم بالعربي للواجهة
    val zipName: String,   // اسم ملف الـ ZIP على سيرفر Vosk
    val sizeMb: Int,       // الحجم التقريبي للتحميل
    val preload: Boolean = false, // يُحمّل أول مرة تلقائيًا
)

/**
 * كتالوج 15 لغة: الإنجليزي الخفيف يتحمل أول تشغيل (ثم أوفلاين)،
 * والباقي متاح للتحميل أونلاين عند الحاجة ويتخزن على الجهاز.
 */
object VoskModels {
    const val BASE = "https://alphacephei.com/vosk/models/"

    val ALL = listOf(
        VoskLang("en", "الإنجليزية (خفيف — أساسي)", "vosk-model-small-en-us-0.15.zip", 40, preload = true),
        VoskLang("ar", "العربية", "vosk-model-ar-mgb2-0.4.zip", 318),
        VoskLang("fr", "الفرنسية", "vosk-model-small-fr-0.22.zip", 41),
        VoskLang("de", "الألمانية", "vosk-model-small-de-0.15.zip", 45),
        VoskLang("es", "الإسبانية", "vosk-model-small-es-0.42.zip", 39),
        VoskLang("it", "الإيطالية", "vosk-model-small-it-0.22.zip", 48),
        VoskLang("pt", "البرتغالية", "vosk-model-small-pt-0.3.zip", 31),
        VoskLang("nl", "الهولندية", "vosk-model-small-nl-0.22.zip", 39),
        VoskLang("ru", "الروسية", "vosk-model-small-ru-0.22.zip", 45),
        VoskLang("tr", "التركية", "vosk-model-small-tr-0.3.zip", 35),
        VoskLang("cn", "الصينية", "vosk-model-small-cn-0.22.zip", 42),
        VoskLang("ja", "اليابانية", "vosk-model-small-ja-0.22.zip", 48),
        VoskLang("hi", "الهندية", "vosk-model-small-hi-0.22.zip", 42),
        VoskLang("ko", "الكورية", "vosk-model-small-ko-0.22.zip", 82),
        VoskLang("vn", "الفيتنامية", "vosk-model-small-vn-0.4.zip", 32),
    )

    private val http = OkHttpClient.Builder()
        .callTimeout(0, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS).build()

    fun dirFor(filesDir: File, code: String): File = File(filesDir, "vosk-model-$code")

    fun isReady(filesDir: File, code: String): Boolean {
        val d = dirFor(filesDir, code)
        return d.exists() && (d.listFiles()?.isNotEmpty() == true)
    }

    /** تحميل وفك ضغط الموديل مع تقرير تقدم (0..100). يُستكمل أوفلاين بعدها. */
    suspend fun download(
        filesDir: File,
        lang: VoskLang,
        onProgress: (Int) -> Unit = {},
    ): File? = withContext(Dispatchers.IO) {
        try {
            val tmp = File(filesDir, lang.zipName)
            if (!tmp.exists() || tmp.length() < 1_000_000) {
                val req = Request.Builder().url(BASE + lang.zipName).get().build()
                http.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext null
                    val total = res.body!!.contentLength()
                    res.body!!.byteStream().use { ins ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var done = 0L
                            while (true) {
                                val n = ins.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (total > 0) onProgress(((done * 100) / total).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }
            }
            // فك الضغط
            val outDir = File(filesDir, "tmp_${lang.code}")
            outDir.mkdirs()
            ZipInputStream(tmp.inputStream()).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    val f = File(outDir, e.name)
                    if (e.isDirectory) f.mkdirs()
                    else {
                        f.parentFile?.mkdirs()
                        f.outputStream().use { zin.copyTo(it) }
                    }
                    zin.closeEntry()
                }
            }
            // المجلد المفكوك غالبا مجلد واحد داخلي — انقله للمسار النهائي
            val target = dirFor(filesDir, lang.code)
            target.deleteRecursively()
            val inner = outDir.listFiles()?.firstOrNull { it.isDirectory } ?: outDir
            inner.copyRecursively(target, overwrite = true)
            outDir.deleteRecursively()
            tmp.delete()
            onProgress(100)
            target
        } catch (_: Exception) { null }
    }
}
