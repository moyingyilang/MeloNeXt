package com.melonext.shared.lyric

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * LRC 解析器测试。
 *
 * 这些用例对应"真实歌词文件里出现过的脏格式"：`[mm:ss]` 不带小数、`[mm:ss:xx]`
 * 用冒号分毫秒、同一时间戳两行（原文 + 翻译）、逐字标记、`[offset:]`、乱序。
 */
class LrcParserTest {

    @Test
    fun `基础时间标签`() {
        val lyric = LrcParser.parse(
            """
            [ti:晴天]
            [ar:周杰伦]
            [00:01.00]第一行
            [00:03.50]第二行
            """.trimIndent(),
        )
        assertEquals(2, lyric.lines.size)
        assertEquals(1_000L, lyric.lines[0].time)
        assertEquals("第一行", lyric.lines[0].text)
        assertEquals(3_500L, lyric.lines[1].time)
    }

    @Test
    fun `一行多个时间戳`() {
        val lyric = LrcParser.parse("[00:10.00][00:20.00]副歌")
        assertEquals(2, lyric.lines.size)
        assertEquals(10_000L, lyric.lines[0].time)
        assertEquals(20_000L, lyric.lines[1].time)
        assertTrue(lyric.lines.all { it.text == "副歌" })
    }

    @Test
    fun `同一时间戳的第二行是翻译`() {
        val lyric = LrcParser.parse(
            """
            [00:05.00]ありがとう
            [00:05.00]谢谢你
            """.trimIndent(),
        )
        assertEquals(1, lyric.lines.size)
        assertEquals("ありがとう", lyric.lines[0].text)
        assertEquals(1, lyric.translation.size)
        assertEquals("谢谢你", lyric.translation[0].text)
    }

    @Test
    fun `冒号分毫秒也认`() {
        val lyric = LrcParser.parse("[01:02:34]测试")
        assertEquals(62_340L, lyric.lines[0].time)
    }

    @Test
    fun `两位小数按百分秒算`() {
        val lyric = LrcParser.parse("[00:01.25]a\n[00:01.5]b")
        assertEquals(1_250L, lyric.lines[0].time)
        assertEquals(1_500L, lyric.lines[1].time)
    }

    @Test
    fun `offset 会整体平移`() {
        val lyric = LrcParser.parse("[offset:-500]\n[00:10.00]往后一点")
        assertEquals(9_500L, lyric.lines[0].time)
    }

    @Test
    fun `乱序输入会被排序`() {
        val lyric = LrcParser.parse("[00:20.00]二\n[00:10.00]一")
        assertEquals(listOf("一", "二"), lyric.lines.map { it.text })
    }

    @Test
    fun `逐字歌词抽出逐字时间`() {
        val lyric = LrcParser.parse("[00:01.00]<00:01.00>你<00:01.30>好")
        assertEquals(1, lyric.rich.size)
        val line = lyric.rich[0]
        assertEquals("你好", line.text)
        assertEquals(2, line.words.size)
        assertEquals("你", line.words[0].text)
        assertEquals(1_000L, line.words[0].start)
        assertEquals(1_300L, line.words[1].start)
    }

    @Test
    fun `行时长由下一行推出`() {
        val lyric = LrcParser.parse("[00:01.00]一\n[00:04.00]二")
        assertEquals(3_000L, lyric.lines[0].duration)
        assertEquals(3_000L, lyric.lines[1].duration) // 最后一行给默认 3 秒
    }

    @Test
    fun `空内容不崩`() {
        assertTrue(LrcParser.parse("").isEmpty)
        assertTrue(LrcParser.parse("[ti:只有元信息]").isEmpty)
        assertTrue(LrcParser.parse("完全不是歌词").isEmpty)
    }
}
