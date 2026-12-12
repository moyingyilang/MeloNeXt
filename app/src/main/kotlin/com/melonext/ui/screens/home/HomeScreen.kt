package com.melonext.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.melonext.ui.components.GlassLevel
import com.melonext.ui.components.GlassSurface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melonext.source.ScriptManager
import com.melonext.source.SourceRegistry
import com.melonext.ui.components.GlassTopBar
import com.melonext.ui.components.JmSectionCard
import com.melonext.ui.components.SectionTitle
import com.melonext.ui.theme.JmTheme
import com.melonext.ui.theme.Spacing

/**
 * 发现页。
 *
 * 现阶段它承担的是"把用户带到能听歌的地方"：音源状态 + 三步指引。
 * 榜单/推荐要等内置源补齐榜单接口再放进来（酷我的榜单接口已确认可用，见路线图）。
 */
@Composable
fun HomeScreen(onSearch: (String) -> Unit = {}) {
    val c = JmTheme.colors
    val sources by ScriptManager.activeSources.collectAsStateWithLifecycle()
    val hasResolver = SourceRegistry.hasResolver("kw") || sources.isNotEmpty()

    // 热搜词：进页面取一次。失败就整块不显示 —— 发现页不该因为一个推荐接口挂了就报错
    var hotWords by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) {
        hotWords = runCatching {
            SourceRegistry.searchable.firstOrNull()?.hotSearch().orEmpty()
        }.getOrDefault(emptyList())
    }

    Column(Modifier.fillMaxSize()) {
        GlassTopBar(title = "发现", subtitle = "MeloNeXt")

        LazyColumn(
            contentPadding = PaddingValues(
                start = Spacing.lg, end = Spacing.lg, top = Spacing.sm, bottom = 140.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                JmSectionCard("音源状态") {
                    StatusRow("内置源（搜索 / 歌词）", ready = true, detail = "酷我")
                    StatusRow(
                        "音源脚本（播放地址）",
                        ready = sources.isNotEmpty(),
                        detail = if (sources.isEmpty()) {
                            "未安装 —— 去「我的 → 音源脚本」导入"
                        } else {
                            sources.joinToString("、") { it.name }
                        },
                    )
                }
            }

            if (hotWords.isNotEmpty()) {
                item { SectionTitle("大家都在搜") }
                item {
                    JmSectionCard("热搜") {
                        // 用 FlowRow 自动换行：词长短不一，固定两列会留大片空白
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            hotWords.forEach { word ->
                                HotWordChip(word) { onSearch(word) }
                            }
                        }
                    }
                }
            }

            item { SectionTitle("三步开听") }
            item {
                JmSectionCard("1. 导入音源脚本") {
                    Text(
                        text = "在「我的 → 音源脚本」里选一个 .js 文件。脚本跑在独立的 QuickJS 沙箱里，" +
                            "网络请求由应用代理，与 LX Music 的脚本格式完全一致。",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
            item {
                JmSectionCard("2. 搜索") {
                    Text(
                        text = "「搜索」页用的是内置源，不需要脚本就能出结果。",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
            item {
                JmSectionCard("3. 播放") {
                    Text(
                        text = if (hasResolver) {
                            "点任意搜索结果开始播放；播放地址在真正开播那一刻才解析，不会提前过期。"
                        } else {
                            "现在点播放会提示缺少音源 —— 这是预期行为，不是坏了。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, ready: Boolean, detail: String) {
    val c = JmTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(
            imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (ready) c.accent else c.textTertiary,
            modifier = Modifier.size(18.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = c.text)
            Text(text = detail, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }
    }
}

/** 一个可点的热词胶囊。 */
@Composable
private fun HotWordChip(word: String, onClick: () -> Unit) {
    val c = JmTheme.colors
    GlassSurface(
        level = GlassLevel.Card,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp),
    ) {
        Text(
            text = word,
            style = MaterialTheme.typography.labelLarge,
            color = c.textSecondary,
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
