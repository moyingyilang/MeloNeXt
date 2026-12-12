package com.melonext.source

import com.melonext.data.net.Http
import com.melonext.player.PlaybackResolver
import com.melonext.shared.model.Song
import com.melonext.shared.source.MusicSource
import com.melonext.shared.source.SourceException
import com.melonext.shared.source.builtin.KuwoSource

/**
 * 音源总表：内置源 + 当前启用的脚本源。
 *
 * 一个歌曲的播放地址从哪来？看 `Song.source`（平台 key）。优先级：
 *
 *  1. **脚本源**：脚本是唯一能解析直链的东西（内置源只提供搜索/歌词）；
 *  2. **内置源**：它能回应搜索与歌词，但 [MusicSource.musicUrl] 会抛出
 *     "需要音源脚本"的可操作错误 —— 这个错误会被界面原样显示，比"播放失败"有用得多。
 */
object SourceRegistry {

    private val builtin: List<MusicSource> by lazy { listOf(KuwoSource(Http.client)) }

    /** 能参与搜索的源。脚本协议不支持搜索，所以这里只有内置源。 */
    val searchable: List<MusicSource> get() = builtin

    val all: List<MusicSource> get() = builtin + ScriptManager.activeSources.value

    /** 给界面用：这个平台现在有没有能解析地址的源。 */
    fun hasResolver(platform: String): Boolean =
        ScriptManager.activeSources.value.any { it.platform == platform }

    fun resolverFor(song: Song): MusicSource? =
        ScriptManager.activeSources.value.firstOrNull { it.platform == song.source }
            ?: builtin.firstOrNull { it.id == song.source }

    fun byId(id: String): MusicSource? = all.firstOrNull { it.id == id }

    /** 把播放器的"解析直链"接到音源上。应用启动时调用一次。 */
    fun init() {
        PlaybackResolver.resolve = { song, quality ->
            val source = resolverFor(song)
                ?: throw SourceException("没有能处理 ${song.source} 音源的模块")
            source.musicUrl(song, quality)
        }
    }

    /** 取歌词。失败返回 null（歌词拿不到不该阻止播放）。 */
    suspend fun lyricFor(song: Song) = runCatching { resolverFor(song)?.lyric(song) }.getOrNull()
}
