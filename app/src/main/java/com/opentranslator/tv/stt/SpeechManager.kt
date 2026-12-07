package com.opentranslator.tv.stt

import android.content.Context

/**
 * واجهة موحدة للتعرف على الكلام.
 * الأوفلاين: اربط مكتبة Vosk أو Sherpa-ONNX هنا (ضع الموديل في assets/model-vosk).
 * الأونلاين: اربط أي API تحبه. الواجهة ثابتة حتى لا يتأثر باقي البرنامج.
 */
interface SpeechListener {
    fun onPartial(text: String)
    fun onFinal(text: String)
    fun onError(msg: String)
}

class SpeechManager(private val context: Context) {

    var offlineOnly: Boolean = false
    private var listener: SpeechListener? = null

    fun setListener(l: SpeechListener) { listener = l }

    /** مثال ربط Vosk — فعّل السطرين بعد إضافة الاعتماد */
    fun startOffline() {
        // val model = Model("model-vosk") // من assets
        // val rec = Recognizer(model, 16000f)
        // ابدأ تمرير بايتات الصوت من AudioCapture إلى rec.acceptWaveForm(...)
        listener?.onPartial("وضع الأوفلاين جاهز — اربط موديل Vosk من assets")
    }

    fun onAudioChunk(pcm16k: ShortArray) {
        // مرر المصفوفة لمحرك STT الحقيقي ثم نادِ onPartial/onFinal
    }

    fun stop() { /* أوقف المحرك */ }
}
