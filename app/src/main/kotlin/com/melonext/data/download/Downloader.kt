package com.melonext.data.download

import android.content.Context
import com.melonext.player.PlaybackResolver
import com.melonext.shared.model.Quality
import com.melonext.shared.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/** 一条下载记录。整首歌存下来，界面上不必再回音源查。 */
@Serializable
data class DownloadRecord(
    val uid: String,
    val song: Song,
    val fileName: String,
    val quality: String,
    val sizeBytes: Long = 0,
    val at: Long = System.currentTimeMillis(),
)

/**
 * 下载。
 *
 * 只做"**直链落盘**"这一件事，不碰系统 DownloadManager：
 *
 *  - 音源直链往往带时效与防盗链头（Referer/UA），交给系统下载器会 403；
 *  - 我们要在界面上显示进度（DownloadManager 的轮询很笨重）；
 *  - 下载完的文件要能被播放器按 `file://` 直接播。
 *
 * 文件放在 `filesDir/downloads`：不占用户可见目录、卸载即清；
 * 想导出到公共目录留到后面做（那需要 SAF 授权）。
 */
object Downloader {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    private val _records = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val records: StateFlow<List<DownloadRecord>> = _records.asStateFlow()

    /** uid → 0..1，仅下载中的任务在这里。 */
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors: StateFlow<Map<String, String>> = _errors.asStateFlow()

    private var dir: File? = null
    private var indexFile: File? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
    private var client: OkHttpClient = OkHttpClient()

    fun init(context: Context, httpClient: OkHttpClient) {
        val d = File(context.filesDir, "downloads").apply { mkdirs() }
        dir = d
        indexFile = File(d, "index.json")
        client = httpClient
        _records.value = runCatching {
            val f = indexFile!!
            if (f.exists()) json.decodeFromString(ListSerializer(DownloadRecord.serializer()), f.readText())
            else emptyList()
        }.getOrDefault(emptyList())
    }

    fun isDownloaded(uid: String): Boolean = _records.value.any { it.uid == uid }

    fun start(song: Song, quality: Quality = Quality.K320) {
        if (isDownloaded(song.uid) || jobs.containsKey(song.uid)) return
        val d = dir ?: return
        _errors.value = _errors.value - song.uid

        val job = scope.launch {
            try {
                // 解析要发网络请求，可能失败（没装音源脚本时就是这里失败）
                val resolved = PlaybackResolver.resolveSong(song, quality)
                val request = Request.Builder()
                    .url(resolved.url)
                    .header("User-Agent", com.melonext.data.net.Http.USER_AGENT)
                    .apply { resolved.headers.forEach { (k, v) -> header(k, v) } }
                    .build()

                val ext = guessExtension(resolved.url)
                val fileName = "${song.uid.replace(':', '_')}.$ext"
                val target = File(d, fileName)
                val tmp = File(d, "$fileName.part")

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
                    val body = response.body
                    val total = body.contentLength()
                    body.byteStream().use { input ->
                        tmp.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var written = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                written += read
                                if (total > 0) {
                                    if (written % (256 * 1024) < buffer.size) {
                                        _progress.value = _progress.value + (song.uid to (written.toFloat() / total))
                                    }
                                }
                            }
                            if (written == 0L) throw IllegalStateException("下载到 0 字节")
                        }
                    }
                }
                if (!tmp.renameTo(target)) {
                    target.writeBytes(tmp.readBytes())
                    tmp.delete()
                }

                val record = DownloadRecord(
                    uid = song.uid,
                    song = song,
                    fileName = fileName,
                    quality = resolved.quality.label,
                    sizeBytes = target.length(),
                )
                _records.value = _records.value.filterNot { it.uid == song.uid } + record
                persist()
            } catch (e: Throwable) {
                _errors.value = _errors.value + (song.uid to (e.message ?: "下载失败"))
                File(d, "${song.uid.replace(':', '_')}.$quality.part").delete()
            } finally {
                _progress.value = _progress.value - song.uid
                jobs.remove(song.uid)
            }
        }
        jobs[song.uid] = job
    }

    fun cancel(uid: String) {
        jobs.remove(uid)?.cancel()
        _progress.value = _progress.value - uid
        dir?.listFiles()?.filter { it.name.startsWith(uid.replace(':', '_')) && it.name.endsWith(".part") }
            ?.forEach { it.delete() }
    }

    fun delete(uid: String) {
        val record = _records.value.firstOrNull { it.uid == uid } ?: return
        dir?.let { File(it, record.fileName).delete() }
        _records.value = _records.value.filterNot { it.uid == uid }
        persist()
    }

    /** 下载好的歌在本地文件里的绝对路径。 */
    fun localPath(uid: String): String? {
        val record = _records.value.firstOrNull { it.uid == uid } ?: return null
        val f = dir?.let { File(it, record.fileName) } ?: return null
        return f.takeIf { it.exists() }?.absolutePath
    }

    /** 把下载记录转成可播放的本地歌曲（source 标记为 [SOURCE_LOCAL_FILE]）。 */
    fun toPlayable(record: DownloadRecord): Song {
        val path = localPath(record.uid) ?: return record.song
        return record.song.copy(
            source = SOURCE_LOCAL_FILE,
            extra = kotlinx.serialization.json.buildJsonObject {
                put("path", path)
            },
        )
    }

    private fun persist() {
        val f = indexFile ?: return
        val snapshot = _records.value
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    f.writeText(json.encodeToString(ListSerializer(DownloadRecord.serializer()), snapshot))
                }
            }
        }
    }

    private fun guessExtension(url: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".flac") -> "flac"
            path.endsWith(".m4a") -> "m4a"
            path.endsWith(".aac") -> "aac"
            path.endsWith(".ogg") -> "ogg"
            path.endsWith(".wav") -> "wav"
            else -> "mp3"
        }
    }

    /** 本地文件的音源标记 —— 播放时不再走网络解析。 */
    const val SOURCE_LOCAL_FILE = "file"
}
