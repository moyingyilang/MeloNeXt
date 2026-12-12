package com.melonext.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melonext.data.prefs.SettingsStore
import com.melonext.data.prefs.ThemeMode
import com.melonext.player.PlayerHub
import com.melonext.ui.components.AmbientBackdrop
import com.melonext.ui.theme.JmTheme
import com.melonext.ui.theme.ThemeStyle

/**
 * 应用根：把「设置 + 正在播放的歌」翻译成「主题参数」，再挂上环境底。
 *
 * 三层顺序有讲究：
 *  1. [JmTheme] 最先：后面所有 Surface 都要读它的令牌；
 *  2. [LocalWallpaper] 次之：背景与玻璃材质的判断都读它；
 *  3. [AmbientBackdrop] 最后：它是**底**，内容与玻璃浮在它上面。
 */
@Composable
fun AppRoot() {
    val settings by SettingsStore.state.collectAsStateWithLifecycle()
    val player by PlayerHub.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // 连接播放服务。放在这里而不是 Activity：换 Activity（如旋转）不该重建控制器，
    // PlayerHub.connect 是幂等的。
    LaunchedEffect(Unit) { PlayerHub.connect(context) }

    // 宽容解析：设置文件被手改坏（或枚举改名）时退回"跟随系统"，而不是让应用起不来
    val dark = when (
        runCatching { ThemeMode.valueOf(settings.themeMode) }.getOrDefault(ThemeMode.Auto)
    ) {
        ThemeMode.Auto -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    // 背景跟随**当前播放的封面**（还没播歌时自然退化成主题渐变）。
    val wallpaper = settings.toWallpaper(currentCover = player.song?.picUrl)

    SystemBarsEffect(dark)

    JmTheme(
        darkTheme = dark,
        dynamicColor = settings.dynamicColor,
        style = ThemeStyle.fromName(settings.style),
        options = settings.toUiOptions(),
    ) {
        CompositionLocalProvider(LocalWallpaper provides wallpaper) {
            AmbientBackdrop {
                AppShell()
            }
        }
    }
}

/** 让系统栏图标跟着主题走（深浅色来自设置，而不是系统）。 */
@Composable
internal fun SystemBarsEffect(dark: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(dark) {
        val window = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        window.statusBarColor = Color.Transparent.toArgbCompat()
        window.navigationBarColor = Color.Transparent.toArgbCompat()
    }
}

private fun Color.toArgbCompat(): Int = android.graphics.Color.argb(
    (alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt(),
)
