package com.melonext.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.melonext.player.PlayerHub
import com.melonext.ui.components.BottomBarItem
import com.melonext.ui.components.ClassicBottomBar
import com.melonext.ui.components.FloatingBottomBar
import com.melonext.ui.components.GlassHost
import com.melonext.ui.components.glassSource
import com.melonext.ui.components.rememberGlassState
import com.melonext.ui.player.MiniPlayer
import com.melonext.ui.player.PlayerScreen
import com.melonext.ui.screens.home.HomeScreen
import com.melonext.ui.screens.library.LibraryScreen
import com.melonext.ui.screens.search.SearchScreen
import com.melonext.ui.screens.settings.SettingsScreen

/** 四个主 Tab：发现 / 搜索 / 音乐库 / 我的。 */
private val tabs = listOf(
    BottomBarItem("发现", Icons.Rounded.Explore),
    BottomBarItem("搜索", Icons.Rounded.Search),
    BottomBarItem("音乐库", Icons.Rounded.LibraryMusic),
    BottomBarItem("我的", Icons.Rounded.Tune),
)

/**
 * 应用外壳：内容区 + 浮在内容上的迷你播放条与底栏。
 *
 * **结构要点**：内容挂 `glassSource`（haze 的采样源），底栏与播放条在它外面 ——
 * 否则玻璃会采样到自己，表现为「栏里的模糊把栏自己也糊进去」。
 */
@Composable
fun AppShell() {
    var index by remember { mutableIntStateOf(0) }
    var playerExpanded by remember { mutableStateOf(false) }
    // 发现页点热搜词：切到搜索页并把词带过去（跨页面的最小契约）
    var pendingSearch by remember { mutableStateOf<String?>(null) }
    val hazeState = rememberGlassState()
    GlassHost.state = hazeState
    val player by PlayerHub.state.collectAsStateWithLifecycle()
    val options = LocalUiOptions.current
    val context = LocalContext.current

    // 通知权限：Android 13+ 没有它就没有媒体通知（前台服务还在，但用户看不到控制条）。
    // 在**第一次真正开始播放**时才请求 —— 一启动就弹权限框太打扰。
    val notifyPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* 拒绝也能后台播放，只是没有通知栏控制 */ }
    LaunchedEffect(player.song?.uid) {
        if (player.song != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // 两套版式的差别落在**底栏与留白**上：内容区与播放逻辑完全共用
    val classic = options.uiLayout == UiLayout.Classic

    Box(Modifier.fillMaxSize()) {
        // 内容：可被玻璃采样的那一层
        Box(Modifier.fillMaxSize().glassSource(hazeState)) {
            when (index) {
                0 -> HomeScreen(onSearch = { word -> pendingSearch = word; index = 1 })
                1 -> SearchScreen(
                    pendingQuery = pendingSearch,
                    onQueryConsumed = { pendingSearch = null },
                )
                2 -> LibraryScreen()
                else -> SettingsScreen()
            }
        }

        // 浮层：迷你播放条 + 底栏
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                // 经典版式贴底，不需要额外留白；悬浮版式留 8dp 让胶囊"浮"起来
                .padding(bottom = if (classic) 0.dp else 8.dp),
        ) {
            if (player.song != null && !playerExpanded) {
                MiniPlayer(
                    state = player,
                    onExpand = { playerExpanded = true },
                    compact = classic,
                    modifier = Modifier.padding(bottom = if (classic) 0.dp else 6.dp),
                )
            }
            if (classic) {
                ClassicBottomBar(
                    items = tabs,
                    selectedIndex = index,
                    onSelect = { index = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                FloatingBottomBar(
                    items = tabs,
                    selectedIndex = index,
                    onSelect = { index = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 播放页：整屏盖上来，底下的内容不动（不销毁页面状态）
        AnimatedVisibility(
            visible = playerExpanded,
            enter = fadeIn() + slideInVertically { it / 6 },
            exit = fadeOut() + slideOutVertically { it / 6 },
        ) {
            PlayerScreen(state = player, onCollapse = { playerExpanded = false })
        }
    }
}
