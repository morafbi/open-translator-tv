package com.opentranslator.tv.subtitle

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/** نافذة ترجمة عائمة فوق الفيديو + دعم توقيت SRT بسيط. */
class SubtitleOverlay(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var view: TextView? = null

    fun show() {
        if (view != null) return
        val tv = TextView(context).apply {
            textSize = 22f
            setPadding(24, 16, 24, 16)
            gravity = Gravity.CENTER
        }
        val type = if (Build.VERSION.SDK_INT >= 26)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM }
        wm.addView(tv, p)
        view = tv
    }

    fun setText(t: String) { view?.text = t }
    fun hide() { view?.let { wm.removeView(it); view = null } }
}
