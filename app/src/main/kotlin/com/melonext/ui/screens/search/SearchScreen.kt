package com.melonext.ui.screens.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melonext.ui.components.GlassTopBar
import com.melonext.ui.components.JmSectionCard
import com.melonext.ui.theme.JmTheme

/** 搜索页（骨架）：接上音源后这里是多源并行搜索 + 历史 + 热搜。 */
@Composable
fun SearchScreen() {
    val c = JmTheme.colors
    Column(Modifier.fillMaxSize()) {
        GlassTopBar(title = "搜索")
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            JmSectionCard("多源搜索") {
                Text(
                    text = "搜索会并行查询所有已启用的音源，按音质与可用性合并结果。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
            }
        }
    }
}
