package com.opentranslator.tv.ui

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.BrowseSupportFragment
import androidx.leanback.widget.ArrayObjectAdapter
import androidx.leanback.widget.HeaderItem
import androidx.leanback.widget.ListRow
import androidx.leanback.widget.ListRowPresenter
import androidx.leanback.widget.OnItemViewClickedListener
import androidx.leanback.widget.Presenter
import androidx.leanback.widget.Row
import androidx.leanback.widget.RowPresenter
import android.view.ViewGroup
import android.widget.TextView
import com.opentranslator.tv.epg.EpgManager
import com.opentranslator.tv.subtitle.MoraSubtitleSource
import com.opentranslator.tv.subtitle.MyServerSubtitleSource
import kotlinx.coroutines.*

/**
 * واجهة Leanback كاملة للرسيفر: صفوف (أفلام Mora + القنوات/EPG + الإعدادات).
 * تُفتح من MainActivity بزر "تصفح القنوات والأفلام".
 */
class BrowseActivity : FragmentActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val fragment = MoviesFragment()
        supportFragmentManager.beginTransaction()
            .replace(android.R.id.content, fragment).commit()
    }

    class MoviesFragment : BrowseSupportFragment() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        override fun onActivityCreated(savedInstanceState: Bundle?) {
            super.onActivityCreated(savedInstanceState)
            title = "AI Translator"
            val root = ArrayObjectAdapter(ListRowPresenter())

            // صف الإعدادات أولا (يظهر فورا)
            val setupAdapter = ArrayObjectAdapter(CardPresenter())
            setupAdapter.add("⚙ الإعدادات واللغة")
            setupAdapter.add("▶ بدء الترجمة المباشرة")
            root.add(ListRow(HeaderItem("التحكم"), setupAdapter))

            adapter = root
            onItemViewClickedListener = OnItemViewClickedListener { _, item, _, _ ->
                if (item == "⚙ الإعدادات واللغة" || item == "▶ بدء الترجمة المباشرة") {
                    startActivity(Intent(requireContext(), MainActivity::class.java))
                } else if (item is String && item.endsWith(".srt")) {
                    val i = Intent(requireContext(), MainActivity::class.java)
                    i.putExtra("mora_file", item)
                    startActivity(i)
                }
            }

            // تحميل فهرس Mora + مثال EPG في الخلفية (أوفلاين بعد أول تحميل)
            scope.launch {
                val index = MoraSubtitleSource.fetchIndex().take(300)
                val movies = ArrayObjectAdapter(CardPresenter())
                index.take(100).forEach { movies.add(it) }
                root.add(ListRow(HeaderItem("أفلام ومسلسلات قنواتك وحالة ترجمتها (${index.size})"), movies))

                // تراجم سيرفرك الخاص (المحمي بيوزر وباسورد من الإعدادات)
                val mine = MyServerSubtitleSource.listFiles(requireContext())
                if (mine.isNotEmpty()) {
                    val myAdapter = ArrayObjectAdapter(CardPresenter())
                    mine.take(100).forEach { myAdapter.add(it.name) }
                    root.add(ListRow(HeaderItem("🎬 تراجم سيرفري (${mine.size})"), myAdapter))
                    adapter = root
                }

                val epgRow = ArrayObjectAdapter(CardPresenter())
                val prog = EpgManager.fetchNow(EpgManager.DEFAULT_EPG_URLS.first(), "demo")
                epgRow.add(prog?.let { "📺 ${it.channel}: ${it.title}" } ?: "📺 لا يوجد برنامج الآن")
                root.add(ListRow(HeaderItem("القنوات / الآن"), epgRow))
                adapter = root // تحديث العرض
            }
        }

        override fun onDestroy() { scope.cancel(); super.onDestroy() }
    }

    class CardPresenter : Presenter() {
        override fun onCreateViewHolder(parent: ViewGroup): ViewHolder {
            val tv = TextView(parent.context).apply {
                setPadding(32, 24, 32, 24); textSize = 16f
                layoutParams = ViewGroup.LayoutParams(600, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            return ViewHolder(tv)
        }

        override fun onBindViewHolder(viewHolder: ViewHolder, item: Any?) {
            val title = (item as? String)?.take(60) ?: ""
            (viewHolder.view as TextView).text = title
        }

        override fun onUnbindViewHolder(viewHolder: ViewHolder) {}
    }
}
