package com.opentranslator.tv.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.opentranslator.tv.service.TranslatorService

/** واجهة TV بسيطة: اللغة + المحرك + تشغيل/إيقاف. تُبنى عليها واجهة Leanback كاملة لاحقا. */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        val title = TextView(this).apply {
            text = "AI Translator\nتفعيل مجاني — حمّل حزم اللغة مرة واحدة ثم يعمل أوفلاين"
            textSize = 24f
        }
        val srcSpin = Spinner(this)
        val dstSpin = Spinner(this)
        val modeSpin = Spinner(this)
        val langs = arrayOf("en", "ar", "fr", "de", "es", "tr")
        val modes = arrayOf("OFFLINE_FIRST", "ONLINE_FIRST", "OFFLINE_ONLY", "ONLINE_ONLY")
        srcSpin.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, langs)
        dstSpin.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, langs)
        modeSpin.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, modes)
        srcSpin.setSelection(0); dstSpin.setSelection(1); modeSpin.setSelection(0)

        val start = Button(this).apply { text = "تفعيل الترجمة" }
        val stop = Button(this).apply { text = "إيقاف الترجمة" }
        val overlayBtn = Button(this).apply { text = "السماح بالعرض فوق التطبيقات" }
        val browseBtn = Button(this).apply { text = "تصفح الأفلام والقنوات" }
        val langsBtn = Button(this).apply { text = "حزم اللغات (15 لغة)" }

        start.setOnClickListener {
            val i = Intent(this, TranslatorService::class.java).apply {
                putExtra("src", langs[srcSpin.selectedItemPosition])
                putExtra("dst", langs[dstSpin.selectedItemPosition])
                putExtra("mode", modes[modeSpin.selectedItemPosition])
            }
            startForegroundService(i)
        }
        stop.setOnClickListener { stopService(Intent(this, TranslatorService::class.java)) }
        overlayBtn.setOnClickListener {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
        browseBtn.setOnClickListener {
            startActivity(Intent(this, BrowseActivity::class.java))
        }
        langsBtn.setOnClickListener {
            startActivity(Intent(this, LangPacksActivity::class.java))
        }
        // لو مفتوحة من BrowseActivity مع ملف Mora جاهز، شغل الخدمة به فورا
        intent.getStringExtra("mora_file")?.let { moraFile ->
            val i = Intent(this, TranslatorService::class.java).apply {
                putExtra("src", "en"); putExtra("dst", "ar")
                putExtra("mode", "OFFLINE_FIRST")
                putExtra("mora_file", moraFile)
            }
            startForegroundService(i)
        }
        root.apply {
            addView(title); addView(srcSpin); addView(dstSpin); addView(modeSpin)
            addView(start); addView(stop); addView(overlayBtn); addView(browseBtn); addView(langsBtn)
        }
        setContentView(root)
    }
}
