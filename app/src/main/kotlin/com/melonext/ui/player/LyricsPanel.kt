package com.melonext.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melonext.shared.model.Lyric
import com.melonext.shared.model.LyricLine
import com.melonext.ui.theme.JmTheme
import com.melonext.ui.theme.Spacing

/**
 * 歌词面板：随播放进度滚动的 LRC 视图。
 *
 * 三个细节决定它"像不像成品"：
 *
 *  1. **当前行用二分查找**：歌词动辄上百行，每 500ms 线性扫一遍会随歌长变慢；
 *  2. **自动滚动要让位给用户**：手动拖动期间暂停跟随（否则刚滑上去就被拽回来），
 *     松手后恢复；
 *  3. **点某一行跳转**：比拖进度条精确，也是歌词页最常用的小功能。
 */
@Composable
fun LyricsPanel(
    lyric: Lyric?,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = JmTheme.colors
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()

    if (lyric == null || lyric.isEmpty) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "暂无歌词",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textTertiary,
            )
        }
        return
    }

    val lines = lyric.lines
    val current = remember(lines, positionMs) { currentLineIndex(lines, positionMs) }
    val transMap = remember(lyric) { lyric.translation.associate { it.time to it.text } }

    // 自动跟随：用户拖动期间不抢滚动
    LaunchedEffect(current, dragged) {
        if (current < 0 || dragged) return@LaunchedEffect
        // 留两行上下文，视线不用一直盯着屏幕正中
        listState.animateScrollToItem((current - 2).coerceAtLeast(0))
    }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(vertical = 96.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(lines) { index, line ->
                val active = index == current
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeek(line.time) }
                        .padding(horizontal = Spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = line.text.ifBlank { "♪" },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = if (active) 18.sp else 15.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        // 未到的行用次要色而不是压暗到底：整页仍然能读
                        color = when {
                            active -> c.accent
                            index < current -> c.textTertiary
                            else -> c.textSecondary
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    transMap[line.time]?.takeIf { it.isNotBlank() }?.let { trans ->
                        Text(
                            text = trans,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (active) c.accent.copy(alpha = 0.82f) else c.textTertiary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
            }
        }

        // 上下渐隐：让滚出视野的行淡出，而不是被硬切在边缘。
        // 用透明黑而不是主题色 —— 背景是封面模糊，主题色会在封面上显出一块脏底。
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x59000000), Color.Transparent),
                    ),
                ),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0x59000000)),
                    ),
                ),
        )
    }
}

/** 二分找"当前应该高亮的那一行"。返回 -1 表示还没到第一行。 */
internal fun currentLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    if (positionMs < lines.first().time) return -1
    var lo = 0
    var hi = lines.lastIndex
    var result = 0
    while (lo <= hi) {
        val mid = (lo + hi) / 2
        if (lines[mid].time <= positionMs) {
            result = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return result
}
