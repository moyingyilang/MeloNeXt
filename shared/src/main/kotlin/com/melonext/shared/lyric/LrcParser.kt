package com.melonext.shared.lyric

import com.melonext.shared.model.Lyric
import com.melonext.shared.model.LyricLine
import com.melonext.shared.model.RichLyricLine
import com.melonext.shared.model.RichWord

/**
 * LRC 解析器。
 *
 * 为什么自己写而不是引库：需要的不只是"把 `[mm:ss.xx]` 变成毫秒"——
 * 还要处理**翻译行**（同一时间戳出现两次）、**逐字歌词**（`<mm:ss.xx>` 内联标记）、
 * `[offset:]` 偏移，以及各平台千奇百怪的脏格式。这些规则是本应用的显示逻辑的一部分，
 * 放在这里才能被单测钉住。
 *
 * 设计原则：**永不抛异常**。一份格式坏掉的歌词应该是"能显示多少显示多少"，
 * 而不是让播放页崩掉。
 */
object LrcParser {

    private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TAG = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val META_TAG = Regex("""^\[([a-zA-Z]{2,10}):(.*)]$""")

    /**
     * 解析整份歌词。
     *
     * @param translate 当同一时间戳出现第二行时，是否把它当成翻译而不是覆盖。
     */
    fun parse(raw: String, translate: Boolean = true): Lyric {
        if (raw.isBlank()) return Lyric()

        var offsetMs = 0L
        val timed = ArrayList<Pair<Long, String>>()
        val richLines = ArrayList<RichLyricLine>()

        for (lineRaw in raw.lineSequence()) {
            val line = lineRaw.trimEnd()
            if (line.isBlank()) continue

            // 元信息行：[ti:xxx] / [offset:+500]
            if (line.startsWith("[") && !TIME_TAG.containsMatchIn(line)) {
                val m = META_TAG.find(line)
                if (m != null && m.groupValues[1].equals("offset", ignoreCase = true)) {
                    offsetMs = m.groupValues[2].trim().toLongOrNull() ?: 0L
                }
                continue
            }

            val times = TIME_TAG.findAll(line).mapNotNull { it.ms() }.toList()
            if (times.isEmpty()) continue

            // 去掉所有时间标签，剩下正文
            var text = TIME_TAG.replace(line, "").trim()

            // 逐字歌词：正文里还有 <mm:ss.xx> 标记
            if (WORD_TAG.containsMatchIn(text)) {
                val words = parseWords(text)
                val plain = WORD_TAG.replace(text, "")
                for (t in times) {
                    richLines += RichLyricLine(
                        time = t + offsetMs,
                        text = plain,
                        words = words,
                    )
                    timed += (t + offsetMs) to plain
                }
                continue
            }

            // 有些源用 "\n" 把正文与翻译塞在同一行
            if (text.contains('\n')) {
                val parts = text.split('\n')
                text = parts.first().trim()
                for (t in times) timed += (t + offsetMs) to text
                continue
            }

            for (t in times) timed += (t + offsetMs) to text
        }

        // 按时间排序（有的歌词文件是乱序的）
        timed.sortBy { it.first }

        // 同时间戳的合并：第二条起当翻译
        val merged = ArrayList<LyricLine>(timed.size)
        val translation = ArrayList<LyricLine>()
        var last: Long = Long.MIN_VALUE
        for ((t, text) in timed) {
            if (t == last && translate) {
                translation += LyricLine(t, text)
            } else {
                merged += LyricLine(t, text)
                last = t
            }
        }

        // 逐字行的翻译：同一时间戳在 translation 里有值就挂上
        val transByTime = translation.associate { it.time to it.text }
        val rich = if (richLines.isEmpty()) {
            emptyList()
        } else {
            richLines.sortedBy { it.time }.map { it.copy(translation = transByTime[it.time]) }
        }

        // 行的时长 = 下一行起始 - 本行起始（最后一行给 3 秒）
        val lines = merged.mapIndexed { i, l ->
            val next = merged.getOrNull(i + 1)?.time
            l.copy(duration = if (next != null) (next - l.time).coerceAtLeast(0) else 3_000)
        }

        return Lyric(lines = lines, translation = translation, rich = rich, raw = raw)
    }

    /** 把 `<mm:ss.xx>` 标记切成逐字的区间。 */
    private fun parseWords(text: String): List<RichWord> {
        val marks = WORD_TAG.findAll(text).mapNotNull { m ->
            val ms = m.ms() ?: return@mapNotNull null
            ms to m.range
        }.toList()
        if (marks.isEmpty()) return emptyList()

        val result = ArrayList<RichWord>(marks.size)
        for (i in marks.indices) {
            val (start, range) = marks[i]
            val textStart = range.last + 1
            val textEnd = if (i + 1 < marks.size) marks[i + 1].second.first else text.length
            if (textEnd <= textStart) continue
            val word = text.substring(textStart, textEnd)
            val end = if (i + 1 < marks.size) marks[i + 1].first else start + 500
            result += RichWord(start = start, end = end.coerceAtLeast(start), text = word)
        }
        return result
    }

    /** 解析一个时间标签为毫秒。 */
    private fun MatchResult.ms(): Long? {
        val min = groupValues[1].toLongOrNull() ?: return null
        val sec = groupValues[2].toLongOrNull() ?: return null
        val fracRaw = groupValues.getOrNull(3).orEmpty()
        // 两位 = 百分秒，三位 = 毫秒
        val frac = when (fracRaw.length) {
            0 -> 0L
            1 -> fracRaw.toLong() * 100
            2 -> fracRaw.toLong() * 10
            else -> fracRaw.take(3).toLong()
        }
        return min * 60_000 + sec * 1_000 + frac
    }
}
