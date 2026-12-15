package com.hy.hygen

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 分辨率助手入口（genshin-resolution 融合页）：进入原生的分辨率/Backbuffer 修改界面。 */
@Composable
internal fun ResolutionScreen() {
    val ctx = LocalContext.current
    val dark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    val ink = if (dark) Color(0xFFE6E1E5) else Color(0xFF1C1B1F)
    val dim = if (dark) Color(0xFFCAC4D0) else Color(0xFF49454F)
    val card = if (dark) Color(0xFF2B2930) else Color(0xFFF3EDF7)
    val accent = if (dark) Color(0xFFD0BCFF) else Color(0xFF6750A4)

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(28.dp))
        BasicText("分辨率助手", style = TextStyle(color = ink, fontSize = 26.sp, fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(6.dp))
        BasicText(
            "调整《原神》的 3D 渲染分辨率与输出分辨率（Backbuffer）。\n修改需 Root 或以 Root 运行的 Shizuku；ADB 模式仅可查看。",
            style = TextStyle(color = dim, fontSize = 13.sp),
        )
        Spacer(Modifier.height(20.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(card)
                .clickable {
                    ctx.startActivity(Intent(ctx, com.hy.hygen.resolution.MainActivity::class.java))
                }
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            BasicText("打开分辨率助手", style = TextStyle(color = accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(4.dp))
            BasicText("选择服务器与授权方式 → 读取 → 应用预设 → 冷启动游戏生效",
                style = TextStyle(color = dim, fontSize = 12.sp))
        }
    }
}
