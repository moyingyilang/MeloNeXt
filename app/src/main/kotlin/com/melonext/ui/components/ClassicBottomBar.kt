package com.melonext.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.melonext.ui.theme.JmTheme
import com.melonext.ui.theme.Sizing

/**
 * 经典版式（lx 风格）的底栏：贴底的一条，图标在上、文字在下，选中项用强调色。
 *
 * 与 [FloatingBottomBar] 的区别不只是"浮不浮"：这是两种**导航气质**。
 * 悬浮胶囊是"内容之上的一层控件"（Windows / HyperOS 的做法）；
 * 贴底条是"页面的第五块区域"（lx 与多数国内 App 的做法），
 * 高度更矮、没有左右滑动的胶囊动画 —— 换版式的人要的就是这个差别。
 */
@Composable
fun ClassicBottomBar(
    items: List<BottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val c = JmTheme.colors

    GlassSurface(
        modifier = modifier.fillMaxWidth(),
        level = GlassLevel.Flyout,
        shape = androidx.compose.ui.graphics.RectangleShape,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(Sizing.appBar),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val active = index == selectedIndex
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(Sizing.appBar)
                        .clickable { onSelect(index) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = if (active) c.accent else c.textTertiary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) c.accent else c.textTertiary,
                    )
                }
            }
        }
    }
}

/**
 * 一行"封面 + 标题 + 时长"的紧凑条目（经典版式）。
 *
 * 与 [com.melonext.ui.screens.search.SearchScreen] 里的行相比：封面对数、间距更小、
 * 没有圆角卡片背景 —— 一屏能多放三行，这是 lx 用户习惯的密度。
 */
@Composable
fun CompactRow(
    title: String,
    subtitle: String,
    trailing: String? = null,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val c = JmTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = c.text,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = c.textTertiary,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        trailing?.let {
            Text(text = it, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
        }
    }
}

/** 经典版式里的分隔线（玻璃卡片之间不需要，密集列表需要）。 */
@Composable
fun ClassicDivider(modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Box(
        modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp)
            .height(1.dp)
            .background(JmTheme.colors.stroke),
    )
}
