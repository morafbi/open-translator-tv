package com.opentranslator.tv.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.opentranslator.tv.audio.AudioCapture
import com.opentranslator.tv.stt.SpeechListener
import com.opentranslator.tv.stt.SpeechManager
import com.opentranslator.tv.stt.VoskBinder
import com.opentranslator.tv.subtitle.MoraSubtitleSource
import com.opentranslator.tv.subtitle.MyServerSubtitleSource
import com.opentranslator.tv.subtitle.SrtEntry
import com.opentranslator.tv.subtitle.SrtParser
import com.opentranslator.tv.subtitle.SubtitleOverlay
import com.opentranslator.tv.translate.EngineMode
import com.opentranslator.tv.translate.TranslateEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * الخدمة الأمامية — الربط الكامل:
 * MediaProjection ← AudioPlaybackCapture ← AudioRecord ← Vosk (نص) ← TranslateEngine (ترجمة) ← Overlay
 * + Mora: لو اختار المستخدم ملف SRT يُعرض مع مزامنة تلقائية، ويُترجم سطرًا سطرًا.
 */
class TranslatorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val tag = "TranslatorService"

    private lateinit var speech: SpeechManager
    private lateinit var vosk: VoskBinder
    private lateinit var overlay: SubtitleOverlay
    private var engine = TranslateEngine()

    private var projection: MediaProjection? = null
    private var record: AudioRecord? = null
    private var captureThread: Thread? = null

    private var srtEntries: List<SrtEntry> = emptyList()
    private var srtOffset: Long = 0L
    private var playStartMs: Long = 0L
    private val heard = mutableListOf<Pair<Long, String>>()

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(tag, "projection stopped by user")
            stopCapture()
        }
    }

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

            override fun onError(msg: String) {
                overlay.setText(msg)
            }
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
                if (legacy.exists()) vosk.init(legacy) else speech.startOffline()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra("mode")?.let {
            engine.mode = runCatching { EngineMode.valueOf(it) }.getOrDefault(EngineMode.OFFLINE_FIRST)
        }
        intent?.getStringExtra("src")?.let { engine.sourceLang = it }
        intent?.getStringExtra("dst")?.let { engine.targetLang = it }
        intent?.getStringExtra("libre")?.let { if (it.isNotBlank()) engine.libreUrl = it }

        // 1) ربط الصوت: نستقبل نتيجة MediaProjection من الواجهة
        val code = intent?.getIntExtra("proj_code", Int.MIN_VALUE) ?: Int.MIN_VALUE
        @Suppress("DEPRECATION")
        val data: Intent? = intent?.getParcelableExtra("proj_data")
        if (code != Int.MIN_VALUE && data != null) {
            startCapture(code, data)
        }

        // 2) ربط ملف Mora (SRT)
        intent?.getStringExtra("mora_file")?.let { file ->
            scope.launch {
                // الأول سيرفرك الخاص بأحدث نسخة، ولو مش متاح يرجع لمصدر Mora
                val f = MyServerSubtitleSource.downloadFresh(applicationContext, cacheDir, file)
                    ?: MoraSubtitleSource.getSrt(cacheDir, file)
                if (f != null) {
                    srtEntries = SrtParser.parse(f.readText())
                    playStartMs = System.currentTimeMillis()
                    heard.clear()
                    overlay.setText("تم تحميل ملف الترجمة — يعمل أوفلاين (${srtEntries.size} سطر)")
                } else {
                    overlay.setText("تعذّرت قراءة هذا الملف: تحقق من النت مرة واحدة ثم حاول مجددًا")
                }
            }
        }
        return START_STICKY
    }

    /** ينشئ MediaProjection + AudioRecord ويبدأ حلقة القراءة وتمرير الصوت إلى Vosk. */
    private fun startCapture(resultCode: Int, data: Intent) {
        stopCapture()
        try {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val proj = mpm.getMediaProjection(resultCode, data)
            if (proj == null) {
                overlay.setText("تعذّر بدء التقاط الصوت: أعد منح صلاحية التقاط الشاشة")
                return
            }
            projection = proj
            proj.registerCallback(projectionCallback, null)

            val rec = AudioCapture.createRecord(proj, this)
            if (rec == null) {
                overlay.setText("تعذّر فتح مسار الصوت — تأكد من إذن الميكروفون")
                return
            }
            record = rec
            rec.startRecording()

            captureThread = Thread({
                val buf = ShortArray(2048)
                while (!Thread.currentThread().isInterrupted) {
                    val n = try { rec.read(buf, 0, buf.size) } catch (t: Throwable) { -1 }
                    if (n > 0) {
                        vosk.acceptWaveForm(if (n == buf.size) buf.copyOf() else buf.copyOf(n))
                    } else if (n < 0) {
                        break
                    }
                }
            }, "audio-capture").also { it.start() }

            Log.i(tag, "capture started (${AudioCapture.SAMPLE_RATE} Hz mono)")
        } catch (t: Throwable) {
            Log.e(tag, "startCapture", t)
            overlay.setText("خطأ في التقاط الصوت: ${t.message}")
        }
    }

    private fun stopCapture() {
        try { captureThread?.interrupt() } catch (_: Throwable) {}
        captureThread = null
        try { record?.stop() } catch (_: Throwable) {}
        try { record?.release() } catch (_: Throwable) {}
        record = null
        try { projection?.unregisterCallback(projectionCallback) } catch (_: Throwable) {}
        try { projection?.stop() } catch (_: Throwable) {}
        projection = null
    }

    /** تُستدعى من الـ Activity لو أرادت تمرير chunk جاهز (اختياري). */
    fun onAudio(pcm: ShortArray) {
        vosk.acceptWaveForm(pcm)
    }

    private fun currentSrtLine(): String? {
        if (srtEntries.isEmpty()) return null
        val pos = System.currentTimeMillis() - playStartMs
        return SrtParser.at(srtEntries, pos, srtOffset)?.text
    }

    private fun autoSync() {
        if (srtEntries.isEmpty() || heard.size < 5) return
        if (heard.size % 20 == 0) {
            srtOffset = SrtParser.estimateOffset(srtEntries, heard)
        }
    }

    private fun startFg() {
        val id = "translator"
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(
                    NotificationChannel(id, "الترجمة", NotificationManager.IMPORTANCE_LOW),
                )
        }
        val n = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, id)
                .setContentTitle("الترجمة المباشرة شغالة")
                .setContentText("Open Translator TV — الترجمة مستمرة")
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification()
        }
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                1,
                n,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            startForeground(1, n)
        }
    }

    override fun onDestroy() {
        stopCapture()
        scope.cancel()
        try { vosk.stop() } catch (_: Throwable) {}
        try { speech.stop() } catch (_: Throwable) {}
        try { overlay.hide() } catch (_: Throwable) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
