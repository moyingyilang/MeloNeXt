package com.melonext.ui.screens.search

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.melonext.player.PlayerHub
import com.melonext.shared.model.SearchPage
import com.melonext.shared.model.Song
import com.melonext.source.SourceRegistry
import com.melonext.ui.LocalUiOptions
import com.melonext.ui.UiLayout
import com.melonext.ui.components.GlassLevel
import com.melonext.ui.components.GlassSurface
import com.melonext.ui.components.ClassicDivider
import com.melonext.ui.components.CompactRow
import com.melonext.ui.components.GlassTopBar
import com.melonext.ui.components.LoadingBox
import com.melonext.ui.player.formatDuration
import com.melonext.ui.theme.JmTheme
import com.melonext.ui.theme.Radius
import com.melonext.ui.theme.Spacing
import com.melonext.ui.theme.jmShape
import kotlinx.coroutines.launch

/**
 * 搜索页。
 *
 * 数据来自内置音源（酷我），**不需要装音源脚本**；但点播放需要脚本解析直链，
 * 所以没有脚本时这里给出的是一条明确的指引，而不是"播放失败"。
 */
@Composable
fun SearchScreen(
    pendingQuery: String? = null,
    onQueryConsumed: () -> Unit = {},
) {
    val c = JmTheme.colors
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<SearchPage?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun doSearch(keyword: String) {
        if (keyword.isBlank() || loading) return
        focus.clearFocus()
        loading = true
        message = null
        scope.launch {
            val source = SourceRegistry.searchable.firstOrNull()
            result = runCatching {
                source?.search(keyword, page = 1, limit = 30)
            }.getOrElse {
                message = it.message ?: "搜索失败"
                null
            }
            loading = false
        }
    }

    // 从发现页带过来的搜索词：直接开搜，然后通知调用方清掉，避免返回时又搜一次
    LaunchedEffect(pendingQuery) {
        if (!pendingQuery.isNullOrBlank()) {
            query = pendingQuery
            doSearch(pendingQuery)
            onQueryConsumed()
        }
    }

    Column(Modifier.fillMaxSize()) {
        GlassTopBar(title = "搜索")

        // 搜索框：玻璃卡片里放一个无样式输入框 —— 用 M3 的 TextField 会把
        // 它自带的填色与描边带进来，和玻璃材质打架
        GlassSurface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            level = GlassLevel.Raised,
            shape = jmShape(Radius.pill),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("搜索歌曲、歌手", style = MaterialTheme.typography.bodyMedium, color = c.textTertiary)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.text),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { doSearch(query) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Text(
                        text = "搜索",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(Radius.pill))
                            .clickable { doSearch(query) }
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
                    )
                }
            }
        }

        message?.let { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = c.error,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            )
        }

        when {
            loading -> LoadingBox()
            result == null -> EmptyHint()
            result!!.list.isEmpty() -> EmptyHint(text = "没有找到结果")
            else -> {
                val page = result!!
                val noResolver = !SourceRegistry.hasResolver(page.source)
                if (noResolver) {
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                        level = GlassLevel.Card,
                        shape = jmShape(Radius.md),
                    ) {
                        Text(
                            text = "搜到了 ${page.total} 首，但还没装「音源脚本」—— 播放地址要靠脚本解析。" +
                                "去「我的 → 音源脚本」导入一个 .js 音源即可。",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(Spacing.md),
                        )
                    }
                }
                val classic = LocalUiOptions.current.uiLayout == UiLayout.Classic
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = if (classic) 0.dp else Spacing.lg,
                        end = if (classic) 0.dp else Spacing.lg,
                        top = Spacing.sm,
                        bottom = 140.dp,
                    ),
                    verticalArrangement = if (classic) Arrangement.Top else Arrangement.spacedBy(Spacing.xs),
                ) {
                    items(page.list, key = { it.uid }) { song ->
                        val play = {
                            // 整张结果表作为一个播放队列：这样"下一首"就是下一条搜索结果
                            PlayerHub.playQueue(page.list, page.list.indexOf(song))
                        }
                        if (classic) {
                            CompactRow(
                                title = song.name,
                                subtitle = listOfNotNull(song.singer.ifBlank { null }, song.albumName)
                                    .joinToString(" · "),
                                trailing = formatDuration(song.duration),
                                onClick = play,
                            )
                            ClassicDivider()
                        } else {
                            SongRow(song, onClick = play)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String = "搜歌手或歌名，结果来自内置音源") {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Rounded.SearchOff,
                contentDescription = null,
                tint = JmTheme.colors.textTertiary,
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = JmTheme.colors.textTertiary,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}

/** 一行搜索结果。封面是按需解析的（搜索结果接口不带图），见 [SongCover]。 */
@Composable
private fun SongRow(song: Song, onClick: () -> Unit) {
    val c = JmTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(jmShape(Radius.md))
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.sm, horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SongCover(song)
        Column(Modifier.weight(1f)) {
            Text(
                text = song.name,
                style = MaterialTheme.typography.bodyLarge,
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(song.singer.ifBlank { null }, song.albumName).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = c.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = formatDuration(song.duration),
            style = MaterialTheme.typography.labelSmall,
            color = c.textTertiary,
        )
    }
}

@Composable
private fun SongCover(song: Song) {
    val c = JmTheme.colors
    var url by remember(song.uid) { mutableStateOf(song.picUrl) }
    LaunchedEffect(song.uid) {
        if (url == null) url = CoverCache.get(song)
    }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(jmShape(Radius.sm))
            .background(c.surfaceSunken),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = c.textTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 封面的懒解析缓存。
 *
 * 为什么不在搜索时一次性把 30 个封面都取回来：酷我的封面是**每首一次请求**，
 * 30 首就是 30 次（而且大部分用户只看前几首）。滚动到才取，命中缓存就不再请求。
 */
private object CoverCache {
    private val cache = androidx.compose.runtime.mutableStateMapOf<String, String?>()

    suspend fun get(song: Song): String? {
        cache[song.uid]?.let { return it }
        val source = SourceRegistry.resolverFor(song)
        val url = runCatching { source?.pic(song) }.getOrNull()
        cache[song.uid] = url
        return url
    }
}
