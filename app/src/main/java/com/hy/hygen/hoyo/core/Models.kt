package com.hy.hygen.hoyo.core

import org.json.JSONArray
import org.json.JSONObject

/** 米游社账号（一个 mid 一条）。 */
data class UserAccount(
    val mid: String,
    val nickname: String,
    val mysUid: String = "",
    val avatar: String = "",
    val stoken: String = "",
    val cookieToken: String = "",
    val ltoken: String = "",
    val pendant: String = "",
    val loginTime: Long = 0L,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("mid", mid)
        put("nickname", nickname)
        put("mysuid", mysUid)
        put("avatar", avatar)
        put("stoken", stoken)
        put("cookieToken", cookieToken)
        put("ltoken", ltoken)
        put("pendant", pendant)
        put("loginTime", loginTime)
    }

    companion object {
        fun fromJson(mid: String, o: JSONObject): UserAccount = UserAccount(
            mid = mid,
            nickname = o.optString("nickname", ""),
            mysUid = o.optString("mysuid", o.optString("uid", "")),
            avatar = o.optString("avatar", ""),
            stoken = o.optString("stoken", ""),
            cookieToken = o.optString("cookieToken", ""),
            ltoken = o.optString("ltoken", ""),
            pendant = o.optString("pendant", ""),
            loginTime = o.optLong("loginTime", 0L),
        )
    }
}

/** 一个游戏角色（原神/绝区零/星穹铁道）。字段名沿用原版 gameAccountList 的键名。 */
data class GameRole(
    val gameBiz: String,
    val uid: String,
    val nickname: String,
    val gameType: String,
    val level: String,
    val region: String,
    val regionName: String,
) {
    val displayGame: String
        get() = when {
            gameBiz.startsWith("hk4e") -> "原神"
            gameBiz.startsWith("hkrpg") -> "崩铁"
            gameBiz.startsWith("nap") -> "绝区零"
            else -> "未知游戏"
        }

    val isGlobal: Boolean get() = gameBiz.endsWith("_global")

    fun toJson(): JSONObject = JSONObject().apply {
        put("gamebiz", gameBiz)
        put("uid", uid)
        put("nickname", nickname)
        put("gametype", gameType)
        put("gamelevel", level)
        put("region", region)
        put("regionname", regionName)
    }

    companion object {
        fun fromJson(o: JSONObject): GameRole = GameRole(
            gameBiz = o.optString("gamebiz", "unknown"),
            uid = o.optString("uid", ""),
            nickname = o.optString("nickname", ""),
            gameType = o.optString("gametype", ""),
            level = o.optString("gamelevel", ""),
            region = o.optString("region", ""),
            regionName = o.optString("regionname", ""),
        )

        fun listFromJson(raw: String): List<GameRole> = try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::fromJson) }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/** 一次成功获取到的抽卡记录链接。 */
data class GachaLink(
    val url: String,
    val source: LinkSource,
    val time: Long = System.currentTimeMillis(),
    val gameHint: String = "",
)

enum class LinkSource(val key: String, val label: String) {
    ADB("adb", "ADB 获取"),
    CLOUD("cloud", "云游戏获取"),
    LOCAL("local", "账号登录获取");

    companion object {
        fun of(key: String): LinkSource = entries.firstOrNull { it.key == key } ?: ADB
    }
}

/** 后端公告/消息。 */
data class Announcement(
    val id: String,
    val title: String,
    val content: String,
    val time: Long,
    val important: Boolean = false,
)

/** 更新信息，全部来自最新 Release。 */
data class UpdateInfo(
    /** 云端版本号，如 1.0.0（tag 去掉前缀 v）。 */
    val versionName: String,
    /** Release 标签，如 v1.0.0。 */
    val tag: String,
    /** 制品直链，按「源地址」选 CNB / GitHub。 */
    val downloadUrl: String,
    val changelog: String,
)

/** 背景图片源：内置随机壁纸 / 自定义图片。 */
enum class ImageSource(val value: Int, val label: String) {
    BuiltIn(0, "内置随机背景图"),
    Custom(1, "自定义图片");

    companion object {
        fun of(v: Int): ImageSource = entries.getOrNull(v) ?: BuiltIn
    }
}

/** 公告与更新的数据源：默认 CNB（国内访问快），另一个是 GitHub。 */
enum class UpdateSource(val value: Int, val label: String) {
    CNB(0, "CNB"),
    GITHUB(1, "GitHub");

    companion object {
        fun of(value: Int): UpdateSource = entries.firstOrNull { it.value == value } ?: CNB
    }
}

/** 微信/小程序跳转目标。 */
data class JumpTarget(val kind: String, val name: String, val path: String)

/** 云游戏条目。 */
data class CloudGame(
    val key: String,
    val name: String,
    val url: String,
    val packageName: String,
)

object Games {
    /** 原版 jl0 的映射。 */
    val bizNames: Map<String, String> = linkedMapOf(
        "hk4e_cn" to "原神-国服",
        "hk4e_global" to "原神-国际服",
        "hkrpg_cn" to "崩铁-国服",
        "hkrpg_global" to "崩铁-国际服",
        "nap_cn" to "绝区零-国服",
        "nap_global" to "绝区零-国际服",
        "unknown" to "未知游戏",
    )

    fun bizName(biz: String): String = bizNames[biz] ?: bizNames["unknown"]!!

    val clouds = listOf(
        CloudGame("ys", "云·原神", "https://ys.mihoyo.com/cloud/#/", "com.miHoYo.cloudgames.ys"),
        CloudGame("sr", "云·星穹铁道", "https://sr.mihoyo.com/cloud/#/", "com.miHoYo.cloudgames.hkrpg"),
    )
}