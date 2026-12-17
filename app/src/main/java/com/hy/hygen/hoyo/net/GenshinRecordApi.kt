package com.hy.hygen.hoyo.net

import com.hy.hygen.hoyo.core.GameRole
import com.hy.hygen.hoyo.core.PrefKeys
import com.hy.hygen.hoyo.core.Prefs
import com.hy.hygen.hoyo.core.UserAccount
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import kotlin.random.Random

/**
 * 米游社原神战绩接口（api-takumi-record，同米游社 App「原神战绩」页）：
 *   GET  /index?role_id&server           活跃/深渊/剧诗/角色数/成就/世界探索
 *   POST /character/list  {role_id,server}  角色详情（武器/圣遗物/命座/天赋）
 *   GET  /dailyNote?role_id&server       实时便笺（树脂/派遣/洞天/委托）
 *
 * 签名：game_record 专用 **DS2**（与社区「4X salt」一致，恒定
 *   salt = xV8v4Qu54lUKrEYFZkJhB8cuOh9Asafs；
 *   md5("salt=$salt&t=$t&r=$r&b=$body&q=$query")，DS = "t,r,md5"；
 *   query 按 key 字母序、URL 编码；GET 的 b 为空串，POST 的 b 与实际发送串一致。
 * 请求头：x-rpc-app_version=2.11.1、client_type=5、platform=4、device_id(UUID，持久)、device_fp、Referer webstatic。
 */
object GenshinRecordApi {
    private const val BASE = "https://api-takumi-record.mihoyo.com/game_record/app/genshin/api/"
    private const val SALT = "xV8v4Qu54lUKrEYFZkJhB8cuOh9Asafs"
    private const val APP_VERSION = "2.11.1"

    class ApiException(val code: Int, message: String) : Exception("$message（retcode=$code）")

    /** 验证通过后拿到的 x-rpc-challenge（后续业务请求携带）。 */
    @Volatile var challenge: String = ""

    /** game_record DS2 签名。 */
    private fun ds(query: Map<String, String>, body: String): String {
        val t = System.currentTimeMillis() / 1000
        val r = Random.nextInt(100001, 200001)
        val q = query.entries.sortedBy { it.key }
            .joinToString("&") { (k, v) -> "$k=" + URLEncoder.encode(v, "UTF-8") }
        val raw = "salt=$SALT&t=$t&r=$r&b=$body&q=$q"
        val md = MessageDigest.getInstance("MD5").digest(raw.toByteArray(Charsets.UTF_8))
        val hex = md.joinToString("") { String.format(Locale.ROOT, "%02x", it) }
        return "$t,$r,$hex"
    }

    private fun cookieSchemes(u: UserAccount): List<String> {
        val list = mutableListOf<String>()
        if (u.mid.isNotBlank() && u.ltoken.isNotBlank()) {
            list += buildString {
                if (u.mysUid.isNotBlank()) append("ltuid_v2=${u.mysUid}; ")
                if (u.mysUid.isNotBlank()) append("account_id_v2=${u.mysUid}; ")
                append("ltoken_v2=${u.ltoken}; ltmid_v2=${u.mid}")
                if (u.mid.isNotBlank()) append("; account_mid_v2=${u.mid}")
                if (u.cookieToken.isNotBlank()) append("; cookie_token_v2=${u.cookieToken}")
            }
        }
        if (u.mysUid.isNotBlank() && u.ltoken.isNotBlank()) {
            list += "ltuid=${u.mysUid}; ltoken=${u.ltoken}"
        }
        if (u.mysUid.isNotBlank() && u.stoken.isNotBlank()) {
            list += "stuid=${u.mysUid}; stoken=${u.stoken}"
        }
        if (u.mysUid.isNotBlank() && u.cookieToken.isNotBlank()) {
            list += "account_id=${u.mysUid}; cookie_token=${u.cookieToken}"
        }
        return list
    }

    private suspend fun headers(u: UserAccount, prefs: Prefs?, cookie: String, q: Map<String, String>, body: String): MutableMap<String, String> {
        // 与登录（PassportApi.deviceId() → Prefs.androidId）保持同一设备 id，风控按设备一致校验
        val deviceId = prefs?.let { runCatching { it.get(PrefKeys.androidId) }.getOrNull() }.orEmpty()
            .ifBlank { "00000000-0000-0000-0000-000000000000" }
        val fp = prefs?.let { runCatching { it.get(PrefKeys.fp) }.getOrNull() }.orEmpty()
        return mutableMapOf(
            "User-Agent" to Http.UA,
            "Referer" to "https://webstatic.mihoyo.com/",
            "X-Requested-With" to "com.mihoyo.hyperion",
            "Accept" to "application/json",
            "Content-Type" to "application/json",
            "x-rpc-app_version" to APP_VERSION,
            "x-rpc-client_type" to "5",
            "x-rpc-platform" to "4",
            "x-rpc-device_id" to deviceId,
            "x-rpc-device_fp" to fp,
            "DS" to ds(q, body),
            "Cookie" to cookie,
        ).apply {
            if (challenge.isNotBlank()) put("x-rpc-challenge", challenge)
        }
    }

    private fun check(root: JSONObject): JSONObject {
        val code = root.optInt("retcode", -1)
        if (code != 0) {
            val msg = root.optString("message").ifBlank {
                if (code == 1034) "请求遇到验证码（风控）" else "请求失败"
            }
            throw ApiException(code, msg)
        }
        return root.optJSONObject("data") ?: JSONObject()
    }

    private fun requireRole(role: GameRole?): GameRole =
        role?.takeIf { it.uid.isNotBlank() && it.region.isNotBlank() }
            ?: throw ApiException(-1, "未选择原神角色")

    private suspend fun call(
        u: UserAccount, prefs: Prefs?, role: GameRole?,
        path: String, isPost: Boolean,
    ): JSONObject {
        val r = requireRole(role)
        val q = mapOf("role_id" to r.uid, "server" to r.region)
        val url = BASE + path + "?" + q.entries.joinToString("&") { (k, v) -> "$k=$v" }
        val body = if (isPost) JSONObject().put("role_id", r.uid).put("server", r.region).toString() else ""
        var last: Exception? = null
        for (cookie in cookieSchemes(u)) {
            try {
                val h = headers(u, prefs, cookie, q, body)
                val root = if (isPost) Http.postJson(BASE + path, JSONObject(body), h)
                else Http.getJson(url, h)
                return check(root)
            } catch (e: Exception) {
                last = e
                if (e is ApiException && (e.code == 1034 || e.code == 10001 || e.code == -100)) {
                    // 风控/登录问题：换 Cookie 方案无意义，直接抛
                    if (e.code == 1034) throw e
                }
            }
        }
        throw last ?: ApiException(-1, "请求失败")
    }

    suspend fun index(u: UserAccount, prefs: Prefs?, role: GameRole?): JSONObject =
        call(u, prefs, role, "index", false)

    suspend fun characters(u: UserAccount, prefs: Prefs?, role: GameRole?): JSONObject =
        call(u, prefs, role, "character/list", true)

    suspend fun dailyNote(u: UserAccount, prefs: Prefs?, role: GameRole?): JSONObject =
        call(u, prefs, role, "dailyNote", false)

    // ---------- 风控验证（1034 → 极验） ----------

    /** 创建验证：返回 {gt, challenge, new_captcha}（极验 v3）。 */
    suspend fun createVerification(
        u: UserAccount, prefs: Prefs?, path: String, trace: String,
    ): JSONObject {
        var last: Exception? = null
        for (cookie in cookieSchemes(u)) {
            try {
                val q = mapOf("is_high" to "true")
                val h = headers(u, prefs, cookie, q, "")
                h.remove("Content-Type")
                h["x-rpc-challenge_game"] = "2"
                h["x-rpc-challenge_path"] = path
                h["x-rpc-challenge_trace"] = trace
                h["x-rpc-page"] = "/ys"
                val root = Http.getJson(
                    "https://api-takumi-record.mihoyo.com/game_record/card/wapi/createVerification?is_high=true", h,
                )
                return check(root)
            } catch (e: Exception) { last = e }
        }
        throw last ?: ApiException(-1, "创建验证失败")
    }

    /** 提交极验结果（geetest_challenge / geetest_validate / geetest_seccode）→ 返回 x-rpc-challenge 字符串。 */
    suspend fun verifyVerification(
        u: UserAccount, prefs: Prefs?, validate: JSONObject, path: String, trace: String,
    ): String {
        var last: Exception? = null
        for (cookie in cookieSchemes(u)) {
            try {
                val body = validate.toString()
                val h = headers(u, prefs, cookie, emptyMap(), body)
                h["x-rpc-challenge_game"] = "2"
                h["x-rpc-challenge_path"] = path
                h["x-rpc-challenge_trace"] = trace
                h["x-rpc-page"] = "/ys"
                val root = Http.postJson(
                    "https://api-takumi-record.mihoyo.com/game_record/card/wapi/verifyVerification", validate, h,
                )
                val code = root.optInt("retcode", -1)
                if (code != 0) throw ApiException(code, root.optString("message").ifBlank { "验证失败" })
                val tok = root.optString("data").ifBlank {
                    root.optJSONObject("data")?.optString("challenge").orEmpty()
                }
                if (tok.isBlank()) throw ApiException(-1, "验证未返回挑战令牌")
                return tok
            } catch (e: Exception) { last = e }
        }
        throw last ?: ApiException(-1, "验证失败")
    }
}
