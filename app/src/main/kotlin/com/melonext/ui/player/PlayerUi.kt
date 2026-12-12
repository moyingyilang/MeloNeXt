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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.melonext.player.PlayerHub
import com.melonext.player.PlayerUiState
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
) {
    val song = state.song ?: return
    val c = JmTheme.colors

    GlassSurface(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.md),
        level = GlassLevel.Flyout,
        shape = jmShape(Radius.lg),
        onClick = onExpand,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            AsyncImage(
                model = song.picUrl,
                contentDescription = null,
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(Radius.sm)).background(c.surfaceSunken),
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
        }

        if (song == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("还没有在播放的歌", color = c.textTertiary)
            }
            return@Column
        }

        Spacer(Modifier.height(Spacing.lg))
        // 封面：圆角矩形 + 投影。半透明背景上投影会发灰，所以这里靠的是"封面本身的对比"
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

        if (state.error != null) {
            Text(
                text = state.error,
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
}
