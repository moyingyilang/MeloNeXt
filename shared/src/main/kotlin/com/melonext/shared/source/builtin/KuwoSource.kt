package com.melonext.shared.source.builtin

import com.melonext.shared.model.Lyric
import com.melonext.shared.model.LyricLine
import com.melonext.shared.model.Quality
import com.melonext.shared.model.SearchPage
import com.melonext.shared.model.Song
import com.melonext.shared.model.SongUrl
import com.melonext.shared.net.decodeHtml
import com.melonext.shared.net.getText
import com.melonext.shared.net.urlEncode
import com.melonext.shared.source.MusicSource
import com.melonext.shared.source.SourceAction
import com.melonext.shared.source.SourceException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import kotlin.math.roundToLong

/**
 * 内置音源：酷我。
 *
 * **注意它不提供播放地址。** 这不是省事，而是 lx 生态的现状：官方的内置音源早就只
 * 保留了搜索/歌词/榜单这些"元数据"，真正解析播放直链的部分全靠用户装的音源脚本
 * （LX Music 桌面版与移动版都是如此）。所以这里 [musicUrl] 直接抛出一个**可操作**的错误，
 * 让界面能提示"去设置里导入音源脚本"。
 *
 * 接口与参数取自 lx-music-mobile 的 `src/utils/musicSdk/kw`（Apache-2.0），
 * 用 Kotlin 重写，见 CREDITS.md。
 */
class KuwoSource(private val client: OkHttpClient) : MusicSource {

    override val id: String = "kw"
    override val name: String = "酷我音乐"
    override val qualitys: List<Quality> = listOf(Quality.K128, Quality.K320, Quality.FLAC, Quality.FLAC24)
    override val actions: Set<SourceAction> = setOf(SourceAction.Search, SourceAction.Lyric, SourceAction.Pic)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    /** 接口里 `bitrate` 到音质档位的对应关系（与 lx 的实现一致）。 */
    private val qualityByBitrate = mapOf(
        "4000" to Quality.FLAC24,
        "2000" to Quality.FLAC,
        "320" to Quality.K320,
        "128" to Quality.K128,
    )

    private val minfoRegex = Regex("""level:(\w+),bitrate:(\d+),format:(\w+),size:([\w.]+)""")

    override suspend fun search(keyword: String, page: Int, limit: Int): SearchPage {
        val url = "http://search.kuwo.cn/r.s?client=kt&all=${urlEncode(keyword)}" +
            "&pn=${(page - 1).coerceAtLeast(0)}&rn=$limit&uid=794762570" +
            "&ver=kwplayer_ar_9.2.2.1&vipver=1&show_copyright_off=1&newver=1" +
            "&ft=music&cluster=0&strategy=2012&encoding=utf8&rformat=json&vermerge=1&mobi=1&issubtitle=1"

        val body = try {
            client.getText(url)
        } catch (e: Exception) {
            throw SourceException("酷我搜索失败：${e.message}", e)
        }

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrElse {
            throw SourceException("酷我搜索返回了无法解析的内容")
        }
        val total = root["TOTAL"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
        val list = root["abslist"]?.jsonArray ?: return SearchPage(total = total, source = id)

        val songs = list.mapNotNull { element ->
            val info = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            fun field(vararg keys: String): String = keys.firstNotNullOfOrNull { key ->
                info[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            } ?: ""

            val musicRid = field("MUSICRID", "DC_TARGETID")
            val songId = musicRid.removePrefix("MUSIC_")
            if (songId.isBlank()) return@mapNotNull null

            val duration = field("DURATION").toLongOrNull() ?: 0L
            val minfo = field("N_MINFO", "MINFO")
            val qualities = minfoRegex.findAll(minfo)
                .mapNotNull { m -> qualityByBitrate[m.groupValues[2]] }
                .distinct()
                .toList()

            Song(
                id = songId,
                name = decodeHtml(field("SONGNAME")),
                singer = decodeHtml(field("ARTIST")).replace("&", "、"),
                albumId = field("ALBUMID").ifBlank { null },
                albumName = decodeHtml(field("ALBUM")).ifBlank { null },
                picUrl = null,
                duration = duration * 1000,
                source = id,
                qualitys = qualities.ifEmpty { listOf(Quality.K128, Quality.K320) },
                extra = buildJsonObject {
                    put("songmid", songId)
                    put("rid", songId)
                    put("durationSec", duration)
                },
            )
        }

        return SearchPage(
            list = songs,
            limit = limit,
            total = total,
            source = id,
        )
    }

    override suspend fun musicUrl(song: Song, quality: Quality): SongUrl {
        throw SourceException("酷我需要「音源脚本」才能解析播放地址：设置 → 音源脚本 → 导入")
    }

    /**
     * 歌词：`songinfoandlrc` 返回的是 `{time: "12.34", lineLyric: "..."}` 列表，
     * 翻译行与原文行**共用同一个时间**（靠后的那条是翻译）—— 这与标准 LRC 同一时间戳
     * 出现两次的约定一致，所以直接在这里按时间对齐。
     */
    override suspend fun lyric(song: Song): Lyric? {
        val body = runCatching {
            client.getText("http://m.kuwo.cn/newh5/singles/songinfoandlrc?musicId=${song.id}")
        }.getOrNull() ?: return null

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val data = root["data"]?.jsonObject ?: return null
        val rawList = data["lrclist"]?.jsonArray ?: return null

        val entries = rawList.mapNotNull { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            val timeSec = obj["time"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: return@mapNotNull null
            val text = obj["lineLyric"]?.jsonPrimitive?.contentOrNull.orEmpty()
            (timeSec * 1000).roundToLong() to decodeHtml(text)
        }.sortedBy { it.first }

        if (entries.isEmpty()) return null

        val lines = ArrayList<LyricLine>(entries.size)
        val translation = ArrayList<LyricLine>(entries.size)
        var lastTime = Long.MIN_VALUE
        for ((time, text) in entries) {
            if (time == lastTime) {
                translation += LyricLine(time, text)
            } else {
                lines += LyricLine(time, text)
                lastTime = time
            }
        }
        // 行的时长 = 下一行起点，最后一行给 3 秒
        val timed = lines.mapIndexed { i, line ->
            val next = lines.getOrNull(i + 1)?.time
            line.copy(duration = if (next != null) (next - line.time).coerceAtLeast(0) else 3_000)
        }
        return Lyric(lines = timed, translation = translation, raw = body)
    }

    /**
     * 热搜词。
     *
     * 酷我这份接口返回的是 `{status, tagvalue: [{key: "歌名"}]}`，是**词**而不是歌，
     * 所以它只用于"发现页给几个可点的搜索词"。
     */
    override suspend fun hotSearch(): List<String> {
        val body = runCatching {
            client.getText(
                "http://hotword.kuwo.cn/hotword.s?prod=kwplayer_ar_9.3.0.1&corp=kuwo&newver=2" +
                    "&vipver=9.3.0.1&source=kwplayer_ar_9.3.0.1_40.apk&p2p=1&notrace=0&uid=0" +
                    "&plat=kwplayer_ar&rformat=json&encoding=utf8&tabid=1",
                headers = mapOf("User-Agent" to "Dalvik/2.1.0 (Linux; U; Android 9;)"),
            )
        }.getOrNull() ?: return emptyList()

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        if (root["status"]?.jsonPrimitive?.contentOrNull != "ok") return emptyList()
        val list = root["tagvalue"]?.jsonArray ?: return emptyList()
        return list.mapNotNull { element ->
            runCatching { element.jsonObject["key"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        }.filter { it.isNotBlank() }.take(20)
    }

    override suspend fun pic(song: Song): String? {
        val body = runCatching {
            client.getText(
                "http://artistpicserver.kuwo.cn/pic.web?corp=kuwo&type=rid_pic&pictype=500&size=500&rid=${song.id}",
            )
        }.getOrNull() ?: return song.picUrl
        return body.trim().takeIf { it.startsWith("http") } ?: song.picUrl
    }
}
