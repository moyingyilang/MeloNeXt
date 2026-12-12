package com.melonext.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 背景「壁纸」。
 *
 * 与 JMNeXt 的区别在语义：那是阅读器，壁纸是用户自己挑的图片；
 * 这是播放器，**主背景应该是正在播放的封面**（[WallpaperMode.Cover]）——
 * 封面色即屏色，玻璃才有真东西可采样，莫奈取色也才有意义。
 */
enum class WallpaperMode {
    /** 主题渐变（默认）：不依赖任何图片，零请求。 */
    Gradient,
    /** 纯色：用户指定的颜色，没有就用主题底色。 */
    Solid,
    /** 用户自己的图片。 */
    Image,
    /** 当前播放曲目的封面（模糊后当底）。 */
    Cover,
}

/**
 * 一份背景配置。
 *
 * @param url 图片地址（[WallpaperMode.Image] 时是用户选的图，[WallpaperMode.Cover] 时是封面）
 * @param solidColor 0xRRGGBB（或 0 = 跟随主题）
 * @param blur 磨砂半径（dp）。**0 = 用户要求清晰**，风格无权覆盖（JMNeXt 踩过这个坑）
 * @param dim 额外压暗 0..1
 */
data class Wallpaper(
    val mode: WallpaperMode = WallpaperMode.Gradient,
    val url: String? = null,
    val solidColor: Long = 0,
    val blur: Int = 24,
    val dim: Float = 0.12f,
) {
    /** 是否要画图片层。纯色/渐变除外。 */
    val showsImage: Boolean
        get() = url != null &&
            (mode == WallpaperMode.Image || mode == WallpaperMode.Cover)
}

/** 当前背景配置。默认渐变：冷启动时不会因为等封面而闪一下。 */
val LocalWallpaper = staticCompositionLocalOf { Wallpaper() }
