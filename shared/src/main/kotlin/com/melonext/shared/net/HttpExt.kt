package com.melonext.shared.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder

/**
 * `:shared` 里的极简 HTTP 封装。
 *
 * 故意的"极简"：内置音源要的只是"带几个头拿一段文本"，不需要 Retrofit 那层接口声明。
 * 用 OkHttp 的同步调用 + `withContext(IO)`，比 retrofit+挂起适配器更直观，
 * 也便于在出错时把状态码一起报上去（音源失败十有八九是 403/404 而不是网络断）。
 */
suspend fun OkHttpClient.getText(
    url: String,
    headers: Map<String, String> = emptyMap(),
    userAgent: String = DEFAULT_UA,
): String {
    val client = this
    return withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url).header("User-Agent", userAgent)
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            val body = resp.body.string()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}: ${body.take(120)}")
            body
        }
    }
}

/** 与应用层一致的 UA；很多平台的接口会按 UA 拒绝默认的 `okhttp/x.y`。 */
const val DEFAULT_UA: String =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

/** URL 参数编码。注意是**查询参数**的编码（空格变 %20 而不是 +）。 */
fun urlEncode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

/**
 * HTML 实体解码。
 *
 * 音源接口里的歌名常带 `&amp;` `&#39;` `&nbsp;` 这类实体；不还原的话，
 * 界面上会直接显示成 `&amp;`，而且搜索时按名字二次查询也会失败。
 */
fun decodeHtml(text: String): String {
    // 没有实体也要去首尾空白：接口里 `"歌名 "` 这种尾随空格很常见，
    // 不处理的话按名字二次查询匹配不上
    if (!text.contains('&')) return text.trim()
    var s = text
    // 数字实体：&#39; / &#x27;
    s = Regex("&#(x?)([0-9a-fA-F]+);").replace(s) { m ->
        val code = if (m.groupValues[1].isNotEmpty()) {
            m.groupValues[2].toIntOrNull(16)
        } else {
            m.groupValues[2].toIntOrNull()
        }
        code?.let { runCatching { String(Character.toChars(it)) }.getOrNull() } ?: m.value
    }
    val named = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "nbsp" to " ", "middot" to "·", "hellip" to "…", "ldquo" to "“", "rdquo" to "”",
        "lsquo" to "‘", "rsquo" to "’", "mdash" to "—", "ndash" to "–", "copy" to "©",
        "reg" to "®", "trade" to "™", "deg" to "°", "times" to "×", "divide" to "÷",
    )
    s = Regex("&([a-zA-Z]+);").replace(s) { m -> named[m.groupValues[1].lowercase()] ?: m.value }
    return s.trim()
}
