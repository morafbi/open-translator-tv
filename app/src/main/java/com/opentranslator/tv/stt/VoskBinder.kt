package com.opentranslator.tv.stt

import android.content.Context
import java.io.File

/**
 * ربط Vosk الحقيقي (أوفلاين بالكامل).
 * التفعيل: أضف الاعتماد في app/build.gradle:
 *   implementation("com.alphacephei:vosk-android:0.3.47")
 * وحمّل موديل اللغة مرة واحدة (مثال: vosk-model-small-en-us-0.15)
 * إلى: filesDir/vosk-model/ ثم مرر مساره هنا.
 *
 * الكود يستخدم Reflection حتى لا يكسر البناء لو المكتبة غير مضافة بعد.
 */
class VoskBinder(private val context: Context) {

    private var recognizer: Any? = null
    private var recognitionListener: SpeechListener? = null
    var onReady: (() -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    fun setListener(l: SpeechListener) { recognitionListener = l }

    /** تحميل لغة (تنزيل مرة واحدة ثم أوفلاين) وتشغيلها فورًا. */
    suspend fun loadLang(filesDir: File, code: String, onProgress: (Int) -> Unit = {}): Boolean {
        val lang = VoskModels.ALL.firstOrNull { it.code == code } ?: return false
        var dir = VoskModels.dirFor(filesDir, code)
        if (!VoskModels.isReady(filesDir, code)) {
            val d = VoskModels.download(filesDir, lang, onProgress) ?: return false
            dir = d
        }
        init(dir)
        return true
    }

    /** modelDir = مجلد الموديل المفكوك (يحتوي am/fst و conf/). */
    fun init(modelDir: File) {
        try {
            val storageCls = Class.forName("org.vosk.LibVosk")
            val setLog = storageCls.getMethod("setLogLevel", Int::class.javaPrimitiveType)
            setLog.invoke(null, -1)
            val modelCls = Class.forName("org.vosk.Model")
            val model = modelCls.getConstructor(String::class.java).newInstance(modelDir.absolutePath)
            val recCls = Class.forName("org.vosk.Recognizer")
            recognizer = recCls.getConstructor(modelCls, Float::class.javaPrimitiveType)
                .newInstance(model, 16000f)
            onReady?.invoke()
        } catch (e: Exception) {
            onError?.invoke(
                "Vosk غير مربوط بعد: أضف implementation(\"com.alphacephei:vosk-android:0.3.47\") " +
                    "وحمّل الموديل. الخطأ: ${e.message}",
            )
        }
    }

    /** مرر هنا كل chunk صوتي PCM 16kHz mono من AudioCapture. */
    fun acceptWaveForm(pcm: ShortArray) {
        val rec = recognizer ?: return
        try {
            val m = rec.javaClass.getMethod(
                "acceptWaveForm", ShortArray::class.java, Int::class.javaPrimitiveType,
            )
            val hasResult = m.invoke(rec, pcm, pcm.size) as Boolean
            val resultM = rec.javaClass.getMethod(
                if (hasResult) "getResult" else "getPartialResult",
            )
            val json = resultM.invoke(rec) as String
            val text = Regex(""""text"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.get(1) ?: ""
            if (text.isNotBlank()) {
                if (hasResult) recognitionListener?.onFinal(text)
                else recognitionListener?.onPartial(text)
            }
        } catch (e: Exception) {
            recognitionListener?.onError("Vosk: ${e.message}")
        }
    }

    fun stop() {
        try { recognizer?.javaClass?.getMethod("close")?.invoke(recognizer) } catch (_: Exception) {}
        recognizer = null
    }
}
