package com.hy.hygen.ui

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hy.hygen.HgDep
import com.hy.hygen.hoyo.core.UserAccount
import com.hy.hygen.hoyo.net.GenshinRecordApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 风控验证对话框：createVerification 取极验参数（gt/challenge）→ WebView 加载极验 v3 页面 →
 * 用户完成验证 → verifyVerification 换取 x-rpc-challenge → 回调 onVerified 重试业务请求。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GtVerifyDialog(
    dep: HgDep,
    u: UserAccount,
    path: String,
    trace: String,
    onVerified: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var web by remember { mutableStateOf<WebView?>(null) }
    var gt by remember { mutableStateOf<JSONObject?>(null) }
    var status by remember { mutableStateOf("正在获取验证…") }
    var done by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            val j = withContext(Dispatchers.IO) {
                GenshinRecordApi.createVerification(u, dep.prefs, path, trace)
            }
            gt = j
            status = "请完成下方验证"
        } catch (e: Exception) {
            status = "创建验证失败：${e.message}"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface).padding(12.dp),
        ) {
            Text("安全验证", fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface)
            Text(status, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 4.dp))
            AndroidView(
                factory = { c ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun getParams(): String {
                                val g = gt ?: return "{}"
                                val nc = g.optBoolean("new_captcha", g.optInt("new_captcha", 1) == 1)
                                return JSONObject().apply {
                                    put("gt", g.optString("gt"))
                                    put("challenge", g.optString("challenge"))
                                    put("new_captcha", nc)
                                }.toString()
                            }

                            @JavascriptInterface
                            fun onError(json: String) { status = "验证出错：$json" }

                            @JavascriptInterface
                            fun onLog(msg: String) { status = msg }

                            @JavascriptInterface
                            fun onVerify(json: String) {
                                if (done) return
                                done = true
                                status = "验证成功，正在确认…"
                                scope.launch {
                                    try {
                                        val validate = JSONObject(json)
                                        val tok = withContext(Dispatchers.IO) {
                                            GenshinRecordApi.verifyVerification(u, dep.prefs, validate, path, trace)
                                        }
                                        GenshinRecordApi.challenge = tok
                                        status = "已验证"
                                        onVerified()
                                    } catch (e: Exception) {
                                        done = false
                                        status = "验证提交失败：${e.message}"
                                    }
                                }
                            }

                            @JavascriptInterface
                            fun onClose() { status = "验证已关闭，可重新打开" }
                        }, "HyGt")
                        // 页面必须来自真实 https origin，否则极验 v4 的 XHR 会被 CORS 拒绝（file:// / data: 的 origin 都是 null）。
                        // 用 WebViewClient 拦截 https://gcaptcha4.geetest.com/hygen_gt.html 返回本地 html，
                        // 这样页面 origin = https://gcaptcha4.geetest.com，与极验接口同源。
                        webViewClient = object : android.webkit.WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?, request: android.webkit.WebResourceRequest?,
                            ): android.webkit.WebResourceResponse? {
                                val url = request?.url?.toString() ?: return null
                                if (url == "https://gcaptcha4.geetest.com/hygen_gt.html") {
                                    val html = runCatching {
                                        c.assets.open("hygen_gt.html").use { it.readBytes() }
                                    }.getOrNull() ?: return null
                                    return android.webkit.WebResourceResponse(
                                        "text/html", "utf-8", html.inputStream(),
                                    )
                                }
                                return null
                            }
                        }
                        loadUrl("https://gcaptcha4.geetest.com/hygen_gt.html")
                        web = this
                    }
                },
                modifier = Modifier.fillMaxWidth().height(420.dp),
            )
        }
    }

    // 参数到位后启动极验 v3
    LaunchedEffect(gt, web) {
        val g = gt ?: return@LaunchedEffect
        val w = web ?: return@LaunchedEffect
        // 页面 onload 自己会调 start()；这里在参数就绪后兜底再调一次（调用幂等）
        w.postDelayed({
            w.evaluateJavascript("if (typeof start === 'function') start()", null)
        }, 500)
    }
}
