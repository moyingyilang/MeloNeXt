package com.melonext.ui

import com.melonext.data.prefs.AppSettings

/**
 * 设置 → 背景配置。
 *
 * 这一层特意做成纯函数（不读播放状态）：等播放器接上之后，
 * `Cover` 那一档由外层把「当前封面 url」塞进来，这里只负责规则。
 */
fun AppSettings.toWallpaper(currentCover: String? = null): Wallpaper {
    val mode = runCatching { WallpaperMode.valueOf(backdropMode) }.getOrDefault(WallpaperMode.Gradient)
    val url = when (mode) {
        WallpaperMode.Cover -> currentCover
        WallpaperMode.Image -> backdropUrl
        else -> null
    }
    return Wallpaper(
        mode = mode,
        url = url,
        solidColor = backdropSolid,
        blur = backdropBlur,
        dim = backdropDim,
    )
}
