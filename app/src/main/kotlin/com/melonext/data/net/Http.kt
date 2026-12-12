package com.melonext.data.net

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * 全应用共用的 HTTP 客户端。
 *
 * 只建一个连接池是有意的：音源脚本、封面、歌词、播放直链全走同一份连接，
 * 切歌时能复用已建立的 TLS 连接（移动网络下这一项差别很明显）。
 *
 * 不装 logging interceptor：release 包里它会连着请求头（含 cookie）一起打日志。
 * 调试需要时由调用方自己挂。
 */
object Http {
    /**
     * 很多平台的接口会按 UA 做风控：默认的 `okhttp/x.y` 会被直接拒绝。
     * 这里统一成一个常见桌面浏览器的 UA，与 lx 的做法一致。
     */
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
