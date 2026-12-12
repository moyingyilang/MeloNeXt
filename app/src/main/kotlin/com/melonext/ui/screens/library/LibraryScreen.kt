package com.melonext.ui.screens.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.melonext.ui.components.GlassTopBar
import com.melonext.ui.components.JmSectionCard
import com.melonext.ui.theme.JmTheme

/** 音乐库（骨架）：歌单 / 收藏 / 本地 / 下载。 */
@Composable
fun LibraryScreen() {
    val c = JmTheme.colors
    Column(Modifier.fillMaxSize()) {
        GlassTopBar(title = "音乐库")
        Column(Modifier.padding(16.dp)) {
            JmSectionCard("歌单") {
                Text(
                    text = "自己建的歌单、收藏的歌单、本地音乐与下载都会在这里。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
            }
        }
    }
}
