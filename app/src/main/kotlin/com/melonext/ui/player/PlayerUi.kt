package com.melonext.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.melonext.data.download.Downloader
import com.melonext.player.PlayerHub
import com.melonext.player.PlayerUiState
import com.melonext.shared.model.Lyric
import com.melonext.source.SourceRegistry
import com.melonext.ui.components.AddToPlaylistDialog
import com.melonext.ui.components.GlassLevel
import com.melonext.ui.components.GlassSurface
import com.melonext.ui.theme.JmTheme
import com.melonext.ui.theme.Radius
import com.melonext.ui.theme.Spacing
import com.melonext.ui.theme.jmShape

/** `mm:ss`。时长未知（0）时显示 `--:--`。 */
fun formatDuration(ms: Long): String {
    if (ms <= 0) return "--:--"
    val total = ms / 1000
    val m = total / 60
    val s = total % 60
    return "%d:%02d".format(m, s)
}

/**
 * 迷你播放条：浮在底栏之上的一小块玻璃。
 *
 * 只在有歌时出现 —— 没在播的时候它占的位置会让底栏看起来悬空。
 * 点整体进播放页，右边的按钮各自独立响应（用 Row 里的 IconButton 而不是整块 clickable，
 * 避免点"下一首"却进了播放页）。
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    /** 经典版式：贴底、更矮、直角（与贴底标签栏连成一条）。 */
    compact: Boolean = false,
) {
    val song = state.song ?: return
    val c = JmTheme.colors

    GlassSurface(
        modifier = if (compact) {
            modifier.fillMaxWidth()
        } else {
            modifier.fillMaxWidth().padding(horizontal = Spacing.md)
        },
        level = GlassLevel.Flyout,
        shape = if (compact) androidx.compose.ui.graphics.RectangleShape else jmShape(Radius.lg),
        onClick = onExpand,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = if (compact) Spacing.xs else Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            AsyncImage(
                model = song.picUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(if (compact) 34.dp else 42.dp)
                    .clip(RoundedCornerShape(Radius.sm))
                    .background(c.surfaceSunken),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.singer,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.isBuffering) {
                com.melonext.ui.components.PulseDot(size = 10.dp)
            }
            IconButton(onClick = { PlayerHub.toggle() }) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                    tint = c.accent,
                )
            }
            IconButton(onClick = { PlayerHub.next() }) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = c.text)
            }
        }
    }
}

/**
 * 播放页。
 *
 * 布局是"封面当主角"：大封面 + 标题 + 进度 + 一排控件。玻璃在这里的作用不是装饰 ——
 * 背景已经是当前封面模糊后的颜色，玻璃卡片把它压成可读的层次。
 */
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    onCollapse: () -> Unit,
) {
    val song = state.song
    val c = JmTheme.colors

    // 歌词按需加载：切歌才请求一次，失败不影响播放（返回 null 即显示"暂无歌词"）
    var showLyrics by remember { mutableStateOf(false) }
    var addToPlaylist by remember { mutableStateOf(false) }
    val downloads by Downloader.records.collectAsStateWithLifecycle()
    val downloadProgress by Downloader.progress.collectAsStateWithLifecycle()
    val downloadErrors by Downloader.errors.collectAsStateWithLifecycle()
    var lyric by remember { mutableStateOf<Lyric?>(null) }
    LaunchedEffect(song?.uid) {
        lyric = null
        if (song != null) lyric = SourceRegistry.lyricFor(song)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCollapse) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "收起", tint = c.text)
            }
            Spacer(Modifier.weight(1f))
            if (song != null) {
                // 下载：已在本地就显示"已下载"，下载中显示百分比
                val progress = downloadProgress[song.uid]
                val done = downloads.any { it.uid == song.uid }
                when {
                    done -> Icon(
                        Icons.Rounded.DownloadDone,
                        contentDescription = "已下载",
                        tint = c.accent,
                        modifier = Modifier.padding(horizontal = 12.dp).size(22.dp),
                    )
                    progress != null -> Box(
                        modifier = Modifier.padding(horizontal = 12.dp).size(22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(
                            progress = { progress },
                            strokeWidth = 2.dp,
                            color = c.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    else -> IconButton(onClick = { Downloader.start(song) }) {
                        Icon(Icons.Rounded.Download, contentDescription = "下载", tint = c.textTertiary)
                    }
                }
                IconButton(onClick = { addToPlaylist = true }) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "收藏到歌单", tint = c.textTertiary)
                }
                IconButton(onClick = { showLyrics = !showLyrics }) {
                    Icon(
                        Icons.Rounded.Lyrics,
                        contentDescription = if (showLyrics) "显示封面" else "显示歌词",
                        tint = if (showLyrics) c.accent else c.textTertiary,
                    )
                }
            }
        }

        if (song == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("还没有在播放的歌", color = c.textTertiary)
            }
            return@Column
        }

        Spacer(Modifier.height(Spacing.lg))
        if (showLyrics) {
            // 歌词：不套卡片。歌词本身要有"浮在封面上"的通透感，
            // 再包一层玻璃会变成"歌词关在小盒子里"
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LyricsPanel(
                    lyric = lyric,
                    positionMs = state.position,
                    onSeek = { PlayerHub.seekTo(it) },
                )
            }
        } else {
            // 封面：圆角矩形。半透明背景上投影会发灰，所以层级靠封面自身的对比
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(jmShape(Radius.xl))
                    .background(c.surfaceSunken),
            ) {
                AsyncImage(
                    model = song.picUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
                // 底部渐变：让下沉的标题也能读
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0x66000000)),
                                startY = 1f,
                            ),
                        ),
                )
            }
        }

        Spacer(Modifier.height(Spacing.lg))
        Text(
            text = song.name,
            style = MaterialTheme.typography.titleLarge,
            color = c.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = song.singer,
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        val message = state.error ?: song?.uid?.let { downloadErrors[it] }
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = c.error,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }

        var dragging by remember { mutableStateOf<Float?>(null) }
        val duration = state.duration.coerceAtLeast(1)
        val position = dragging ?: state.position.toFloat()

        Slider(
            value = position.coerceIn(0f, duration.toFloat()),
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { PlayerHub.seekTo(it.toLong()) }
                dragging = null
            },
            colors = SliderDefaults.colors(
                thumbColor = c.accent,
                activeTrackColor = c.accent,
                inactiveTrackColor = c.stroke,
            ),
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(position.toLong()), style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
            Text(formatDuration(state.duration), style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { PlayerHub.setShuffle(!state.shuffle) }) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = "随机播放",
                    tint = if (state.shuffle) c.accent else c.textTertiary,
                )
            }
            IconButton(onClick = { PlayerHub.previous() }) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = c.text, modifier = Modifier.size(36.dp))
            }
            // 主按钮：实心强调色圆
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(c.accent)
                    .clickable { PlayerHub.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                    tint = c.accentFg,
                    modifier = Modifier.size(36.dp),
                )
            }
            IconButton(onClick = { PlayerHub.next() }) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = c.text, modifier = Modifier.size(36.dp))
            }
            IconButton(
                onClick = {
                    PlayerHub.setRepeatMode(
                        when (state.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        },
                    )
                },
            ) {
                Icon(
                    imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "循环模式",
                    tint = if (state.repeatMode == Player.REPEAT_MODE_OFF) c.textTertiary else c.accent,
                )
            }
        }
        Spacer(Modifier.height(Spacing.xxl))
    }

    if (addToPlaylist) {
        AddToPlaylistDialog(song = song, onDismiss = { addToPlaylist = false })
    }
}
