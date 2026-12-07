package com.opentranslator.tv.ui

import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.opentranslator.tv.stt.VoskModels
import kotlinx.coroutines.*

/**
 * شاشة حزم اللغات (15 لغة):
 * - الإنجليزية الخفيفة تُحمّل أول مرة تلقائيًا ثم تعمل أوفلاين.
 * - باقي اللغات متاحة للتحميل أونلاين عند الحاجة وتُحفظ على الجهاز.
 */
class LangPacksActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        val title = TextView(this).apply {
            text = "حزم اللغات (15 لغة)\nالإنجليزية أساسية أوفلاين — الباقي تحميل عند الحاجة"
            textSize = 20f
        }
        root.addView(title)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(box) }
        root.addView(scroll)
        setContentView(root)
        refresh(box)
    }

    private fun refresh(box: LinearLayout) {
        box.removeAllViews()
        for (lang in VoskModels.ALL) {
            val ready = VoskModels.isReady(filesDir, lang.code)
            val row = TextView(this).apply {
                text = "${if (ready) "✅" else "⬇"} ${lang.labelAr} — ${lang.sizeMb}MB" +
                    (if (lang.preload) " (أساسي)" else "")
                textSize = 17f
                setPadding(8, 16, 8, 16)
            }
            box.addView(row)
            if (!ready) {
                val btn = Button(this).apply { text = "تحميل ${lang.labelAr} (${lang.sizeMb}MB)" }
                btn.setOnClickListener {
                    btn.isEnabled = false
                    scope.launch {
                        val dir = VoskModels.download(filesDir, lang) { p ->
                            btn.text = "جارٍ التحميل… $p%"
                        }
                        val ok = dir != null
                        btn.text = if (ok) "تم — يعمل أوفلاين ✅" else "فشل التحميل — حاول مجددًا"
                        btn.isEnabled = !ok
                        refresh(box)
                    }
                }
                box.addView(btn)
            }
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
