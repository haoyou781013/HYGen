package com.hy.hygen.ui.pages

import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val GAMES = listOf(
    Triple("com.miHoYo.Yuanshen", "原神 · 官服", "CN"),
    Triple("com.miHoYo.ys.bilibili", "原神 · B 服", "B"),
    Triple("com.miHoYo.GenshinImpact", "原神 · 国际服", "GL"),
)

/** 总览：HYGen 品牌 + 原神安装检测 + 功能入口（分辨率 / 模组，后续接入）。 */
@Composable
fun OverviewPage() {
    val ctx = LocalContext.current
    val installed = remember {
        GAMES.map { (pkg, name, tag) ->
            val ok = runCatching {
                ctx.packageManager.getPackageInfo(pkg, 0).versionName
            }.getOrNull()
            Triple(name, tag, ok)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Text("HYGen", fontSize = 28.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        Text("原神工具 · 分辨率 / 模组", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))

        // 原神安装状态
        Card {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("原神客户端", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                GAMES.forEachIndexed { i, (_, name, _) ->
                    val (n, tag, ver) = installed[i]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(30.dp).clip(RoundedCornerShape(9.dp))
                                .background(if (ver != null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(tag, color = if (ver != null) Color.White
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(n, fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (ver != null) "已安装 v$ver" else "未安装",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (ver != null) {
                            Text("已安装", fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // 功能入口（后续接入）
        Card {
            Column(Modifier.padding(14.dp)) {
                Text("功能", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                FeatureRow("分辨率助手", "3D 渲染分辨率 / 输出分辨率（Backbuffer）· 待接入")
                Spacer(Modifier.height(8.dp))
                FeatureRow("模组替换", "GIMI / 3DMigoto 模组 · 待接入")
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun FeatureRow(title: String, sub: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Text(sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("规划中", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface),
    ) { content() }
}
