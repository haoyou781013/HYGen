package com.hy.hygen.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hy.hygen.ui.pages.MiyoushePage
import com.hy.hygen.ui.pages.OverviewPage
import com.hy.hygen.ui.pages.SettingsPage
import kotlinx.coroutines.launch

private data class HgTab(val label: String, val icon: ImageVector)

/** 外壳：与 HY聊天室同款（玻璃胶囊底栏 + 滑动指示器 + 页面平移），两个 tab。 */
@Composable
fun AppShell() {
    val tabs = listOf(
        HgTab("总览", Icons.Outlined.Dashboard),
        HgTab("米游社", Icons.Outlined.Forum),
        HgTab("设置", Icons.Outlined.Settings),
    )
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    val savedIdx = remember { com.hy.hygen.UiState.tab(ctx0).coerceIn(0, tabs.size - 1) }
    val pager = rememberPagerState(initialPage = savedIdx) { tabs.size }
    var index by rememberSaveable { mutableIntStateOf(savedIdx) }
    androidx.compose.runtime.LaunchedEffect(index) { com.hy.hygen.UiState.setTab(ctx0, index) }
    val scope = rememberCoroutineScope()

    // 只在停稳后同步（点击时立即置位，避免动画中经过中间页时闪烁）
    LaunchedEffect(pager.settledPage) { index = pager.settledPage }

    Box(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            contentPadding = PaddingValues(bottom = 88.dp),
        ) { page ->
            when (page) {
                0 -> OverviewPage()
                1 -> MiyoushePage()
                2 -> SettingsPage()
            }
        }

        // 玻璃胶囊底栏（与聊天室同款：等宽格子 + 280ms 滑动指示器）
        Box(
            Modifier.align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .fillMaxWidth()
                .height(62.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(999.dp),
                ),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
                val itemWidth = maxWidth / tabs.size
                val pos by animateFloatAsState(
                    targetValue = index.toFloat(),
                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                    label = "hg-indicator",
                )
                Box(
                    Modifier
                        .offset(x = itemWidth * pos)
                        .width(itemWidth)
                        .height(50.dp)
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                )
                Row(Modifier.fillMaxSize()) {
                    tabs.forEachIndexed { i, t ->
                        val selected = i == index
                        Column(
                            Modifier
                                .width(itemWidth)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    index = i
                                    scope.launch { pager.animateScrollToPage(i) }
                                }
                                .padding(vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                t.icon,
                                contentDescription = t.label,
                                modifier = Modifier.size(22.dp),
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                t.label,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}
