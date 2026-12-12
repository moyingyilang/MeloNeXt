package com.melonext.data.playlist

import android.content.Context
import com.melonext.shared.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** 一个歌单。歌曲整条存下来：即使音源换了，歌单里依然能显示歌名与歌手。 */
@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val songs: List<Song> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * 歌单存储。
 *
 * 为什么用 JSON 文件而不是 Room：歌单总量是"几十个歌单、几千首歌"这个量级，
 * 整份读进内存再写回完全够用；换来的是**没有注解处理器、没有 schema 迁移**，
 * 桌面端也能原样复用（Room 得为每个平台各跑一遍 KSP）。
 *
 * 写盘策略与设置一致：先写临时文件再 rename，避免中途被杀留下半个 JSON。
 */
object PlaylistStore {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val _state = MutableStateFlow<List<Playlist>>(emptyList())
    val state: StateFlow<List<Playlist>> = _state.asStateFlow()

    private var file: File? = null
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    fun init(context: Context) {
        val f = File(context.filesDir, "playlists.json")
        file = f
        _state.value = runCatching {
            if (f.exists()) json.decodeFromString(ListSerializer(Playlist.serializer()), f.readText())
            else emptyList()
        }.getOrDefault(emptyList())
    }

    fun create(name: String): Playlist {
        val playlist = Playlist(
            id = "pl-" + System.currentTimeMillis().toString(36),
            name = name.ifBlank { "未命名歌单" },
        )
        update { it + playlist }
        return playlist
    }

    fun delete(id: String) = update { list -> list.filterNot { it.id == id } }

    fun rename(id: String, name: String) = update { list ->
        list.map { if (it.id == id) it.copy(name = name.ifBlank { it.name }) else it }
    }

    /** 加一首歌。已经在里面就返回 false（界面据此提示"已在歌单"）。 */
    fun addSong(playlistId: String, song: Song): Boolean {
        val playlist = _state.value.firstOrNull { it.id == playlistId } ?: return false
        if (playlist.songs.any { it.uid == song.uid }) return false
        update { list ->
            list.map { if (it.id == playlistId) it.copy(songs = it.songs + song) else it }
        }
        return true
    }

    fun removeSong(playlistId: String, uid: String) = update { list ->
        list.map { p ->
            if (p.id == playlistId) p.copy(songs = p.songs.filterNot { it.uid == uid }) else p
        }
    }

    fun moveSong(playlistId: String, from: Int, to: Int) = update { list ->
        list.map { p ->
            if (p.id != playlistId) return@map p
            val mutable = p.songs.toMutableList()
            if (from !in mutable.indices || to !in mutable.indices) return@map p
            mutable.add(to, mutable.removeAt(from))
            p.copy(songs = mutable)
        }
    }

    private fun update(transform: (List<Playlist>) -> List<Playlist>) {
        _state.value = transform(_state.value)
        persist()
    }

    private fun persist() {
        val f = file ?: return
        val snapshot = _state.value
        writeScope.launch {
            runCatching {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(json.encodeToString(ListSerializer(Playlist.serializer()), snapshot))
                if (!tmp.renameTo(f)) {
                    f.writeText(tmp.readText())
                    tmp.delete()
                }
            }
        }
    }
}
