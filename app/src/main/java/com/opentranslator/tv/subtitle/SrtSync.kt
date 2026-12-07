package com.opentranslator.tv.subtitle

/** سطر ترجمة واحد من ملف SRT. */
data class SrtEntry(val startMs: Long, val endMs: Long, val text: String)

object SrtParser {
    private fun toMs(h: String, m: String, s: String, ms: String): Long =
        h.toLong() * 3_600_000 + m.toLong() * 60_000 + s.toLong() * 1000 + ms.toLong()

    private val TS = Regex("""(\d+):(\d+):(\d+)[,.](\d+)\s*-->\s*(\d+):(\d+):(\d+)[,.](\d+)""")

    fun parse(content: String): List<SrtEntry> {
        val out = mutableListOf<SrtEntry>()
        val blocks = content.replace("\r\n", "\n").split(Regex("""\n\s*\n"""))
        for (b in blocks) {
            val lines = b.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) continue
            val m = TS.find(lines.getOrNull(0) ?: lines.getOrNull(1) ?: continue) ?: continue
            val g = m.groupValues
            val text = lines.dropWhile { TS.containsMatchIn(it) || it.matches(Regex("""\d+""")) }
                .joinToString("\n")
            if (text.isBlank()) continue
            out.add(
                SrtEntry(
                    toMs(g[1], g[2], g[3], g[4]),
                    toMs(g[5], g[6], g[7], g[8]),
                    text,
                ),
            )
        }
        return out.sortedBy { it.startMs }
    }

    /**
     * مزامنة تلقائية بسيطة: يقارن النص المسموع (من STT) مع أسطر الـ SRT
     * ويحسب إزاحة زمنية (offset) تُضاف لكل المواعيد.
     * @param heard كلمات سمعها المحرك مع وقت سماعها (ms منذ بدء التشغيل)
     */
    fun estimateOffset(
        entries: List<SrtEntry>,
        heard: List<Pair<Long, String>>,
    ): Long {
        if (entries.isEmpty() || heard.isEmpty()) return 0L
        val norm: (String) -> Set<String> = { s ->
            s.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ")
                .split(" ").filter { it.length > 3 }.toSet()
        }
        var bestOffset = 0L
        var bestScore = 0
        // جرب إزاحات من -5 دقائق إلى +5 دقائق بخطوة 5 ثوانٍ
        var off = -300_000L
        while (off <= 300_000L) {
            var score = 0
            for ((heardMs, word) in heard.takeLast(20)) {
                val target = heardMs + off
                val cand = entries.filter {
                    it.startMs in (target - 15_000)..(target + 15_000)
                }
                val w = norm(word)
                if (w.isEmpty()) continue
                if (cand.any { norm(it.text).intersect(w).isNotEmpty() }) score++
            }
            if (score > bestScore) { bestScore = score; bestOffset = off }
            off += 5_000L
        }
        return bestOffset
    }

    fun at(entries: List<SrtEntry>, posMs: Long, offsetMs: Long = 0): SrtEntry? {
        val t = posMs + offsetMs
        return entries.firstOrNull { t in it.startMs..it.endMs }
    }
}
