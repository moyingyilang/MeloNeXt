package com.melonext.source

import com.melonext.shared.lyric.LrcParser
import com.melonext.shared.model.Lyric
import com.melonext.shared.model.Quality
import com.melonext.shared.model.Song
import com.melonext.shared.model.SongUrl
import com.melonext.shared.source.MusicSource
import com.melonext.shared.source.SourceAction
import com.melonext.shared.source.SourceException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * 一个"脚本里的某个平台" = 一个 [MusicSource]。
 *
 * 为什么一个脚本会产出多个源：lx 的音源脚本可以在 `inited` 里同时声明
 * `kw` / `tx` / `wy`，每个平台一个能力表。界面里它们是并列的音源条目。
 */
class ScriptSource(
    private val engine: UserApiEngine,
    private val declared: UserApiEngine.DeclaredSource,
) : MusicSource {

    private val json = Json { ignoreUnknownKeys = true }

    override val id: String = "${engine.info.id}:${declared.key}"
    override val name: String = engine.info.name.ifBlank { declared.name }
    override val qualitys: List<Quality> =
        declared.qualitys.mapNotNull { Quality.fromLabel(it) }.ifEmpty { listOf(Quality.K320) }

    /** 平台 key（kw/kg/tx/wy/mg）：歌曲的 [Song.source] 用的就是这个。 */
    val platform: String get() = declared.key

    override val actions: Set<SourceAction> =
        declared.actions.mapNotNull { SourceAction.fromKey(it) }.toSet()

    override suspend fun musicUrl(song: Song, quality: Quality): SongUrl {
        val q = pickQuality(quality)
        val raw = engine.dispatch("musicUrl", declared.key, requestInfo(song, q))
        val url = parseUrlResult(raw)
        if (url.isBlank()) throw SourceException("${name} 没有返回播放地址")
        return SongUrl(url = url, quality = q)
    }

    override suspend fun lyric(song: Song): Lyric? {
        if (SourceAction.Lyric !in actions) return null
        val raw = runCatching {
            engine.dispatch("lyric", declared.key, requestInfo(song, pickQuality(Quality.K320)))
        }.getOrNull() ?: return null
        val text = parseTextResult(raw, "lyric") ?: return null
        if (text.isBlank()) return null
        // 有的脚本把翻译放在对象里；优先用合并后的结果
        val translation = parseTextResult(raw, "translation")
        val parsed = LrcParser.parse(text)
        return if (translation.isNullOrBlank() || parsed.translation.isNotEmpty()) {
            parsed
        } else {
            // 把单独给的翻译按时间并进主歌词
            val trans = LrcParser.parse(translation)
            val byTime = trans.lines.associate { it.time to it.text }
            parsed.copy(translation = parsed.lines.mapNotNull { line ->
                byTime[line.time]?.let { com.melonext.shared.model.LyricLine(line.time, it) }
            })
        }
    }

    override suspend fun pic(song: Song): String? {
        if (SourceAction.Pic !in actions) return song.picUrl
        val raw = runCatching {
            engine.dispatch("pic", declared.key, requestInfo(song, pickQuality(Quality.K320)))
        }.getOrNull() ?: return song.picUrl
        return parseTextResult(raw, "url")?.takeIf { it.isNotBlank() } ?: song.picUrl
    }

    // ---------------- 内部 ----------------

    /** 请求音质：脚本不声明这一档时退到它支持的最高档。 */
    private fun pickQuality(wanted: Quality): Quality =
        if (wanted in qualitys) wanted else qualitys.maxByOrNull { it.ordinal } ?: wanted

    /**
     * 构造 `info`：脚本靠 `musicInfo` 里的 hash/版权 id 之类解析地址，
     * 这些字段在 `Song.extra` 里。基础字段也一并给出，脚本可能要用名字或歌手做二次查询。
     */
    private fun requestInfo(song: Song, quality: Quality): String = buildJsonObject {
        putJsonObject("musicInfo") {
            song.extra?.forEach { (k, v) -> put(k, v) }
            put("songmid", song.id)
            put("id", song.id)
            put("name", song.name)
            put("singer", song.singer)
            put("albumName", song.albumName ?: "")
            put("albumId", song.albumId ?: "")
            put("interval", song.duration)
            put("source", song.source)
        }
        put("type", quality.label)
    }.toString()

    /** 结果是"纯字符串"或"对象里带 url"两种写法都接受。 */
    private fun parseUrlResult(raw: String): String {
        val element = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return raw.trim('"')
        if (element is JsonObject) {
            return element["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        }
        return element.jsonPrimitive.contentOrNull.orEmpty()
    }

    private fun parseTextResult(raw: String, key: String): String? {
        val element = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return raw
        if (element is JsonObject) {
            return element[key]?.jsonPrimitive?.contentOrNull
        }
        return element.jsonPrimitive.contentOrNull
    }
}
