package com.opentranslator.tv.translate

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class EngineMode { OFFLINE_FIRST, ONLINE_FIRST, OFFLINE_ONLY, ONLINE_ONLY }

/**
 * محرك ترجمة مزدوج أصلي:
 * - أوفلاين: ML Kit (يحمل حزمة اللغة مرة واحدة)
 * - أونلاين: LibreTranslate (سيرفرك الخاص أو العام) ثم MyMemory كاحتياطي مجاني
 */
class TranslateEngine(
    var sourceLang: String = "en",
    var targetLang: String = "ar",
    var mode: EngineMode = EngineMode.OFFLINE_FIRST,
    var libreUrl: String = "https://libretranslate.com/translate",
) {
    private val http = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS).build()

    private fun mlkitCode(code: String) = when (code) {
        "ar" -> TranslateLanguage.ARABIC
        "en" -> TranslateLanguage.ENGLISH
        "fr" -> TranslateLanguage.FRENCH
        "de" -> TranslateLanguage.GERMAN
        "es" -> TranslateLanguage.SPANISH
        "tr" -> TranslateLanguage.TURKISH
        else -> TranslateLanguage.ENGLISH
    }

    suspend fun translate(text: String): String {
        if (text.isBlank()) return text
        val offlineFirst = mode == EngineMode.OFFLINE_FIRST || mode == EngineMode.OFFLINE_ONLY
        val onlineFirst = mode == EngineMode.ONLINE_FIRST || mode == EngineMode.ONLINE_ONLY
        if (offlineFirst) {
            val off: String? = tryOffline(text)
            if (off != null) return off
            if (mode == EngineMode.OFFLINE_ONLY) return text
            return tryOnline(text)
        }
        if (onlineFirst) {
            if (mode == EngineMode.ONLINE_ONLY) return tryOnline(text)
            val off: String? = tryOffline(text)
            if (off != null) return off
        }
        val off: String? = tryOffline(text)
        if (off != null) return off
        return tryOnline(text)
    }

    private suspend fun tryOffline(text: String): String? = withContext(Dispatchers.IO) {
        var translator: com.google.mlkit.nl.translate.Translator? = null
        try {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(mlkitCode(sourceLang))
                .setTargetLanguage(mlkitCode(targetLang))
                .build()
            translator = Translation.getClient(options)
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
            translator.translate(text).await() ?: text
        } catch (_: Exception) { null }
        finally { try { translator?.close() } catch (_: Exception) {} }
    }

    private suspend fun tryOnline(text: String): String = withContext(Dispatchers.IO) {
        // 1) LibreTranslate
        try {
            val body = FormBody.Builder()
                .add("q", text).add("source", sourceLang).add("target", targetLang).build()
            val res = http.newCall(Request.Builder().url(libreUrl).post(body).build()).execute()
            res.use {
                if (it.isSuccessful) {
                    val t = JSONObject(it.body!!.string()).optString("translatedText")
                    if (t.isNotBlank()) return@withContext t
                }
            }
        } catch (_: Exception) {}
        // 2) MyMemory احتياطي مجاني
        try {
            val url = "https://api.mymemory.translated.net/get?q=${java.net.URLEncoder.encode(text, "UTF-8")}&langpair=$sourceLang|$targetLang"
            val res = http.newCall(Request.Builder().url(url).get().build()).execute()
            res.use {
                if (it.isSuccessful) {
                    val t = JSONObject(it.body!!.string())
                        .optJSONObject("responseData")?.optString("translatedText")
                    if (!t.isNullOrBlank()) return@withContext t
                }
            }
        } catch (_: Exception) {}
        text
    }
}
