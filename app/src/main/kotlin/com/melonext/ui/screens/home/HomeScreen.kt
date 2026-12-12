package com.melonext.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melonext.ui.components.GlassTopBar
import com.melonext.ui.components.JmSectionCard
import com.melonext.ui.components.SectionTitle
import com.melonext.ui.theme.JmTheme

/**
 * 发现页。
 *
 * 骨架先立起来：顶栏 + 一组横向推荐位 + 榜单入口。
 * 数据接上之后这里放「推荐歌单 / 排行榜 / 新歌」，与 lx 首页信息结构一致。
 */
@Composable
fun HomeScreen() {
    val c = JmTheme.colors

    Column(Modifier.fillMaxSize()) {
        GlassTopBar(title = "发现", subtitle = "MeloNeXt")

        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                JmSectionCard("开始") {
                    Text(
                        text = "还没接上音源。下一步会在这里出现搜索、榜单与推荐歌单。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                    )
                }
            }
            item { SectionTitle("推荐歌单") }
            item {
                Row2Placeholder()
            }
        }
    }
}

@Composable
private fun Row2Placeholder() {
    val c = JmTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("每日推荐", "排行榜").forEach { name ->
            JmSectionCard(name) {
                Text(
                    text = "等数据层接上后显示封面与曲目",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textTertiary,
                )
            }
        }
    }
}
