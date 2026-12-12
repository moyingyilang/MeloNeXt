package com.melonext.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 「均衡器」加载动效：三根跳动的竖条。
 *
 * 替换掉 JMNeXt 那个 266KB 的经典 GIF：一个加载图标不值得占这么多安装体积，
 * 而且 GIF 不会跟随主题色。这里是纯 Compose 绘制（Canvas + 帧驱动），
 * 颜色跟着强调色走，音乐应用也该用这个意象而不是漫画里的圈。
 *
 * 三根条各自的相位错开 60°，看起来是"在跳"而不是"在闪"。
 */
@Composable
fun MusicWaveLoading(
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    size: Dp = 36.dp,
) {
    val tint = if (color == Color.Unspecified) {
        com.melonext.ui.theme.JmTheme.colors.accent
    } else {
        color
    }
    // 用一个帧驱动的相位：写动画时用 animateFloatAsState 做不了"无限循环 + 三角波"，
    // 直接用 withFrameNanos 更直白，也不依赖动画时长。
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                phase = ((now - start) / 1_000_000_000f) % 1f
            }
        }
    }

    Canvas(modifier.size(size)) {
        val barWidth = this.size.width * 0.16f
        val gap = this.size.width * 0.10f
        val totalW = barWidth * 3 + gap * 2
        val left = (this.size.width - totalW) / 2f
        val minH = this.size.height * 0.18f
        val maxH = this.size.height
        for (i in 0 until 3) {
            val p = (phase * 2f + i * 0.2f) % 1f
            // 三角波：0→1→0，比 sin 的观感更"跳"
            val tri = abs(p * 2f - 1f)
            val h = minH + (maxH - minH) * (0.25f + 0.75f * tri)
            val x = left + i * (barWidth + gap)
            drawRoundRect(
                color = tint.copy(alpha = 0.55f + 0.45f * tri),
                topLeft = Offset(x, (this.size.height - h) / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

/** 竖屏/横屏无关的圆点脉冲，用于"正在缓冲"这类更轻的状态。 */
@Composable
fun PulseDot(
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    size: Dp = 8.dp,
) {
    val tint = if (color == Color.Unspecified) com.melonext.ui.theme.JmTheme.colors.accent else color
    var scale by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { now ->
                val t = ((now / 1_000_000_000f) % 1.2f) / 1.2f
                scale = 0.6f + 0.4f * (sin(t * PI.toFloat()) * 0.5f + 0.5f)
            }
        }
    }
    Canvas(modifier.size(size)) {
        drawCircle(color = tint.copy(alpha = scale), radius = this.size.minDimension / 2f * scale)
    }
}
