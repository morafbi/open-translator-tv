package com.opentranslator.tv.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.opentranslator.tv.data.Prefs
import com.opentranslator.tv.service.TranslatorService
import com.opentranslator.tv.stt.VoskModels

/**
 * الواجهة الرئيسية:
 * لغة الصوت + لغة الترجمة + الوضع ← طلب صلاحيات (Overlay + ميكروفون) ← MediaProjection ← الخدمة.
 */
class MainActivity : FragmentActivity() {

    private val reqProjection = 1001
    private val reqPerms = 1002

    // ثابت نصي حتى لا يعتمد على API 33 في الكومبايل
    private val permPostNotifications = "android.permission.POST_NOTIFICATIONS"

    private lateinit var srcSpin: Spinner
    private lateinit var dstSpin: Spinner
    private lateinit var modeSpin: Spinner
    private lateinit var status: TextView

    private val modes = arrayOf("OFFLINE_FIRST", "ONLINE_FIRST", "OFFLINE_ONLY", "ONLINE_ONLY")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(56, 40, 56, 40)
        }

        val title = TextView(this).apply {
            text = "Open Translator TV\nمترجم التلفزيون المفتوح"
            textSize = 26f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 8)
        }
        val sub = TextView(this).apply {
            text = "حمّل حزمة اللغة مرة واحدة ثم يعمل أوفلاين"
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 28)
        }

        val labels = VoskModels.ALL.map { "${it.labelAr} (${it.code})" }.toTypedArray()
        val codes = VoskModels.ALL.map { it.code }

        srcSpin = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, labels)
            setSelection(codes.indexOf(Prefs.src(this@MainActivity)).coerceAtLeast(0))
        }
        dstSpin = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, labels)
            setSelection(codes.indexOf(Prefs.dst(this@MainActivity)).coerceAtLeast(0))
        }
        modeSpin = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, modes)
            setSelection(modes.indexOf(Prefs.mode(this@MainActivity)).coerceAtLeast(0))
        }

        val start = Button(this).apply { text = "▶  تفعيل الترجمة" }
        val stop = Button(this).apply { text = "■  إيقاف الترجمة" }
        val overlayBtn = Button(this).apply { text = "السماح بالعرض فوق التطبيقات" }
        val browseBtn = Button(this).apply { text = "تصفح الأفلام والقنوات" }
        val settingsBtn = Button(this).apply { text = "الإعدادات وحزم اللغات" }
        status = TextView(this).apply {
            text = ""
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 0)
        }

        start.setOnClickListener { startFlow() }
        stop.setOnClickListener {
            stopService(Intent(this, TranslatorService::class.java))
            status.text = "الترجمة متوقفة"
        }
        overlayBtn.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")),
            )
        }
        browseBtn.setOnClickListener { startActivity(Intent(this, BrowseActivity::class.java)) }
        settingsBtn.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        root.addView(title)
        root.addView(sub)
        root.addView(TextView(this).apply { text = "لغة الصوت (المصدر)" })
        root.addView(srcSpin)
        root.addView(TextView(this).apply { text = "لغة الترجمة (الهدف)" })
        root.addView(dstSpin)
        root.addView(TextView(this).apply { text = "محرك الترجمة" })
        root.addView(modeSpin)
        root.addView(start)
        root.addView(stop)
        root.addView(overlayBtn)
        root.addView(browseBtn)
        root.addView(settingsBtn)
        root.addView(status)

        setContentView(ScrollView(this).apply { addView(root) })

        // فتح مع ملف Mora جاهز من شاشة التصفح
        intent.getStringExtra("mora_file")?.let { moraFile ->
            startServiceWith(moraFile = moraFile, projCode = null, projData = null)
        }
    }

    private fun startFlow() {
        if (!Settings.canDrawOverlays(this)) {
            status.text = "لازم تسمح بالعرض فوق التطبيقات أول"
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName")),
            )
            return
        }
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) needed.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, permPostNotifications)
            != PackageManager.PERMISSION_GRANTED
        ) needed.add(permPostNotifications)

        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), reqPerms)
            return
        }
        askProjection()
    }

    private fun askProjection() {
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mpm.createScreenCaptureIntent(), reqProjection)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == reqPerms) {
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                askProjection()
            } else {
                status.text = "من غير إذن الميكروفون مش ممكن نلتقط صوت القناة"
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqProjection) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                startServiceWith(moraFile = null, projCode = resultCode, projData = data)
            } else {
                status.text = "تم رفض صلاحية التقاط الشاشة"
            }
        }
    }

    private fun startServiceWith(moraFile: String?, projCode: Int?, projData: Intent?) {
        val labels = VoskModels.ALL.map { it.code }
        val i = Intent(this, TranslatorService::class.java).apply {
            putExtra("src", labels[srcSpin.selectedItemPosition])
            putExtra("dst", labels[dstSpin.selectedItemPosition])
            putExtra("mode", modes[modeSpin.selectedItemPosition])
            putExtra("libre", Prefs.libre(this@MainActivity))
            if (projCode != null && projData != null) {
                putExtra("proj_code", projCode)
                putExtra("proj_data", projData)
            }
            if (moraFile != null) putExtra("mora_file", moraFile)
        }
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        status.text = "الترجمة شغالة — الصوت بيتاخد من القناة"
        Toast.makeText(this, "تم التشغيل", Toast.LENGTH_SHORT).show()
    }
}
