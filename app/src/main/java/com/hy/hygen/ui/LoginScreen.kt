package com.hy.hygen.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.hy.hygen.HgApp
import com.hy.hygen.HgDep
import com.hy.hygen.hoyo.core.UserAccount
import com.hy.hygen.hoyo.net.PassportApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 登录页（同 HoYoGet-Next 的米游社 OAuth 登录方式）：
 * 扫码 / 短信 / 密码 / Cookie；成功后保存 stoken+mid 并选中账号。
 */
@Composable
fun LoginScreen(onBack: () -> Unit, onDone: (UserAccount) -> Unit) {
    val ctx = LocalContext.current
    val dep = remember { HgApp.get(ctx) }
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(0) }

    val onFinish: (String, String, String) -> Unit = { stoken, mid, nickname ->
        scope.launch {
            // 同 HoYoGet-Next：stoken 先换 ltoken（dst=2），再用 ltoken_v2 读资料（uid/昵称/头像）
            var uid = ""
            var nick = nickname
            var avatar = ""
            var ltoken = ""
            var cookieToken = ""
            runCatching { ltoken = dep.passport.exchangeToken(stoken, mid, 2) }
            if (ltoken.isNotEmpty()) {
                val p = runCatching { dep.passport.profileByLtoken(ltoken, mid) }.getOrNull()
                if (p != null) {
                    uid = p.uid
                    if (p.nickname.isNotBlank()) nick = p.nickname
                    avatar = p.avatar
                }
            }
            if (avatar.isEmpty()) {
                runCatching { cookieToken = dep.passport.exchangeToken(stoken, mid, 4) }
            }
            val u = UserAccount(
                mid = mid.ifBlank { "u" + System.currentTimeMillis() },
                nickname = nick.ifBlank { "米游社账号" },
                mysUid = uid,
                avatar = avatar,
                stoken = stoken,
                ltoken = ltoken,
                cookieToken = cookieToken,
                loginTime = System.currentTimeMillis(),
            )
            dep.repo.upsertUser(u)
            dep.repo.selectUser(u)
            onDone(u)
        }
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹ 返回", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { onBack() }.padding(6.dp))
            Spacer(Modifier.size(8.dp))
            Text("添加账号", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground)
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("扫码", "短信", "密码", "Cookie").forEachIndexed { i, t ->
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(999.dp))
                        .background(if (mode == i) MaterialTheme.colorScheme.surface
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0f))
                        .clickable { mode = i },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(t, fontSize = 13.sp,
                        fontWeight = if (mode == i) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (mode == i) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        when (mode) {
            0 -> QrLogin(dep, onFinish)
            1 -> SmsLogin(dep, onFinish)
            2 -> PasswordLogin(dep, onFinish)
            else -> CookieLogin(dep, onFinish)
        }
        Spacer(Modifier.height(30.dp))
    }
}

private fun qrImage(text: String, size: Int = 560) = runCatching {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val px = IntArray(size * size)
    for (y in 0 until size) for (x in 0 until size) {
        px[y * size + x] = if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }
    bmp.setPixels(px, 0, size, 0, 0, size, size)
    bmp.asImageBitmap()
}.getOrNull()

/** 扫码登录：createQRLogin → 显示二维码 → 轮询 queryQRLoginStatus。 */
@Composable
private fun QrLogin(dep: HgDep, onFinish: (String, String, String) -> Unit) {
    var ticket by remember { mutableStateOf<PassportApi.QrTicket?>(null) }
    var status by remember { mutableStateOf("正在获取二维码…") }
    var image by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var started by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (started) return@LaunchedEffect
        started = true
        try {
            val t = dep.passport.createQrLogin()
            ticket = t
            image = qrImage(t.url)
            status = "请用米游社 App 扫码并确认登录"
        } catch (e: Exception) {
            status = "获取二维码失败：${e.message}"
        }
    }
    LaunchedEffect(ticket) {
        val t = ticket ?: return@LaunchedEffect
        while (true) {
            delay(2000)
            val st = try { dep.passport.queryQrStatus(t.ticket) } catch (e: Exception) {
                status = "查询失败：${e.message}"; continue
            }
            when (st.state) {
                PassportApi.QrState.INIT -> status = "等待扫码…"
                PassportApi.QrState.SCANNED -> status = "已扫码，请在手机上确认"
                PassportApi.QrState.CONFIRMED -> {
                    status = "登录成功"
                    onFinish(st.stoken, st.mid, st.nickname)
                    return@LaunchedEffect
                }
                PassportApi.QrState.EXPIRED -> { status = "二维码已过期，请返回重试"; return@LaunchedEffect }
                PassportApi.QrState.ERROR -> { status = "登录失败：${st.message}"; return@LaunchedEffect }
            }
        }
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(240.dp).clip(RoundedCornerShape(16.dp))
                .background(androidx.compose.ui.graphics.Color.White),
            contentAlignment = Alignment.Center,
        ) {
            val img = image
            if (img != null) Image(bitmap = img, contentDescription = "二维码", modifier = Modifier.size(220.dp))
            else Text("…", fontSize = 24.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(status, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SmsLogin(dep: HgDep, onFinish: (String, String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var mobile by remember { mutableStateOf("") }
    var captcha by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InputBox("手机号（+86）", mobile) { mobile = it }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { InputBox("验证码", captcha) { captcha = it } }
            ActionButton("获取验证码", enabled = !sending && mobile.length >= 11) {
                sending = true; status = "发送中…"
                scope.launch {
                    val r = try { dep.passport.sendSmsCaptcha(mobile.trim()) } catch (e: Exception) {
                        status = "发送失败：${e.message}"; sending = false; return@launch
                    }
                    when (r) {
                        is PassportApi.SmsResult.Sent -> status = "验证码已发送"
                        is PassportApi.SmsResult.NeedAigis -> status = "触发人机验证：请改用扫码登录"
                        is PassportApi.SmsResult.Failed -> status = "发送失败：${r.message}"
                    }
                    sending = false
                }
            }
        }
        ActionButton("登录", enabled = mobile.length >= 11 && captcha.isNotBlank()) {
            status = "登录中…"
            scope.launch {
                try {
                    val r = dep.passport.loginBySms(mobile.trim(), captcha.trim())
                    onFinish(r.stoken, r.mid, r.nickname)
                } catch (e: Exception) {
                    status = "登录失败：${e.message}"
                }
            }
        }
        if (status.isNotEmpty()) Text(status, fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PasswordLogin(dep: HgDep, onFinish: (String, String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InputBox("手机号 / 邮箱", account) { account = it }
        InputBox("密码", password) { password = it }
        ActionButton("登录", enabled = account.isNotBlank() && password.isNotBlank()) {
            status = "登录中…"
            scope.launch {
                try {
                    when (val r = dep.passport.loginByPasswordEx(account.trim(), password)) {
                        is PassportApi.PasswordResult.Success -> onFinish(r.stoken, r.mid, "")
                        is PassportApi.PasswordResult.NeedAigis -> status = "触发人机验证：请改用扫码登录"
                        is PassportApi.PasswordResult.Failed -> status = "登录失败：${r.message}"
                    }
                } catch (e: Exception) {
                    status = "登录失败：${e.message}"
                }
            }
        }
        if (status.isNotEmpty()) Text(status, fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CookieLogin(dep: HgDep, onFinish: (String, String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var cookie by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        InputBox("粘贴 Cookie（含 stoken / ltoken）", cookie) { cookie = it }
        ActionButton("登录", enabled = cookie.isNotBlank()) {
            status = "验证中…"
            scope.launch {
                val p = try { dep.passport.webProfile(cookie.trim()) } catch (e: Exception) {
                    status = "验证失败：${e.message}"; return@launch
                }
                if (p == null) { status = "Cookie 无效或已过期"; return@launch }
                val user = p.optJSONObject("data")?.optJSONObject("user_info")
                val uid = user?.optString("uid")?.ifBlank { user.optString("mid") } ?: ""
                val nick = user?.optString("nickname") ?: ""
                if (uid.isBlank()) { status = "无法解析账号信息"; return@launch }
                val stoken = Regex("stoken=([^;\\s]+)").find(cookie)?.groupValues?.get(1) ?: ""
                onFinish(stoken, uid, nick)
            }
        }
        if (status.isNotEmpty()) Text(status, fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InputBox(label: String, value: String, onChange: (String) -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (value.isEmpty()) Text(label, fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            value = value, onValueChange = onChange,
            textStyle = androidx.compose.ui.text.TextStyle(
                color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ActionButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(999.dp))
            .background(if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = if (enabled) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
