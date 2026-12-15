package com.opentranslator.tv.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.util.Log

/**
 * التقاط صوت النظام على أندرويد 10+ (رسيفر أندرويد 14).
 * يجمع AudioPlaybackCaptureConfiguration مع MediaProjection ويبني AudioRecord جاهزًا للقراءة.
 */
object AudioCapture {
    private const val TAG = "AudioCapture"

    const val SAMPLE_RATE = 16000
    const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
    const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

    fun minBufferSize(): Int =
        AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
            .let { if (it <= 0) 8192 else it }

    /**
     * ينشئ AudioRecord يلتقط صوت التشغيل (الفيديو/القناة) عبر MediaProjection.
     * يرجع null لو الصلاحية مرفوضة أو الجهاز لا يدعم الالتقاط.
     */
    fun createRecord(projection: MediaProjection, context: Context): AudioRecord? {
        return try {
            val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()

            val format = AudioFormat.Builder()
                .setEncoding(ENCODING)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(CHANNEL)
                .build()

            val rec = AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBufferSize() * 2)
                .setAudioPlaybackCaptureConfig(config)
                .build()

            if (rec.state == AudioRecord.STATE_INITIALIZED) rec else {
                Log.w(TAG, "AudioRecord not initialized (state=${rec.state})")
                runCatching { rec.release() }
                null
            }
        } catch (t: Throwable) {
            Log.e(TAG, "createRecord", t)
            null
        }
    }

    fun note(c: Context): String =
        "امنح إذن التقاط الصوت من إشعار النظام أول مرة، ثم يعمل تلقائيًا."
}
