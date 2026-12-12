package com.melonext.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.melonext.ui.components.GlassQuality
import com.melonext.ui.components.LoadingAnim
import com.melonext.ui.theme.MotionStyle

/**
 * 一组**可选外观行为**。
 *
 * 集中成一个 data class 而不是散落的参数：这些开关会同时被导航、表面绘制、环境底、
 * 文字排版读到，挨个往下传会变成「每加一个开关就改十个函数签名」。
 *
 * 默认值一律取「不改变基准外观」的那一档。
 */
data class UiOptions(
    /** 悬浮底栏：底栏变成浮在内容之上的胶囊，而不是贴底的一条。 */
    val floatingBottomBar: Boolean = true,
    /** 莫奈取色套用到模糊：用动态取色派生的色相给模糊层上色。 */
    val monetBlur: Boolean = false,
    /**
     * 通透模式：玻璃不再覆盖底色，只留模糊与描边。
     *
     * 代价是文字直接压在背景上，所以这一档会同时给文字加反色柔光
     * （见 [com.melonext.ui.theme.JmTheme]）。
     */
    val ultraTranslucent: Boolean = false,
    /** 预测性返回手势（Android 13+）：返回时页面跟手退后。 */
    val predictiveBack: Boolean = false,
    /** 动效性格（标准 / Plasma / HyperOS）。 */
    val motionStyle: MotionStyle = MotionStyle.Default,
    /** 玻璃质量：真实背景模糊每帧采样背后像素，按机器性能取舍。 */
    val glassQuality: GlassQuality = GlassQuality.Medium,
    /** 加载指示器样式。 */
    val loadingAnim: LoadingAnim = LoadingAnim.Classic,
    /**
     * 界面版式。本应用两套并列可切：
     *  - [UiLayout.Bento]：JMNeXt 那套（大封面、玻璃卡片、悬浮胶囊底栏）
     *  - [UiLayout.Classic]：lx-music 那套（紧凑列表、贴底标签栏）
     */
    val uiLayout: UiLayout = UiLayout.Bento,
)

/** 界面版式：JMNeXt 外观 / lx 经典。 */
enum class UiLayout { Bento, Classic }

/** 当前生效的可选开关。拿不到时用全默认值 —— 这些开关不该让界面崩掉。 */
val LocalUiOptions = staticCompositionLocalOf { UiOptions() }

/**
 * 底部栏给内容预留的高度（0 = 当前页面没有底栏）。
 *
 * 有底栏时内容**不**被挤出屏幕，而是从底栏**后面**穿过去 —— 这才是「悬浮」。
 * 代价落在页面身上：列表要把这段高度加进 `contentPadding`，
 * 否则最后一条会被永久压在胶囊下面。
 */
val LocalBottomBarInset = staticCompositionLocalOf { 0.dp }
