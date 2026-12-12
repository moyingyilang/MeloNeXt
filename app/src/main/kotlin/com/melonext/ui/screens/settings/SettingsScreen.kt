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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.melonext.source.ScriptManager
import com.melonext.source.SourceRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
                ScriptCard()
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

/**
 * 音源脚本。
 *
 * 为什么单独一块而不是混在"外观"里：这是**功能性**设置 —— 没装脚本时播放会失败，
 * 用户排查时第一眼就该看到它。整块卡片同时承担"状态显示"（已装几个、哪个在用、报什么错）。
 */
@Composable
private fun ScriptCard() {
    val c = JmTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed by ScriptManager.installed.collectAsStateWithLifecycle()
    val activeId by ScriptManager.activeId.collectAsStateWithLifecycle()
    val sources by ScriptManager.activeSources.collectAsStateWithLifecycle()
    val lastError by ScriptManager.lastError.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var localMessage by remember { mutableStateOf<String?>(null) }

    // 用 OpenDocument 而不是 GetContent：.js 的 MIME 在大部分机型上是
    // application/octet-stream 或 text/javascript，写死类型会挑不到文件
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        localMessage = null
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (text.isNullOrBlank()) {
                localMessage = "读不到这个文件"
                busy = false
                return@launch
            }
            val imported = ScriptManager.import(text)
            if (imported.isFailure) {
                localMessage = imported.exceptionOrNull()?.message ?: "导入失败"
                busy = false
                return@launch
            }
            val meta = imported.getOrThrow()
            val activated = ScriptManager.activate(meta.id)
            localMessage = activated.fold(
                onSuccess = { declared -> "已启用：${meta.name}（${declared.joinToString(" / ") { it.key }}）" },
                onFailure = { e -> "脚本启动失败：${e.message}" },
            )
            busy = false
        }
    }

    JmSectionCard("音源脚本") {
        Text(
            text = if (sources.isEmpty()) {
                "内置源只能搜索与取歌词，播放地址必须由音源脚本解析（与 LX Music 相同）。导入一个 .js 音源脚本即可播放。"
            } else {
                "正在使用：${sources.joinToString("、") { it.name }}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary,
        )

        (lastError ?: localMessage)?.let { message ->
            Text(text = message, style = MaterialTheme.typography.bodySmall, color = c.error)
        }

        Row(
            modifier = Modifier.fillMaxWidth().clickable(enabled = !busy) { picker.launch(arrayOf("*/*")) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = c.accent,
                )
            } else {
                Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
            }
            Text(
                text = if (busy) "正在加载脚本…" else "导入音源脚本（.js）",
                style = MaterialTheme.typography.bodyMedium,
                color = c.accent,
                modifier = Modifier.padding(start = 10.dp),
            )
        }

        installed.forEach { meta ->
            val active = meta.id == activeId
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = meta.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (active) c.accent else c.text,
                    )
                    Text(
                        text = listOfNotNull(
                            meta.version.takeIf { it.isNotBlank() }?.let { "v$it" },
                            meta.author.takeIf { it.isNotBlank() },
                        ).joinToString(" · ").ifBlank { "未标注版本" },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                    )
                }
                if (active) {
                    Text("使用中", style = MaterialTheme.typography.labelSmall, color = c.accent)
                } else {
                    Text(
                        text = "启用",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.accent,
                        modifier = Modifier
                            .clickable {
                                scope.launch {
                                    busy = true
                                    localMessage = ScriptManager.activate(meta.id).fold(
                                        onSuccess = { "已启用：${meta.name}" },
                                        onFailure = { "启动失败：${it.message}" },
                                    )
                                    busy = false
                                }
                            }
                            .padding(horizontal = 8.dp),
                    )
                }
                IconButton(onClick = { ScriptManager.remove(meta.id) }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "删除", tint = c.textTertiary)
                }
            }
        }
    }
}
