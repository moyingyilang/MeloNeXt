package com.melonext.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melonext.data.playlist.Playlist
import com.melonext.data.download.Downloader
import com.melonext.data.playlist.PlaylistStore
import com.melonext.player.PlayerHub
import com.melonext.ui.components.GlassLevel
import com.melonext.ui.components.TextInputDialog
import com.melonext.ui.components.GlassSurface
import com.melonext.ui.components.GlassTopBar
import com.melonext.ui.components.SectionTitle
import com.melonext.ui.player.formatDuration
import com.melonext.ui.theme.JmTheme
import com.melonext.ui.theme.Radius
import com.melonext.ui.theme.Spacing
import com.melonext.ui.theme.jmShape

/**
 * 音乐库：歌单列表 ↔ 歌单详情。
 *
 * 用内部状态而不是导航图：层级只有两层，进一个 NavHost 反而要处理返回栈与转场；
 * 这里 back 键的行为由 [onBack] 显式决定（详情里退列表，列表里交给系统）。
 */
@Composable
fun LibraryScreen() {
    val playlists by PlaylistStore.state.collectAsStateWithLifecycle()
    val downloads by Downloader.records.collectAsStateWithLifecycle()
    var openedId by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }

    val opened = playlists.firstOrNull { it.id == openedId }

    if (opened != null) {
        PlaylistDetail(
            playlist = opened,
            onBack = { openedId = null },
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        GlassTopBar(
            title = "音乐库",
            actions = {
                IconButton(onClick = { creating = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "新建歌单", tint = JmTheme.colors.accent)
                }
            },
        )

        if (playlists.isEmpty() && downloads.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = JmTheme.colors.textTertiary,
                        modifier = Modifier.size(40.dp),
                    )
                    Text(
                        text = "还没有歌单",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JmTheme.colors.textTertiary,
                        modifier = Modifier.padding(top = Spacing.sm),
                    )
                    Text(
                        text = "右上角新建，或播歌时点收藏",
                        style = MaterialTheme.typography.bodySmall,
                        color = JmTheme.colors.textTertiary,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = Spacing.lg, end = Spacing.lg, top = Spacing.sm, bottom = 140.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (downloads.isNotEmpty()) {
                    item { SectionTitle("下载 · ${downloads.size} 首") }
                    items(downloads, key = { "dl-" + it.uid }) { record ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val list = downloads.map { Downloader.toPlayable(it) }
                                    PlayerHub.playQueue(list, downloads.indexOf(record))
                                }
                                .padding(vertical = Spacing.sm, horizontal = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = JmTheme.colors.accent)
                            Column(Modifier.weight(1f)) {
                                Text(record.song.name, style = MaterialTheme.typography.bodyLarge, color = JmTheme.colors.text, maxLines = 1)
                                Text(
                                    text = "${record.song.singer} · ${record.sizeBytes / 1024 / 1024} MB · ${record.quality}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = JmTheme.colors.textTertiary,
                                    maxLines = 1,
                                )
                            }
                            IconButton(onClick = { Downloader.delete(record.uid) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "删除", tint = JmTheme.colors.textTertiary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    item { SectionTitle("我的歌单") }
                }
                items(playlists, key = { it.id }) { playlist ->
                    PlaylistRow(playlist) { openedId = playlist.id }
                }
            }
        }
    }

    if (creating) {
        TextInputDialog(
            title = "新建歌单",
            initial = "",
            placeholder = "歌单名称",
            onDismiss = { creating = false },
            onConfirm = { name ->
                val created = PlaylistStore.create(name)
                creating = false
                openedId = created.id
            },
        )
    }
}

@Composable
private fun PlaylistRow(playlist: Playlist, onClick: () -> Unit) {
    val c = JmTheme.colors
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        level = GlassLevel.Card,
        shape = jmShape(Radius.lg),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = c.accent)
            }
            Column(Modifier.weight(1f)) {
                Text(playlist.name, style = MaterialTheme.typography.titleSmall, color = c.text)
                Text(
                    text = "${playlist.songs.size} 首",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textTertiary,
                )
            }
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = c.textTertiary)
        }
    }
}

@Composable
private fun PlaylistDetail(playlist: Playlist, onBack: () -> Unit) {
    val c = JmTheme.colors
    Column(Modifier.fillMaxSize()) {
        GlassTopBar(
            title = playlist.name,
            subtitle = "${playlist.songs.size} 首",
            navigation = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = c.text)
                }
            },
            actions = {
                if (playlist.songs.isNotEmpty()) {
                    IconButton(onClick = { PlayerHub.playQueue(playlist.songs, 0) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "全部播放", tint = c.accent)
                    }
                }
            },
        )

        LazyColumn(
            contentPadding = PaddingValues(
                start = Spacing.lg, end = Spacing.lg, top = Spacing.sm, bottom = 140.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            items(playlist.songs, key = { it.uid }) { song ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { PlayerHub.playQueue(playlist.songs, playlist.songs.indexOf(song)) }
                        .padding(vertical = Spacing.sm, horizontal = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(song.name, style = MaterialTheme.typography.bodyLarge, color = c.text, maxLines = 1)
                        Text(song.singer, style = MaterialTheme.typography.bodySmall, color = c.textTertiary, maxLines = 1)
                    }
                    Text(formatDuration(song.duration), style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                    IconButton(onClick = { PlaylistStore.removeSong(playlist.id, song.uid) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "移出歌单", tint = c.textTertiary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
