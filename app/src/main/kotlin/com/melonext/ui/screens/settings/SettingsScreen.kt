package com.melonext.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melonext.R
import com.melonext.data.prefs.SettingsStore
import com.melonext.data.prefs.ThemeMode
import com.melonext.ui.LocalUiOptions
import com.melonext.ui.UiLayout
import com.melonext.ui.WallpaperMode
import com.melonext.ui.components.GlassTopBar
import com.melonext.ui.components.JmSectionCard
import com.melonext.ui.components.JmSegmentedPills
import com.melonext.ui.components.GlassQuality
import com.melonext.ui.theme.JmTheme
import com.melonext.ui.theme.MotionStyle
import com.melonext.ui.theme.ThemeStyle

/**
 * 外观设置。
 *
 * 这一页是「各类外观」的总开关：四套表面工艺 × 深浅色 × 动态取色 × 玻璃质量 ×
 * 动效性格 × 界面版式 × 背景来源。所有改动立即生效（设置存在 StateFlow 里，
 * 主题在上层重组），不需要"重启应用"。
 */
@Composable
fun SettingsScreen() {
    val s by SettingsStore.state.collectAsStateWithLifecycle()
    val c = JmTheme.colors

    Column(Modifier.fillMaxSize()) {
        GlassTopBar(title = "我的")

        LazyColumn(
            // 底部给悬浮底栏留位置：内容从它后面穿过去，最后一条不能被永久压住
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                JmSectionCard("表面工艺") {
                    Text(
                        text = "同一款应用的几种做法：圆角、材质、描边、动效都不一样。",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                    )
                    ThemeStyle.entries.forEach { style ->
                        StyleRow(
                            style = style,
                            selected = ThemeStyle.fromName(s.style) == style,
                        ) {
                            SettingsStore.update { it.copy(style = style.name) }
                        }
                    }
                }
            }

            item {
                JmSectionCard("配色") {
                    JmSegmentedPills(
                        options = listOf("跟随系统", "浅色", "深色"),
                        selected = when (ThemeMode.valueOf(s.themeMode)) {
                            ThemeMode.Auto -> 0
                            ThemeMode.Light -> 1
                            ThemeMode.Dark -> 2
                        },
                        onSelect = { i ->
                            val mode = when (i) {
                                0 -> ThemeMode.Auto
                                1 -> ThemeMode.Light
                                else -> ThemeMode.Dark
                            }
                            SettingsStore.update { it.copy(themeMode = mode.name) }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 0.dp),
                    )
                    SettingSwitchRow(
                        title = "动态取色",
                        subtitle = "Android 12+ 从系统壁纸里取一整套颜色；Material 风格整份配色都跟着换",
                        checked = s.dynamicColor,
                    ) { SettingsStore.update { it.copy(dynamicColor = it.dynamicColor.not()) } }
                    SettingSwitchRow(
                        title = "莫奈取色套用到模糊",
                        subtitle = "把系统取色的三个色相铺到模糊层，背景不再只是应用自带的渐变",
                        checked = s.monetBlur,
                    ) { SettingsStore.update { it.copy(monetBlur = it.monetBlur.not()) } }
                }
            }

            item {
                JmSectionCard("玻璃质量") {
                    JmSegmentedPills(
                        options = GlassQuality.entries.map { stringResource(it.labelRes) },
                        selected = GlassQuality.entries.indexOf(
                            runCatching { GlassQuality.valueOf(s.glassQuality) }.getOrDefault(GlassQuality.Medium),
                        ),
                        onSelect = { i ->
                            SettingsStore.update { it.copy(glassQuality = GlassQuality.entries[i].name) }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 0.dp),
                    )
                    val quality = runCatching { GlassQuality.valueOf(s.glassQuality) }.getOrDefault(GlassQuality.Medium)
                    Text(
                        text = stringResource(quality.descRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                    )
                    SettingSwitchRow(
                        title = "悬浮底栏",
                        subtitle = "底栏变成浮在内容上的胶囊；关掉就回到贴底的一条",
                        checked = s.floatingBottomBar,
                    ) { SettingsStore.update { it.copy(floatingBottomBar = it.floatingBottomBar.not()) } }
                    SettingSwitchRow(
                        title = "通透模式",
                        subtitle = "玻璃不再盖一层底色，只留模糊与描边 —— 背景要多清楚有多清楚",
                        checked = s.ultraTranslucent,
                    ) { SettingsStore.update { it.copy(ultraTranslucent = it.ultraTranslucent.not()) } }
                }
            }

            item {
                JmSectionCard("动效性格") {
                    JmSegmentedPills(
                        options = MotionStyle.entries.map { stringResource(it.labelRes) },
                        selected = MotionStyle.entries.indexOf(
                            runCatching { MotionStyle.valueOf(s.motionStyle) }.getOrDefault(MotionStyle.Standard),
                        ),
                        onSelect = { i ->
                            SettingsStore.update { it.copy(motionStyle = MotionStyle.entries[i].name) }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 0.dp),
                    )
                    val motion = runCatching { MotionStyle.valueOf(s.motionStyle) }.getOrDefault(MotionStyle.Standard)
                    Text(
                        text = stringResource(motion.taglineRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                    )
                }
            }

            item {
                JmSectionCard("界面版式") {
                    JmSegmentedPills(
                        options = listOf("JMNeXt 版式", "lx 经典版式"),
                        selected = if (runCatching { UiLayout.valueOf(s.uiLayout) }
                                .getOrDefault(UiLayout.Bento) == UiLayout.Bento
                        ) 0 else 1,
                        onSelect = { i ->
                            SettingsStore.update {
                                it.copy(uiLayout = if (i == 0) UiLayout.Bento.name else UiLayout.Classic.name)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 0.dp),
                    )
                    Text(
                        text = if (LocalUiOptions.current.uiLayout == UiLayout.Bento) {
                            "大封面、玻璃卡片、悬浮胶囊底栏"
                        } else {
                            "紧凑列表、贴底标签栏 —— lx 用户熟悉的那套"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                    )
                }
            }

            item {
                JmSectionCard("背景") {
                    JmSegmentedPills(
                        options = listOf("跟随封面", "主题渐变", "纯色", "自定义图"),
                        selected = when (
                            runCatching { WallpaperMode.valueOf(s.backdropMode) }
                                .getOrDefault(WallpaperMode.Cover)
                        ) {
                            WallpaperMode.Cover -> 0
                            WallpaperMode.Gradient -> 1
                            WallpaperMode.Solid -> 2
                            WallpaperMode.Image -> 3
                        },
                        onSelect = { i ->
                            val mode = when (i) {
                                0 -> WallpaperMode.Cover
                                1 -> WallpaperMode.Gradient
                                2 -> WallpaperMode.Solid
                                else -> WallpaperMode.Image
                            }
                            SettingsStore.update { it.copy(backdropMode = mode.name) }
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 0.dp),
                    )
                    Text(
                        text = "磨砂 ${s.backdropBlur}dp",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    Slider(
                        value = s.backdropBlur.toFloat(),
                        onValueChange = { v -> SettingsStore.update { it.copy(backdropBlur = v.toInt()) } },
                        valueRange = 0f..60f,
                    )
                    Text(
                        text = "调到 0 就是清晰：这是用户的选择，风格不会覆盖它。",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                    )
                }
            }
        }
    }
}

@Composable
private fun StyleRow(
    style: ThemeStyle,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = JmTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = style.label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) c.accent else c.text,
            )
            Text(
                text = stringResource(style.taglineRes),
                style = MaterialTheme.typography.bodySmall,
                color = c.textTertiary,
            )
        }
        Switch(checked = selected, onCheckedChange = { onClick() })
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val c = JmTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = c.text)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}
