package com.melonext.player

import android.os.Bundle
import android.net.Uri
import com.melonext.shared.model.Quality
import com.melonext.shared.model.Song
import com.melonext.shared.model.SongUrl
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

/**
 * 播放队列与「给 DataSource 用的」歌曲信息之间的桥。
 *
 * 为什么 Queue 里放的是 `melonext://song/<uid>` 而不是真实地址：
 * 播放地址是有时效的（几分钟就过期）、而且解析要发网络请求。提前全部解析等于
 * 一次点播就打十几次请求；反过来，只在真要播的时候解析（DataSource.open 那一刻）
 * 才是对的时机，也顺手解决了"切歌时地址已过期"。
 *
 * 代价是 DataSource 只拿到一个 uid，拿不到歌曲本身（哈希、extra 字段都在里面），
 * 所以这里维护一份 uid → Song 的内存表：入队时登记，播放时查。
 */
object SongRegistry {
    private val songs = LinkedHashMap<String, Song>(64, 0.75f, true)

    fun put(song: Song) {
        songs[song.uid] = song
        // 简单容量上限：列表很长时旧的就不必留了（LRU）
        if (songs.size > 500) {
            val it = songs.keys.iterator()
            while (songs.size > 500 && it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }

    fun get(uid: String): Song? = songs[uid]

    fun uriFor(song: Song): String = "melonext://song/${Uri.encode(song.uid)}"
}

/** 解析播放地址的入口。由应用启动时注入真正实现（内置源 + 自定义源）。 */
object PlaybackResolver {
    /** 传入歌曲与期望音质，返回带请求头的直链。失败抛异常（消息可展示）。 */
    var resolve: suspend (Song, Quality) -> SongUrl = { _, _ ->
        throw IllegalStateException("没有可用的音源")
    }

    /** 解析结果的短期缓存：同一首歌在几秒内被 open 两次（预缓冲 + 正式播放）不必打两次请求。 */
    private val cache = object : LinkedHashMap<String, CachedUrl>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedUrl>?): Boolean =
            size > 32
    }

    private data class CachedUrl(val url: SongUrl, val at: Long)

    suspend fun resolveSong(song: Song, quality: Quality): SongUrl {
        val key = "${song.uid}:${quality.name}"
        synchronized(cache) {
            val hit = cache[key]
            // 直链一般 5–10 分钟有效期，这里只信 60 秒内的，避免播到一半失效
            if (hit != null && System.currentTimeMillis() - hit.at < 60_000) return hit.url
        }
        val url = resolve(song, quality)
        synchronized(cache) { cache[key] = CachedUrl(url, System.currentTimeMillis()) }
        return url
    }

    /** DataSource 在阻塞线程上调用它（ExoPlayer 的加载线程），所以这里可以 runBlocking。 */
    fun resolveBlocking(uid: String, quality: Quality): SongUrl = runBlocking {
        val song = SongRegistry.get(uid) ?: throw IllegalStateException("歌曲信息已丢失，请重新播放")
        resolveSong(song, quality)
    }
}

/** MediaItem 的 extras 里放整首歌：MediaController 一侧因此能直接拿到要显示的信息。 */
object SongExtras {
    private const val KEY = "melonext.song"
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun toBundle(song: Song): Bundle = Bundle().apply {
        putString(KEY, json.encodeToString(Song.serializer(), song))
    }

    fun fromBundle(bundle: Bundle?): Song? {
        val text = bundle?.getString(KEY) ?: return null
        return runCatching { json.decodeFromString(Song.serializer(), text) }.getOrNull()
    }
}
