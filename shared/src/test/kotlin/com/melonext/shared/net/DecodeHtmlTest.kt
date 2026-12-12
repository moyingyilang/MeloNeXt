package com.melonext.shared.net

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * HTML 实体解码。
 *
 * 音源接口里的歌名经常是 `A &amp; B`、`&quot;...&quot;`、`&#39;` 这种写法，
 * 不还原的话界面会原样显示实体，而且拿名字去二次查询也会失败。
 */
class DecodeHtmlTest {

    @Test
    fun `常见命名实体`() {
        assertEquals("A & B", decodeHtml("A &amp; B"))
        assertEquals("<tag>", decodeHtml("&lt;tag&gt;"))
        assertEquals("\"引用\"", decodeHtml("&quot;引用&quot;"))
    }

    @Test
    fun `数字实体`() {
        assertEquals("it's", decodeHtml("it&#39;s"))
        assertEquals("it's", decodeHtml("it&#x27;s"))
        // 超出 BMP 的码点要走代理对，不能直接 toChar()
        assertEquals("\uD83C\uDFB5", decodeHtml("&#127925;"))
    }

    @Test
    fun `不认识的实体原样保留`() {
        assertEquals("&unknown;", decodeHtml("&unknown;"))
        assertEquals("100%", decodeHtml("100%"))
    }

    @Test
    fun `首尾空白会被去掉`() {
        assertEquals("歌名", decodeHtml("  歌名  "))
    }
}
