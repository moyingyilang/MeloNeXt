package com.melonext.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melonext.data.playlist.PlaylistStore
import com.melonext.shared.model.Song
import com.melonext.ui.theme.JmTheme
import com.melonext.ui.theme.Spacing

/**
 * 输入一个名字的对话框（新建/重命名歌单）。
 *
 * 用 M3 的 AlertDialog 而不是自绘玻璃：对话框是**打断式**的，用户此刻只想输个名字，
 * 越简单的系统样式越不容易出错；玻璃卡片留给页面里的常驻元素。
 */
@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    placeholder: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text(placeholder) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/**
 * 「收藏到歌单」对话框。
 *
 * 行为细节：加进去之后**不关闭对话框**，只在那一行右侧显示"已添加" ——
 * 用户常常想同时存进多个歌单（"深夜"和"周杰伦"）。
 */
@Composable
fun AddToPlaylistDialog(song: Song?, onDismiss: () -> Unit) {
    if (song == null) return
    val playlists by PlaylistStore.state.collectAsStateWithLifecycle()
    val c = JmTheme.colors
    var creating by remember { mutableStateOf(false) }
    // 记录本次会话里加过哪些歌单，用来把"加入"变成"已添加"
    var addedIds by remember(song.uid) { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("收藏到歌单") },
        text = {
            if (creating) {
                // 新建：直接在当前对话框里输入，不叠第二层弹窗
                var name by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("歌单名称") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { creating = false }) { Text("取消") }
                    TextButton(
                        onClick = {
                            val created = PlaylistStore.create(name)
                            PlaylistStore.addSong(created.id, song)
                            addedIds = addedIds + created.id
                            creating = false
                        },
                    ) { Text("新建并加入") }
                }
            } else {
                LazyColumn(
                    Modifier.heightIn(max = 320.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        val added = playlist.id in addedIds ||
                            playlist.songs.any { it.uid == song.uid }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !added) {
                                    if (PlaylistStore.addSong(playlist.id, song)) {
                                        addedIds = addedIds + playlist.id
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(playlist.name, style = MaterialTheme.typography.bodyLarge, color = c.text)
                                Text(
                                    text = "${playlist.songs.size} 首",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textTertiary,
                                )
                            }
                            if (added) {
                                Text("已添加", style = MaterialTheme.typography.labelSmall, color = c.accent)
                            }
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { creating = true }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = c.accent)
                            Text(
                                text = "新建歌单",
                                style = MaterialTheme.typography.bodyLarge,
                                color = c.accent,
                                modifier = Modifier.padding(start = Spacing.sm),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

/** 一行「标题 + 副标题 + 可选尾部动作」的对话框内选项。 */
@Composable
fun DialogOptionRow(
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val c = JmTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = c.text)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        }
        trailing?.invoke()
    }
}

/** 一个空的占位，用来"吃掉"未使用的 IconButton 警告（保持 API 一致）。 */
@Composable
internal fun NoopIconButton() {
    IconButton(onClick = {}) { Icon(Icons.Rounded.Add, contentDescription = null) }
}
