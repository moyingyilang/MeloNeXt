package com.melonext.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melonext.data.prefs.SettingsStore
import com.melonext.data.prefs.ThemeMode
import com.melonext.ui.components.AmbientBackdrop
import com.melonext.ui.components.GlassHost
import com.melonext.ui.components.glassSource
import com.melonext.ui.components.rememberGlassState
import com.melonext.ui.theme.JmTheme
import com.melonext.ui.theme.ThemeStyle

/**
 * 应用根：把「设置」翻译成「主题参数」，再挂上环境底。
 *
 * 三层顺序是有讲究的：
 *
 *  1. [JmTheme] 最先：后面所有 Surface 都要读它的令牌；
 *  2. [LocalWallpaper] 次之：背景与玻璃材质的判断都读它；
 *  3. [AmbientBackdrop] 最后：它是**底**，内容与玻璃浮在它上面。
 *
 * 玻璃的采样源（haze 的 [glassSource]）只挂在**内容区**上，底栏/播放条留在采样源之外 ——
 * 否则玻璃会采样到自己，表现为「栏里的模糊把栏自己也糊进去」。
 */
@Composable
fun AppRoot() {
    val settings by SettingsStore.state.collectAsStateWithLifecycle()

    val dark = when (ThemeMode.valueOf(settings.themeMode)) {
        ThemeMode.Auto -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    // 背景：默认跟随当前封面（还没播歌时退化成主题渐变）。
    val wallpaper = settings.toWallpaper()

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

/**
 * 让白色/黑色系统栏图标跟着主题走。
 *
 * 放在这里而不是 MainActivity：深浅色是设置里给的，Activity 只负责挂 Compose。
 */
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
