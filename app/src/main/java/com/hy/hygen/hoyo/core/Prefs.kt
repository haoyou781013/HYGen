package com.hy.hygen.hoyo.core

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/** 一个偏好键：名字、默认值。类型由默认值决定。 */
class PrefKey<T : Any>(val name: String, val default: T)

/**
 * 原版把偏好分散在 5 个 DataStore 文件里（见 recovery 分析）。
 * 本工程合并为一个 DataStore，并把重名的 version / ignore 改成 updateVersion / ignoredVersions。
 */
object PrefKeys {
    val version = PrefKey("version", "x")
    val mid = PrefKey("mid", "x")
    val stoken = PrefKey("stoken", "x")
    val randomId = PrefKey("randomID", "x")
    val showUrl = PrefKey("showUrlSwitchState", false)
    val jumpToWx = PrefKey("jumpToWxSwitchState", true)
    val fp = PrefKey("fp", "")
    val userList = PrefKey("userList", "{}")
    val gameAccountList = PrefKey("gameAccountList", "[]")
    val getUrlCount = PrefKey("getUrlCount", 0)
    val adbExecMode = PrefKey("adbExecMode", 0)
    val androidId = PrefKey("androidId", "")
    val fpSeedId = PrefKey("fpSeedId", "x")
    val fpSeedTime = PrefKey("fpSeedTime", 0L)
    val adbExecMethod = PrefKey("adbExecMethod", 0)
    val showDonateTipSwitch = PrefKey("showDonateTipSwitch", false)
    val showDonateTip = PrefKey("showDonateTip", true)
    val starPromptShown = PrefKey("starPromptShown", false)
    val starRailNoticeShown = PrefKey("starRailNoticeShown", false)
    val wxAppConfig = PrefKey("wxAppConfig", "{}")
    val defaultPage = PrefKey("defaultPage", 0)
    /** 更新弹窗被「取消」的时间戳；同一天内不再弹，跨天恢复。 */
    val updateDismissedAt = PrefKey("updateDismissedAt", 0L)
    val ignoreShizukuver = PrefKey("ignoreShizukuver", 0)
    val ignoreMsgList = PrefKey("ignoreMsgList", "")
    val interfaceStyle = PrefKey("interfaceStyle", 1)
    val theme = PrefKey("theme", 3)
    val bgImgDark = PrefKey("bgImgDark", true)
    val bgImgColor = PrefKey("bgImgColor", 0L)
    val rgbSpeed = PrefKey("rgbSpeed", 1.0f)
    val cardAlphaNormal = PrefKey("cardAlphaForNormal", 0.5f)
    val cardAlphaBgimg = PrefKey("cardAlphaForBgimg", 0.5f)
    val accentColor = PrefKey("accentColorL", 0xFF1289F9L)
    /** 背景图片源：0 内置随机壁纸（默认），1 自定义图片。 */
    val imageSource = PrefKey("imageSource", 0)
    /** 内置壁纸的缓存时间，超过一天重新拉取。 */
    val wallpaperAt = PrefKey("wallpaperAt", 0L)
    val accentColorMode = PrefKey("accentColorMode", 3)
    val updateVersion = PrefKey("updateVersion", -1)
    val ignoredVersions = PrefKey("ignoredVersions", "[]")
    /** 公告与更新数据源，0 = CNB（默认），1 = GitHub。 */
    val updateSource = PrefKey("updateSource", 0)
    /** 已缓存的公告正文与哈希，每次启动与云端对比，哈希变了才展示。 */
    val announcementText = PrefKey("announcementText", "")
    val announcementHash = PrefKey("announcementHash", "")
    val order = PrefKey("order", "{}")
    val bgImageVersion = PrefKey("bgImageVersion", 0)
    val jumpTarget = PrefKey("jumpTarget", "")
    val privacyAgreed = PrefKey("privacyAgreed", false)
    val accentFromWallpaper = PrefKey("accentFromWallpaper", false)
    /** 0 = 应用内背景图取色（默认），1 = 系统壁纸取色，2 = 自定义颜色 */
    val accentSource = PrefKey("accentSource", 0)
    val fpVersion = PrefKey("fpVersion", 0)
    val announce = PrefKey("announce", "{\"adb\":[],\"cloud\":[],\"local\":[]}")
}



/**
 * 极简偏好存储（SharedPreferences 版）：
 * 保持与上游 HoYoGet-Next 的 Prefs 相同的 get/set/setNow 语义，
 * 但去掉了 DataStore 依赖（本工程只用到同步读写的那部分）。
 */
class Prefs(private val context: Context, @Suppress("unused") private val scope: kotlinx.coroutines.CoroutineScope) {
    private val sp = context.getSharedPreferences("hoyoget", Context.MODE_PRIVATE)
    private val _loaded = MutableStateFlow(true)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> read(key: PrefKey<T>): T = when (key.default) {
        is String -> sp.getString(key.name, key.default) ?: key.default
        is Boolean -> sp.getBoolean(key.name, key.default)
        is Int -> sp.getInt(key.name, key.default)
        is Long -> sp.getLong(key.name, key.default)
        is Float -> sp.getFloat(key.name, key.default)
        else -> key.default
    } as T

    private fun <T : Any> write(key: PrefKey<T>, value: T) {
        sp.edit().apply {
            when (value) {
                is String -> putString(key.name, value)
                is Boolean -> putBoolean(key.name, value)
                is Int -> putInt(key.name, value)
                is Long -> putLong(key.name, value)
                is Float -> putFloat(key.name, value)
            }
        }.apply()
    }

    suspend fun <T : Any> get(key: PrefKey<T>): T = read(key)
    fun <T : Any> set(key: PrefKey<T>, value: T) = write(key, value)
    suspend fun <T : Any> setNow(key: PrefKey<T>, value: T) = write(key, value)
    suspend fun clearAll() = sp.edit().clear().apply()
}
