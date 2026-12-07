package com.opentranslator.tv.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.opentranslator.tv.stt.SpeechListener
import com.opentranslator.tv.stt.SpeechManager
import com.opentranslator.tv.stt.VoskBinder
import com.opentranslator.tv.subtitle.MoraSubtitleSource
import com.opentranslator.tv.subtitle.SrtParser
import com.opentranslator.tv.subtitle.SrtEntry
import com.opentranslator.tv.subtitle.SubtitleOverlay
import com.opentranslator.tv.translate.EngineMode
import com.opentranslator.tv.translate.TranslateEngine
import kotlinx.coroutines.*
import java.io.File

/**
 * الخدمة الأمامية v2:
 * صوت ← Vosk (نص) ← ترجمة (ML Kit/أونلاين) ← Overlay
 * + مصدر Mora: لو اختار المستخدم ملف SRT، يُعرض مع مزامنة تلقائية (offset)
 *   ويُترجم سطرا سطرا، مع كاش أوفلاين كامل بعد أول تحميل.
 */
class TranslatorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var speech: SpeechManager
    private lateinit var vosk: VoskBinder
    private lateinit var overlay: SubtitleOverlay
    private var engine = TranslateEngine()

    private var srtEntries: List<SrtEntry> = emptyList()
    private var srtOffset: Long = 0L
    private var playStartMs: Long = 0L
    private val heard = mutableListOf<Pair<Long, String>>()

    override fun onCreate() {
        super.onCreate()
        startFg()
        overlay = SubtitleOverlay(this)
        overlay.show()
        playStartMs = System.currentTimeMillis()

        vosk = VoskBinder(this)
        speech = SpeechManager(this)

        val listener = object : SpeechListener {
            override fun onPartial(text: String) {
                overlay.setText(text)
                heard.add(System.currentTimeMillis() - playStartMs to text)
                autoSync()
            }
            override fun onFinal(text: String) {
                heard.add(System.currentTimeMillis() - playStartMs to text)
                autoSync()
                scope.launch {
                    val srtLine = currentSrtLine()
                    overlay.setText(engine.translate(srtLine ?: text))
                }
            }
            override fun onError(msg: String) { overlay.setText(msg) }
        }
        vosk.setListener(listener)
        speech.setListener(listener)

        // الإنجليزية الخفيفة تُحمّل أول مرة تلقائيًا ثم تعمل أوفلاين
        scope.launch {
            val ok = vosk.loadLang(filesDir, "en") { p ->
                overlay.setText("جارٍ تحميل موديل الإنجليزية أول مرة… $p%")
            }
            if (ok) overlay.setText("الترجمة المباشرة شغالة — أوفلاين")
            else {
                val legacy = File(filesDir, "vosk-model")
                if (legacy.exists()) vosk.init(legacy)
                else speech.startOffline()
            }
        }
    }

    /** تُمرر chunk الصوت من AudioCapture هنا (تُستدعى من الـ Activity بعد منح MediaProjection). */
    fun onAudio(pcm: ShortArray) { vosk.acceptWaveForm(pcm) }

    private fun currentSrtLine(): String? {
        if (srtEntries.isEmpty()) return null
        val pos = System.currentTimeMillis() - playStartMs
        return SrtParser.at(srtEntries, pos, srtOffset)?.text
    }

    private fun autoSync() {
        if (srtEntries.isEmpty() || heard.size < 5) return
        // يُعاد الحساب كل 20 سطر مسموع حتى لا يثقل الجهاز
        if (heard.size % 20 == 0) {
            srtOffset = SrtParser.estimateOffset(srtEntries, heard)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra("mode")?.let {
            engine.mode = runCatching { EngineMode.valueOf(it) }.getOrDefault(EngineMode.OFFLINE_FIRST)
        }
        intent?.getStringExtra("src")?.let { engine.sourceLang = it }
        intent?.getStringExtra("dst")?.let { engine.targetLang = it }
        intent?.getStringExtra("mora_file")?.let { file ->
            scope.launch {
                val f = MoraSubtitleSource.getSrt(cacheDir, file)
                if (f != null) {
                    srtEntries = SrtParser.parse(f.readText())
                    playStartMs = System.currentTimeMillis()
                    overlay.setText("تم تحميل ملف الترجمة — يعمل أوفلاين بعد الآن (${srtEntries.size} سطر)")
                } else overlay.setText("تعذّرت قراءة هذا الملف: تحقق من النت مرة واحدة ثم حاول مجددًا")
            }
        }
        return START_STICKY
    }

    private fun startFg() {
        val id = "translator"
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(
                    NotificationChannel(id, "الترجمة", NotificationManager.IMPORTANCE_LOW),
                )
        }
        val n = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(this, id)
                .setContentTitle("الترجمة المباشرة شغالة")
                .setContentText("AI Translator — الترجمة المباشرة مستمرة")
                .setSmallIcon(android.R.drawable.ic_menu_info_details).build()
        else Notification()
        startForeground(1, n)
    }

    override fun onDestroy() {
        scope.cancel(); vosk.stop(); speech.stop(); overlay.hide()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
