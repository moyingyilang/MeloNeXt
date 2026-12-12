package com.melonext.shared.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * 音质档位。与 lx-music 的 `LX.Quality` 一一对应 —— 这个名字是**脚本协议的一部分**
 * （自定义音源的 `qualitys` 数组里写的正是这些字符串），所以不能改名。
 */
@Serializable
enum class Quality(val label: String) {
    @SerialName("128k") K128("128k"),
    @SerialName("320k") K320("320k"),
    @SerialName("flac") FLAC("无损"),
    @SerialName("flac24bit") FLAC24("24bit"),
    ;

    companion object {
        /** 从字符串宽容还原（音源可能给 `hires`/`atmos` 之类，认不出就丢弃）。 */
        fun fromLabel(label: String): Quality? = entries.firstOrNull { it.label == label }
    }
}

/**
 * 一首歌。
 *
 * [source] 是音源 id（`kw` / `kg` / `tx` / `wy` / `mg` / `local` / 自定义脚本的 id）。
 * 同一首歌在不同音源里 id 不同，所以「唯一键」是 `source:id`，见 [uid]。
 *
 * [extra] 存音源私有字段（哈希、版权 id、码率信息……）：主流程不读它，
 * 只有对应音源自己解析 URL 时需要，因此不拆成具体字段 —— 否则每接一个源都要改模型。
 */
@Serializable
data class Song(
    val id: String,
    val name: String,
    val singer: String = "",
    val albumId: String? = null,
    val albumName: String? = null,
    val picUrl: String? = null,
    /** 时长（毫秒）。未知为 0。 */
    val duration: Long = 0,
    val source: String = "local",
    val qualitys: List<Quality> = emptyList(),
    val extra: JsonObject? = null,
) {
    /** 全局唯一键：同一首歌在歌单里不该因为换了音源而重复。 */
    val uid: String get() = "$source:$id"

    /** 展示用的「歌手 - 歌名」。 */
    val title: String get() = if (singer.isBlank()) name else "$singer - $name"
}

/** 一页搜索结果。 */
@Serializable
data class SearchPage(
    val list: List<Song> = emptyList(),
    /** 还有下一页（0 = 到底了）。 */
    val limit: Int = 0,
    val total: Int = 0,
    val source: String = "",
    val error: String? = null,
) {
    val hasMore: Boolean get() = limit > 0 && list.size >= limit
}

/** 歌单 / 排行榜摘要。 */
@Serializable
data class PlaylistBrief(
    val id: String,
    val name: String,
    val source: String,
    val picUrl: String? = null,
    val description: String? = null,
    val playCount: Long = 0,
)

/** 歌词：解析后的成品。 */
@Serializable
data class Lyric(
    val lines: List<LyricLine> = emptyList(),
    /** 翻译（与 [lines] 按时间对齐后由界面决定怎么显示）。 */
    val translation: List<LyricLine> = emptyList(),
    /** 逐字歌词（KRC 之类），没有就是空。 */
    val rich: List<RichLyricLine> = emptyList(),
    val raw: String = "",
) {
    val isEmpty: Boolean get() = lines.isEmpty()
}

@Serializable
data class LyricLine(
    /** 起始时间（毫秒）。 */
    val time: Long,
    val text: String,
    /** 时长（毫秒），0 = 未知。 */
    val duration: Long = 0,
)

/** 逐字歌词的一行：每个字的起始时间（毫秒，相对行首）。 */
@Serializable
data class RichLyricLine(
    val time: Long,
    val text: String,
    val words: List<RichWord> = emptyList(),
    val translation: String? = null,
)

@Serializable
data class RichWord(
    val start: Long,
    val end: Long,
    val text: String,
)

/** 解析出来的播放地址。 */
@Serializable
data class SongUrl(
    val url: String,
    val quality: Quality = Quality.K320,
    /** 需要带的请求头（Referer / User-Agent 之类，很多源不带就 403）。 */
    val headers: Map<String, String> = emptyMap(),
)
