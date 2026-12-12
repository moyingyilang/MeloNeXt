package com.melonext.shared.source

import com.melonext.shared.model.Lyric
import com.melonext.shared.model.PlaylistBrief
import com.melonext.shared.model.Quality
import com.melonext.shared.model.SearchPage
import com.melonext.shared.model.Song
import com.melonext.shared.model.SongUrl

/** 音源能做的事。设置页按它决定"这个源能出现在哪些入口"。 */
enum class SourceAction(val key: String) {
    /** 解析播放地址（自定义源脚本协议里的 `musicUrl`）。 */
    MusicUrl("musicUrl"),

    /** 取歌词（`lyric`）。 */
    Lyric("lyric"),

    /** 取封面（`pic`）。 */
    Pic("pic"),

    /** 搜索（内置源才有；lx 的自定义源协议不支持搜索）。 */
    Search("search"),

    /** 榜单（内置源）。 */
    Leaderboard("leaderboard"),
    ;

    companion object {
        fun fromKey(key: String): SourceAction? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 一个音源。
 *
 * **所有实现都是纯 JVM 的**：内置源直接走 OkHttp，自定义源走内嵌的 QuickJS —— 都放在
 * `:shared` 里，这样桌面端接上时一行不用改。
 *
 * 失败的表达方式是抛 [SourceException]（带用户能读的中文消息），
 * 而不是返回 null：null 会被误当成"这首歌就是没有"，而实际是"这个源现在坏了"。
 */
interface MusicSource {
    val id: String
    val name: String
    val qualitys: List<Quality>
    val actions: Set<SourceAction>

    /** 解析播放地址。源不支持或解析失败时抛 [SourceException]。 */
    suspend fun musicUrl(song: Song, quality: Quality): SongUrl

    /** 歌词。没有就是 null（不算错误）。 */
    suspend fun lyric(song: Song): Lyric? = null

    /** 封面。默认用 [Song.picUrl]。 */
    suspend fun pic(song: Song): String? = song.picUrl

    /** 搜索。不支持就抛 [SourceException]。 */
    suspend fun search(keyword: String, page: Int = 1, limit: Int = 30): SearchPage =
        throw SourceException("${this.name} 不支持搜索")

    /** 榜单列表。不支持就返回空。 */
    suspend fun leaderboards(): List<PlaylistBrief> = emptyList()

    /** 热搜词。不支持就返回空。 */
    suspend fun hotSearch(): List<String> = emptyList()

    /** 榜单内容。 */
    suspend fun leaderboardDetail(id: String, page: Int = 1): SearchPage = SearchPage()
}

/** 音源错误：消息直接可以显示给用户。 */
class SourceException(message: String, cause: Throwable? = null) : Exception(message, cause)
