package com.melonext.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.melonext.shared.model.Song
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 播放界面要显示的一切。 */
data class PlayerUiState(
    val connected: Boolean = false,
    val song: Song? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val position: Long = 0,
    val duration: Long = 0,
    val queue: List<Song> = emptyList(),
    val index: Int = -1,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val shuffle: Boolean = false,
    val error: String? = null,
)

/**
 * 界面与播放服务之间的唯一通道。
 *
 * 用 [MediaController] 而不是把 ExoPlayer 设成全局变量：
 * 控制器是**可以被系统复活的代理**（服务被杀后重建会自动重连），
 * 而直接持有 ExoPlayer 会在"服务重启"之后拿到一个已经 release 的对象。
 */
object PlayerHub {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var scope: CoroutineScope? = null
    private var ticker: Job? = null

    /** 队列在这里留一份：MediaItem 只带 extras，界面要拿完整的 Song 列表。 */
    private var songs: List<Song> = emptyList()

    /** 幂等：重复调用不会重复建控制器。 */
    fun connect(context: Context) {
        if (controller != null) return
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { c ->
                        controller = c
                        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                        c.addListener(object : Player.Listener {
                            override fun onEvents(player: Player, events: Player.Events) {
                                sync(player)
                            }

                            override fun onPlayerError(error: PlaybackException) {
                                _state.value = _state.value.copy(
                                    error = error.localizedMessage ?: "播放失败",
                                    isPlaying = false,
                                )
                            }
                        })
                        // 控制器可能已有上一次的队列（服务没死），先把地址补齐
                        songs = (0 until c.mediaItemCount).mapNotNull { i ->
                            SongExtras.fromBundle(c.getMediaItemAt(i).mediaMetadata.extras)
                        }
                        sync(c)
                        startTicker(c)
                    }
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    fun release() {
        ticker?.cancel()
        controller?.release()
        controller = null
    }

    /** 播放一个队列。[startIndex] 越界时从 0 开始。 */
    fun playQueue(list: List<Song>, startIndex: Int = 0) {
        val c = controller ?: return
        if (list.isEmpty()) return
        songs = list
        list.forEach { SongRegistry.put(it) }
        val items = list.map { it.toMediaItem() }
        val start = startIndex.coerceIn(0, list.lastIndex)
        c.setMediaItems(items, start, 0L)
        c.prepare()
        c.play()
        _state.value = _state.value.copy(queue = list, index = start, error = null)
    }

    /** 当前队列之后追加（"下一首播放"用）。 */
    fun enqueueNext(song: Song) {
        val c = controller ?: return
        SongRegistry.put(song)
        val at = (c.currentMediaItemIndex + 1).coerceIn(0, c.mediaItemCount)
        c.addMediaItem(at, song.toMediaItem())
        songs = songs.toMutableList().apply { add(at, song) }
        _state.value = _state.value.copy(queue = songs)
    }

    fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() {
        val c = controller ?: return
        if (c.hasNextMediaItem()) c.seekToNextMediaItem() else c.seekTo(0, 0)
    }

    fun previous() {
        val c = controller ?: return
        // 「上一首」在播了几秒之后应该是「重头播当前这首」，与主流播放器一致
        if (c.currentPosition > 3_000) c.seekTo(0) else if (c.hasPreviousMediaItem()) c.seekToPreviousMediaItem()
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms.coerceAtLeast(0))
    }

    fun setRepeatMode(mode: Int) {
        controller?.repeatMode = mode
    }

    fun setShuffle(on: Boolean) {
        controller?.shuffleModeEnabled = on
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    private fun sync(player: Player) {
        val item = player.currentMediaItem
        val song = SongExtras.fromBundle(item?.mediaMetadata?.extras)
        val dur = player.duration.takeIf { it > 0 } ?: song?.duration ?: 0
        _state.value = PlayerUiState(
            connected = true,
            song = song,
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            position = player.currentPosition.coerceAtLeast(0),
            duration = dur,
            queue = songs.ifEmpty {
                (0 until player.mediaItemCount).mapNotNull {
                    SongExtras.fromBundle(player.getMediaItemAt(it).mediaMetadata.extras)
                }
            },
            index = player.currentMediaItemIndex,
            repeatMode = player.repeatMode,
            shuffle = player.shuffleModeEnabled,
            error = _state.value.error.takeIf { player.playbackState != Player.STATE_IDLE },
        )
    }

    /**
     * 进度条每帧读一次播放器太贵，500ms 一次足够 —— 界面上显示的是 `mm:ss`，
     * 秒级的跳动用更细的采样也看不出来。
     */
    private fun startTicker(c: MediaController) {
        ticker?.cancel()
        ticker = scope?.launch {
            while (true) {
                if (c.isPlaying) {
                    _state.value = _state.value.copy(position = c.currentPosition.coerceAtLeast(0))
                }
                delay(500)
            }
        }
    }
}

/** Song → MediaItem：uri 是占位符（真正地址在播放那一刻解析），extras 带上整首歌。 */
fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(uid)
    .setUri(playbackUri())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(name)
            .setArtist(singer)
            .setAlbumTitle(albumName)
            .setArtworkUri(picUrl?.let { android.net.Uri.parse(it) })
            .setExtras(SongExtras.toBundle(this))
            .build(),
    )
    .build()

/**
 * 播放用的 uri。
 *
 * 下载好的歌是**本地文件**：直接给 `file://`，别让它再走一遍"解析直链"。
 * 其余的歌给 `melonext://song/<uid>` 占位，由 DataSource 在 open 时解析。
 */
private fun Song.playbackUri(): String {
    if (source == com.melonext.data.download.Downloader.SOURCE_LOCAL_FILE) {
        val path = extra?.get("path")?.jsonPrimitive?.contentOrNull
        if (!path.isNullOrBlank()) return android.net.Uri.fromFile(java.io.File(path)).toString()
    }
    return SongRegistry.uriFor(this)
}
