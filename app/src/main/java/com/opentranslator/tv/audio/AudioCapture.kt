package com.opentranslator.tv.audio

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord

/**
 * التقاط صوت النظام على رسيفر أندرويد 14.
 * الطريقة المدعومة رسميا: AudioPlaybackCaptureConfiguration مع MediaProjection.
 * هذا الملف يجهز الإعدادات، ويربطها بخدمة TranslatorService التي تملك الـ projection token.
 */
object AudioCapture {
    const val SAMPLE_RATE = 16000
    const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
    const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

    fun minBufferSize(): Int =
        AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
            .coerceAtLeast(8192)

    fun note(c: Context): String =
        "امنح إذن التقاط الصوت من إشعار النظام أول مرة، ثم يعمل تلقائيا."
}
