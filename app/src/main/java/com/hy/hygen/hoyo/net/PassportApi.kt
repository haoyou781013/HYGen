package com.hy.hygen.hoyo.net

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Base64
import com.hy.hygen.hoyo.core.PrefKeys
import com.hy.hygen.hoyo.core.Prefs
import org.json.JSONObject
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import javax.crypto.Cipher

/**
 * 米哈游 passport 登录接口。
 * 每个请求的 header 集合都逐字对齐原版（va.java / v60.java / h20.java），
 * 不要复用同一套“公共头”，否则会多出服务端不认识的 DS/设备头。
 */
class PassportApi(private val context: Context, private val prefs: Prefs) {

    companion object {
        const val APP_ID_BBS = "bll8iq97cem8"
        const val APP_ID_QR = "ddxf5dufpuyo"
        private const val RSA_PUBLIC_KEY =
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDDvekdPMHN3AYhm/vktJT+YJr7cI5DcsNKqdsx5DZX0gDuWFuIjzdwButrIYPNmRJ1G8ybDIF7oDW2eEpm5sMbL9zs9ExXCdvqrn51qELbqj0XxtMTIpaCHFSI50PfPpTFV9Xt/hmyVwokoOXFlAEgCn+QCgGs52bFoYMtyi+xEQIDAQAB"
        private const val SDK_VERSION = "2.42.0"
        private const val SYS_VERSION = "16.1"
    }

    @Volatile
    var lastCookieToken: String = ""
        private set

    class LoginResult(
        val stoken: String,
        val mid: String,
        val nickname: String = "",
        val uidHint: String = "",
    )
    class QrTicket(val url: String, val ticket: String)
    class QrStatus(
        val state: QrState,
        val stoken: String = "",
        val mid: String = "",
        val message: String = "",
        val nickname: String = "",
        val uidHint: String = "",
    )

    enum class QrState { INIT, SCANNED, CONFIRMED, EXPIRED, ERROR }

    /** 服务端下发的人机验证参数（X-Rpc-Aigis）。 */
    class AigisChallenge(val sessionId: String, val gt: String, val riskType: String, val useV4: Boolean)

    sealed interface PasswordResult {
        class Success(val stoken: String, val mid: String) : PasswordResult
        class NeedAigis(val challenge: AigisChallenge) : PasswordResult
        class Failed(val message: String, val code: Int) : PasswordResult
    }

    sealed interface SmsResult {
        data object Sent : SmsResult
        class NeedAigis(val challenge: AigisChallenge) : SmsResult
        class Failed(val message: String) : SmsResult
    }

    /** 解析响应头 X-Rpc-Aigis（原版 v60.I 的 -3101 分支）。 */
    fun parseAigis(headers: Map<String, String>): AigisChallenge? = runCatching {
        val raw = headers.entries.firstOrNull { it.key.equals("X-Rpc-Aigis", true) }?.value ?: return null
        val outer = JSONObject(raw)
        val sessionId = outer.getString("session_id")
        val data = JSONObject(outer.getString("data"))
        if (data.optInt("success") != 1 || !data.optBoolean("use_v4")) return null
        AigisChallenge(
            sessionId = sessionId,
            gt = data.getString("gt"),
            riskType = data.getString("risk_type"),
            useV4 = true,
        )
    }.getOrNull()

    /**
     * 官方 RSAUtils.encryptByPublicKey：
     *   RSA/None/PKCS1Padding + Base64.NO_WRAP
     * 必须用 NO_WRAP（0 会每 76 字符插换行，服务端解密后得到乱码 → -3002 账号格式错误）。
     */
    fun rsa(s: String): String {
        val key = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(Base64.decode(RSA_PUBLIC_KEY, Base64.NO_WRAP)))
        val cipher = Cipher.getInstance("RSA/None/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return Base64.encodeToString(cipher.doFinal(s.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    suspend fun deviceId(): String {
        var id = prefs.get(PrefKeys.androidId)
        if (id.isBlank()) {
            id = runCatching {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            }.getOrNull().orEmpty()
            if (id.isBlank()) id = UUID.randomUUID().toString()
            prefs.setNow(PrefKeys.androidId, id)
        }
        return id
    }

    suspend fun deviceFp(): String = DeviceFp.ensure(context, prefs, deviceId())

    fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}"

    private fun deviceModel(): String = Build.MODEL ?: "Unknown"

    /** 官方账号 SDK 的公共头（RequestUtils.getHeader）。 */
    private suspend fun porteHeaders(): MutableMap<String, String> {
        fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
        return mutableMapOf(
            "x-rpc-app_id" to APP_ID_BBS,
            "x-rpc-client_type" to "2",
            "x-rpc-device_id" to enc(deviceId()),
            "x-rpc-device_fp" to enc(deviceFp()),
            "x-rpc-device_name" to enc(deviceName()),
            "x-rpc-device_model" to enc(deviceModel()),
            "x-rpc-sys_version" to enc(Build.VERSION.RELEASE ?: "15"),
            "x-rpc-game_biz" to "bbs_cn",
            "x-rpc-app_version" to AppVersion.BBS,
            "x-rpc-sdk_version" to AppVersion.ACCOUNT_SDK,
            "x-rpc-lifecycle_id" to DsV2.lifecycleId,
            "x-rpc-account_version" to AppVersion.ACCOUNT_SDK,
            "Accept" to "application/json",
            "Content-Type" to "application/json",
            "User-Agent" to Http.UA,
        )
    }

    private suspend fun deviceHeaders(includeFp: Boolean = true): MutableMap<String, String> = mutableMapOf<String, String>().apply {
        put("User-Agent", Http.UA)
        put("Accept", "application/json")
        put("x-rpc-device_id", deviceId())
        if (includeFp) {
            put("x-rpc-device_fp", deviceFp())
            put("x-rpc-device_name", deviceName())
            put("x-rpc-device_model", deviceModel())
        }
    }

    // ---------- 扫码 ----------

    /** createQRLogin：body "{}"，仅 9 个 header，无 DS（va.java:case 11）。 */
    suspend fun createQrLogin(): QrTicket {
        val headers = deviceHeaders().apply {
            put("Content-Type", "application/json")
            put("x-rpc-app_id", APP_ID_QR)
            put("x-rpc-client_type", "3")
        }
        val root = Http.postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/createQRLogin",
            JSONObject(),
            headers,
        )
        if (root.optInt("retcode") != 0) {
            throw Http.HttpException(root.optInt("retcode"), root.optString("message"))
        }
        val data = root.getJSONObject("data")
        return QrTicket(data.getString("url"), data.optString("ticket"))
    }

    /** queryQRLoginStatus：body {"ticket": ...}，client_type 3（h20.java）。 */
    suspend fun queryQrStatus(ticket: String): QrStatus {
        val headers = deviceHeaders().apply {
            put("Content-Type", "application/json")
            put("x-rpc-app_id", APP_ID_QR)
            put("x-rpc-client_type", "3")
        }
        val root = Http.postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/queryQRLoginStatus",
            JSONObject().put("ticket", ticket),
            headers,
        )
        val code = root.optInt("retcode")
        if (code == -3501) return QrStatus(QrState.EXPIRED)
        if (code != 0) return QrStatus(QrState.ERROR, message = root.optString("message"))
        val data = root.getJSONObject("data")
        return when (val s = data.optString("status")) {
            "Init", "Created" -> QrStatus(QrState.INIT)
            "Scanned" -> QrStatus(QrState.SCANNED)
            "Confirmed" -> {
                val token = data.getJSONArray("tokens").getJSONObject(0).getString("token")
                val info = data.optJSONObject("user_info")
                val mid = info?.optString("mid").orEmpty()
                QrStatus(
                    QrState.CONFIRMED, token, mid,
                    nickname = firstNonBlank(info, "nickname", "name"),
                    uidHint = firstNonBlank(info, "uid", "account_id", "ltuid"),
                )
            }
            else -> QrStatus(QrState.INIT, message = s)
        }
    }

    // ---------- 短信 ----------

    /** createLoginCaptcha：mobile/area_code 均 RSA 加密；x-rpc-aigis 可为空串。 */
    suspend fun sendSmsCaptcha(mobile: String, aigis: String = ""): SmsResult {
        val body = JSONObject()
            .put("mobile", rsa(mobile))
            .put("area_code", rsa("+86"))
        val headers = porteHeaders()
        headers["DS"] = DsV2.sign(body.toString())
        headers["x-rpc-aigis"] = aigis
        val res = Http.postJsonWithHeaders(
            "https://passport-api.mihoyo.com/account/ma-cn-verifier/verifier/createLoginCaptcha",
            body,
            headers,
        )
        val code = res.json.optInt("retcode")
        if (code == 0) return SmsResult.Sent
        if (code == -3101 && aigis.isBlank()) {
            val challenge = parseAigis(res.headers)
            if (challenge != null) return SmsResult.NeedAigis(challenge)
        }
        return SmsResult.Failed(res.json.optString("message").ifBlank { "请求验证码失败" })
    }

    /** loginByMobileCaptcha（v60.z）。 */
    suspend fun loginBySms(mobile: String, captcha: String): LoginResult {
        val body = JSONObject()
            .put("area_code", rsa("+86"))
            .put("mobile", rsa(mobile))
            .put("action_type", "login_by_mobile_captcha")
            .put("captcha", captcha)
        val headers = porteHeaders()
        headers["DS"] = DsV2.sign(body.toString())
        val root = Http.postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/loginByMobileCaptcha",
            body,
            headers,
        )
        if (root.optInt("retcode") != 0) {
            throw Http.HttpException(root.optInt("retcode"), root.optString("message"))
        }
        val data = root.getJSONObject("data")
        android.util.Log.i(
            "HoYoGet NextLogin",
            "loginBySms data keys=" + data.keys().asSequence().toList() +
                " token keys=" + (data.optJSONObject("token")?.keys()?.asSequence()?.toList() ?: emptyList<String>()) +
                " user_info keys=" + (data.optJSONObject("user_info")?.keys()?.asSequence()?.toList() ?: emptyList<String>()),
        )
        val info = data.optJSONObject("user_info")
        return LoginResult(
            data.getJSONObject("token").getString("token"),
            info?.optString("mid").orEmpty(),
            nickname = firstNonBlank(info, "nickname", "name"),
            uidHint = firstNonBlank(info, "uid", "account_id", "ltuid"),
        )
    }

    // ---------- 密码 ----------

    /** loginByPassword（v60.y）：account/password 均 RSA 加密；-3101 时返回人机验证挑战。 */
    suspend fun loginByPasswordEx(account: String, password: String, aigis: String = ""): PasswordResult {
        val body = JSONObject()
            .put("account", rsa(account))
            .put("password", rsa(password))
        val headers = porteHeaders()
        headers["DS"] = DsV2.sign(body.toString())
        headers["x-rpc-aigis"] = aigis
        val res = Http.postJsonWithHeaders(
            "https://passport-api.mihoyo.com/account/ma-cn-passport/app/loginByPassword",
            body,
            headers,
        )
        val code = res.json.optInt("retcode")
        return when {
            code == 0 -> {
                val data = res.json.getJSONObject("data")
                PasswordResult.Success(
                    data.getJSONObject("token").getString("token"),
                    data.getJSONObject("user_info").getString("mid"),
                )
            }
            code == -3101 && aigis.isBlank() -> {
                val challenge = parseAigis(res.headers)
                if (challenge != null) PasswordResult.NeedAigis(challenge)
                else PasswordResult.Failed("无法使用人机验证", code)
            }
            code == -3235 -> PasswordResult.Failed("请在新设备登录验证后重试", code)
            else -> PasswordResult.Failed(res.json.optString("message").ifBlank { "账号密码登录失败" } + "($code)", code)
        }
    }

    // ---------- 账号信息 ----------

    /**
     * stoken -> 米游社 uid（ltuid）+ cookie_token。
     * 完全按官方 LoginManager.getCookieTokenBySTokenV1：
     *   GET /account/auth/api/getCookieAccountInfoBySToken
     *   DS = createSign(emptyMap())，Cookie = "stoken=<token>;mid=<mid>"
     */
    suspend fun cookieAccountInfo(stoken: String, mid: String): String {
        val headers = porteHeaders()
        headers["DS"] = DsV2.sign()
        headers["Cookie"] = "stoken=$stoken;mid=$mid"
        val root = Http.getJson(
            "https://passport-api.mihoyo.com/account/auth/api/getCookieAccountInfoBySToken",
            headers,
        )
        android.util.Log.i("HoYoGet NextLogin", "getCookieAccountInfoBySToken -> " + root.optInt("retcode") + " " + root.optString("message"))
        if (root.optInt("retcode") != 0) {
            throw Http.HttpException(root.optInt("retcode"), root.optString("message"))
        }
        val data = root.optJSONObject("data") ?: throw Http.HttpException(-1, "返回数据为空")
        val uid = data.optString("uid")
        lastCookieToken = data.optString("cookie_token")
        if (uid.isBlank()) throw Http.HttpException(-1, "未返回 uid")
        return uid
    }

    /**
     * 只带 stoken Cookie 获取「当前登录用户」的社区资料（SDK 里 uid 是可选参数）。
     * 返回 uid / nickname / avatar；失败返回 null。
     */
    suspend fun selfProfile(stoken: String, mid: String): Triple<String, String, String>? {
        // 先用「网页端等价」的 client_type 4（不签名）尝试多种 Cookie 命名，
        // App 登录拿到的 token 有可能本身就是 ltoken_v2 / cookie_token_v2。
        val webHeaders = mutableMapOf(
            "Accept" to "application/json, text/plain, */*",
            "Accept-Language" to "zh-CN,zh;q=0.9",
            "Origin" to "https://www.miyoushe.com",
            "Referer" to "https://www.miyoushe.com/",
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36",
            "x-rpc-app_version" to "2.102.0",
            "x-rpc-client_type" to "4",
            "x-rpc-device_fp" to deviceFp(),
            "x-rpc-device_id" to deviceId(),
        )
        val webCookies = listOf(
            "ltmid_v2=$mid; ltoken_v2=$stoken",
            "ltmid_v2=$mid; cookie_token_v2=$stoken",
            "ltuid_v2=$mid; ltoken_v2=$stoken",
            "mid=$mid; stoken=$stoken",
            "ltmid_v2=$mid; ltoken_v2=$stoken; cookie_token_v2=$stoken",
        )
        for (cookie in webCookies) {
            val headers = webHeaders.toMutableMap()
            headers["Cookie"] = cookie
            val root = runCatching {
                Http.getJson("https://bbs-api.miyoushe.com/user/wapi/getUserFullInfo?gids=2", headers)
            }.getOrNull() ?: continue
            val code = root.optInt("retcode", -1)
            android.util.Log.i("HoYoGet NextLogin", "selfProfileWeb scheme=" + cookie.substringBefore("=") + " -> $code ${root.optString("message")}")
            if (code == 0) {
                val d = root.optJSONObject("data")?.optJSONObject("user_info") ?: continue
                val uid = d.optString("uid")
                if (uid.isNotBlank()) {
                    return Triple(uid, d.optString("nickname"), d.optString("avatar_url"))
                }
            }
        }
        return null
    }

    /**
     * 网页登录后的资料查询（实测可用）：
     *   GET https://bbs-api.miyoushe.com/user/wapi/getUserFullInfo?gids=2
     *   x-rpc-client_type: 4、x-rpc-app_version: 2.102.0、无 DS、浏览器 UA/Origin/Referer
     * 返回 data.user_info{uid,nickname,avatar_url}。
     */
    suspend fun webProfile(rawCookie: String): JSONObject? = runCatching {
        val cookieMap = rawCookie.split(";").mapNotNull {
            val i = it.indexOf('=')
            if (i > 0) it.substring(0, i).trim() to it.substring(i + 1).trim() else null
        }.toMap()
        val deviceFp = cookieMap["DEVICEFP"].orEmpty().ifBlank { DeviceFp.ensure(context, prefs, deviceId()) }
        val deviceId = cookieMap["_MHYUUID"].orEmpty().ifBlank { deviceId() }
        val headers = mutableMapOf(
            "Accept" to "application/json, text/plain, */*",
            "Accept-Language" to "zh-CN,zh;q=0.9",
            "Origin" to "https://www.miyoushe.com",
            "Referer" to "https://www.miyoushe.com/",
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36",
            "x-rpc-app_version" to "2.102.0",
            "x-rpc-client_type" to "4",
            "x-rpc-device_fp" to deviceFp,
            "x-rpc-device_id" to deviceId,
            "Cookie" to rawCookie,
        )
        val root = Http.getJson("https://bbs-api.miyoushe.com/user/wapi/getUserFullInfo?gids=2", headers)
        android.util.Log.i("HoYoGet NextLogin", "webProfile -> " + root.optInt("retcode") + " " + root.optString("message"))
        if (root.optInt("retcode") == 0) root.optJSONObject("data")?.optJSONObject("user_info") else null
    }.getOrNull()

    /** 用完整网页 Cookie 查询用户资料（网页登录后的昵称/头像）。 */
    suspend fun userFullInfoByCookie(uid: String, cookie: String): JSONObject? = runCatching {
        val headers = mutableMapOf(
            "User-Agent" to Http.UA,
            "Accept" to "application/json",
            "Referer" to "https://bbs.mihoyo.com/",
            "x-rpc-app_version" to Http.APP_VERSION,
            "x-rpc-client_type" to "5",
            "x-rpc-device_id" to deviceId(),
            "x-rpc-device_fp" to deviceFp(),
            "Cookie" to cookie,
        )
        val root = Http.getJson("https://bbs-api.miyoushe.com/user/wapi/getUserFullInfo?gids=2&uid=$uid", headers)
        android.util.Log.i("HoYoGet NextLogin", "userFullInfoByCookie -> " + root.optInt("retcode") + " " + root.optString("message"))
        if (root.optInt("retcode") == 0) root.optJSONObject("data") else null
    }.getOrNull()

    /** x-rpc-aigis = session_id + ";" + Base64(NO_WRAP, validateJson)（原版 zp2）。 */
    private fun firstNonBlank(o: JSONObject?, vararg keys: String): String {
        if (o == null) return ""
        for (k in keys) {
            val v = o.optString(k)
            if (v.isNotBlank() && v != "null") return v
        }
        return ""
    }

    /**
     * 官方会话 token 交换：POST /account/ma-cn-session/app/exchange
     * 与 LoginManager.getCookieTokenBySTokenV1/getLTokenBySTokenV1 一致：
     *   src_token = {token=<stoken>, token_type=1}
     *   dst_token_type: 2 = LTOKEN，4 = COOKIE_TOKEN
     */
    suspend fun exchangeToken(stoken: String, mid: String, dstTokenType: Int): String {
        val body = JSONObject()
            .put("dst_token_type", dstTokenType)
            .put("mid", mid)
            .put("src_token", JSONObject().put("token", stoken).put("token_type", 1))
        val headers = porteHeaders()
        headers["DS"] = DsV2.sign(body.toString())
        val root = Http.postJson(
            "https://passport-api.mihoyo.com/account/ma-cn-session/app/exchange",
            body,
            headers,
        )
        android.util.Log.i("HoYoGet NextLogin", "exchange dst=$dstTokenType -> " + root.optInt("retcode") + " " + root.optString("message"))
        if (root.optInt("retcode") != 0) {
            throw Http.HttpException(root.optInt("retcode"), root.optString("message"))
        }
        return root.getJSONObject("data").getJSONObject("token").getString("token")
    }

    /**
     * 用 ltoken_v2 读取当前用户资料（实测可用，绕开 -464 的 getCookieAccountInfoBySToken）：
     *   GET https://bbs-api.miyoushe.com/user/wapi/getUserFullInfo?gids=2
     *   Cookie: ltoken_v2=<ltoken>; ltmid_v2=<mid>
     *   x-rpc-client_type: 4，不签名
     * 返回 (uid, nickname, avatar_url)。
     */
    data class ProfileInfo(val uid: String, val nickname: String, val avatar: String, val pendant: String)

    suspend fun profileByLtoken(ltoken: String, mid: String): ProfileInfo? = runCatching {
        val deviceFp = DeviceFp.ensure(context, prefs, deviceId())
        val headers = mutableMapOf(
            "Accept" to "application/json, text/plain, */*",
            "Accept-Language" to "zh-CN,zh;q=0.9",
            "Origin" to "https://www.miyoushe.com",
            "Referer" to "https://www.miyoushe.com/",
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36",
            "x-rpc-app_version" to "2.102.0",
            "x-rpc-client_type" to "4",
            "x-rpc-device_fp" to deviceFp,
            "x-rpc-device_id" to deviceId(),
            "Cookie" to "ltoken_v2=$ltoken; ltmid_v2=$mid",
        )
        val root = Http.getJson("https://bbs-api.miyoushe.com/user/wapi/getUserFullInfo?gids=2", headers)
        android.util.Log.i("HoYoGet NextLogin", "profileByLtoken -> " + root.optInt("retcode") + " " + root.optString("message"))
        if (root.optInt("retcode") != 0) return null
        val ui = root.optJSONObject("data")?.optJSONObject("user_info") ?: return null
        val uid = ui.optString("uid")
        if (uid.isBlank()) return null
        ProfileInfo(uid, ui.optString("nickname"), ui.optString("avatar_url"), ui.optString("pendant"))
    }.getOrNull()

    /** getUserFullInfo：昵称/头像（用 uid 作为 Cookie）。 */
    suspend fun userFullInfo(uid: String): JSONObject? = runCatching {
        val headers = mutableMapOf(
            "User-Agent" to Http.UA,
            "Accept" to "application/json",
            "Referer" to "https://bbs.mihoyo.com/",
            "x-rpc-app_version" to Http.APP_VERSION,
            "x-rpc-client_type" to "5",
            "x-rpc-device_id" to deviceId(),
            "x-rpc-device_fp" to deviceFp(),
            "Cookie" to "account_id=$uid; ltuid=$uid",
        )
        val root = Http.getJson("https://bbs-api.miyoushe.com/user/wapi/getUserFullInfo?gids=2", headers)
        if (root.optInt("retcode") == 0) {
            val d = root.optJSONObject("data") ?: return null
            d.optJSONObject("user_info") ?: d
        } else null
    }.getOrNull()

    fun aigisHeader(sessionId: String, validateJson: String): String =
        sessionId + ";" + Base64.encodeToString(validateJson.toByteArray(Charsets.UTF_8), 2)
}