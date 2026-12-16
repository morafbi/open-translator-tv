package com.opentranslator.tv.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.opentranslator.tv.data.Prefs
import com.opentranslator.tv.stt.VoskModels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * الإعدادات — وكل ما يخص اللغات موجود هنا:
 *  1) لغة الصوت + لغة الترجمة
 *  2) محرك الترجمة (أوفلاين / أونلاين) + رابط LibreTranslate
 *  3) حزم اللغات (15 لغة): تحميل / حذف / حالة / المساحة المستخدمة
 *  4) صلاحية العرض فوق التطبيقات
 */
class SettingsActivity : FragmentActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var packsBox: LinearLayout
    private lateinit var storageLabel: TextView

    private val modes = arrayOf("OFFLINE_FIRST", "ONLINE_FIRST", "OFFLINE_ONLY", "ONLINE_ONLY")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 32)
        }

        val title = TextView(this).apply {
            text = "الإعدادات"
            textSize = 26f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 24)
        }
        root.addView(title)

        // ---------- 1) اللغات ----------
        root.addView(section("اللغات"))
        val labels = VoskModels.ALL.map { "${it.labelAr} (${it.code})" }.toTypedArray()
        val codes = VoskModels.ALL.map { it.code }

        val srcSpin = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_item, labels)
            setSelection(codes.indexOf(Prefs.src(this@SettingsActivity)).coerceAtLeast(0))
        }
        val dstSpin = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_item, labels)
            setSelection(codes.indexOf(Prefs.dst(this@SettingsActivity)).coerceAtLeast(0))
        }
        root.addView(label("لغة الصوت (المصدر)"))
        root.addView(srcSpin)
        root.addView(label("لغة الترجمة (الهدف)"))
        root.addView(dstSpin)

        // ---------- 2) المحرك ----------
        root.addView(section("محرك الترجمة"))
        val modeSpin = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_item, modes)
            setSelection(modes.indexOf(Prefs.mode(this@SettingsActivity)).coerceAtLeast(0))
        }
        root.addView(label("الوضع"))
        root.addView(modeSpin)
        val libre = EditText(this).apply {
            setText(Prefs.libre(this@SettingsActivity))
            hint = Prefs.DEFAULT_LIBRE
            setSingleLine(false)
        }
        root.addView(label("رابط LibreTranslate"))
        root.addView(libre)

        // ---------- سيرفر التراجم الخاص ----------
        root.addView(section("سيرفر التراجم الخاص"))
        val serverUrl = EditText(this).apply {
            setText(Prefs.serverUrl(this@SettingsActivity))
            hint = Prefs.DEFAULT_SERVER_URL
            setSingleLine(true)
        }
        root.addView(label("رابط السيرفر"))
        root.addView(serverUrl)
        val serverUser = EditText(this).apply {
            setText(Prefs.serverUser(this@SettingsActivity))
            hint = "يوزر السيرفر"
            setSingleLine(true)
        }
        root.addView(label("يوزر السيرفر"))
        root.addView(serverUser)
        val serverPass = EditText(this).apply {
            setText(Prefs.serverPass(this@SettingsActivity))
            hint = "باسورد السيرفر"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        root.addView(label("باسورد السيرفر"))
        root.addView(serverPass)

        val save = Button(this).apply { text = "حفظ" }
        save.setOnClickListener {
            Prefs.put(this, Prefs.K_SRC, codes[srcSpin.selectedItemPosition])
            Prefs.put(this, Prefs.K_DST, codes[dstSpin.selectedItemPosition])
            Prefs.put(this, Prefs.K_MODE, modes[modeSpin.selectedItemPosition])
            Prefs.put(this, Prefs.K_LIBRE, libre.text.toString().trim().ifEmpty { Prefs.DEFAULT_LIBRE })
            Prefs.put(this, Prefs.K_SERVER_URL, serverUrl.text.toString().trim().ifEmpty { Prefs.DEFAULT_SERVER_URL })
            Prefs.put(this, Prefs.K_SERVER_USER, serverUser.text.toString().trim())
            Prefs.put(this, Prefs.K_SERVER_PASS, serverPass.text.toString().trim())
            Toast.makeText(this, "تم الحفظ", Toast.LENGTH_SHORT).show()
        }
        root.addView(save)

        // ---------- 3) حزم اللغات (داخل الإعدادات) ----------
        root.addView(section("حزم اللغات (15 لغة)"))
        storageLabel = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.parseColor("#AACCFF"))
        }
        root.addView(storageLabel)
        packsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(packsBox)

        // ---------- 4) صلاحية العرض ----------
        root.addView(section("الصلاحيات"))
        val overlay = Button(this).apply { text = "السماح بالعرض فوق التطبيقات" }
        overlay.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")),
            )
        }
        root.addView(overlay)

        setContentView(ScrollView(this).apply { addView(root) })
        refreshPacks()
    }

    private fun section(t: String) = TextView(this).apply {
        text = t
        textSize = 20f
        setTextColor(Color.parseColor("#66CCFF"))
        setPadding(0, 28, 0, 10)
    }

    private fun label(t: String) = TextView(this).apply {
        text = t
        textSize = 15f
        setTextColor(Color.LTGRAY)
        setPadding(0, 8, 0, 4)
    }

    private fun usedMb(): Long {
        var total = 0L
        for (l in VoskModels.ALL) {
            val d = VoskModels.dirFor(filesDir, l.code)
            if (d.exists()) d.walkTopDown().filter { it.isFile }.forEach { total += it.length() }
        }
        return total / (1024 * 1024)
    }

    private fun refreshPacks() {
        packsBox.removeAllViews()
        var ready = 0
        for (lang in VoskModels.ALL) if (VoskModels.isReady(filesDir, lang.code)) ready++
        storageLabel.text = "المثبّت: $ready من ${VoskModels.ALL.size} · المساحة: ${usedMb()} ميجا"

        for (lang in VoskModels.ALL) {
            val isReady = VoskModels.isReady(filesDir, lang.code)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 8, 0, 8)
            }
            val txt = TextView(this).apply {
                text = "${if (isReady) "✅" else "⬇"} ${lang.labelAr} — ${lang.sizeMb}MB" +
                    if (lang.preload) "  (أساسي)" else ""
                textSize = 16f
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(txt)

            if (isReady) {
                val del = Button(this).apply { text = "حذف" }
                del.setOnClickListener {
                    VoskModels.dirFor(filesDir, lang.code).deleteRecursively()
                    File(filesDir, lang.zipName).delete()
                    refreshPacks()
                }
                row.addView(del)
            } else {
                val dl = Button(this).apply { text = "تحميل" }
                dl.setOnClickListener {
                    dl.isEnabled = false
                    scope.launch {
                        val dir = VoskModels.download(filesDir, lang) { p ->
                            dl.text = "$p%"
                        }
                        dl.text = if (dir != null) "تم ✅" else "فشل"
                        dl.isEnabled = dir == null
                        refreshPacks()
                    }
                }
                row.addView(dl)
            }
            packsBox.addView(row)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPacks()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
