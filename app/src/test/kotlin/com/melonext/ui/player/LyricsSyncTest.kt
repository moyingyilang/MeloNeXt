package com.melonext.ui.player

import com.melonext.shared.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 歌词高亮位置的二分查找。
 *
 * 这是"歌词跟不跟得上"的核心算法：写错一格，整首歌词会早一行或晚一行 ——
 * 而且很难靠肉眼看出来（人耳对几十毫秒不敏感，对"整行错位"很敏感）。
 */
class LyricsSyncTest {

    private val lines = listOf(
        LyricLine(time = 0, text = "a"),
        LyricLine(time = 1_000, text = "b"),
        LyricLine(time = 1_500, text = "c"),
        LyricLine(time = 5_000, text = "d"),
    )

    @Test
    fun `播放前返回负一`() {
        assertEquals(-1, currentLineIndex(lines, -100))
        assertEquals(-1, currentLineIndex(lines, 0 - 1))
    }

    @Test
    fun `正好在行首`() {
        assertEquals(0, currentLineIndex(lines, 0))
        assertEquals(1, currentLineIndex(lines, 1_000))
        assertEquals(2, currentLineIndex(lines, 1_500))
    }

    @Test
    fun `行中间`() {
        assertEquals(1, currentLineIndex(lines, 1_250))
        assertEquals(3, currentLineIndex(lines, 9_999))
    }

    @Test
    fun `空歌词返回负一`() {
        assertEquals(-1, currentLineIndex(emptyList(), 1_000))
    }

    @Test
    fun `超出末尾停在最后一行`() {
        assertEquals(3, currentLineIndex(lines, 10_000_000))
    }

    @Test
    fun `时长格式化`() {
        assertEquals("--:--", formatDuration(0))
        assertEquals("0:03", formatDuration(3_000))
        assertEquals("1:02", formatDuration(62_000))
        assertEquals("10:00", formatDuration(600_000))
    }
}
