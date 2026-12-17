package com.hy.hygen.hoyo.net

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import com.hy.hygen.hoyo.core.PrefKeys
import com.hy.hygen.hoyo.core.Prefs
import org.json.JSONObject
import java.util.UUID

/**
 * 设备指纹注册：POST https://public-data-api.mihoyo.com/device-fp/api/getFp
 * 原版 v60.w() 会先注册指纹，再把返回值放进 x-rpc-device_fp；
 * 直接用随机串会被风控判为异常客户端（例如 -464）。
 */
object DeviceFp {

    suspend fun ensure(context: Context, prefs: Prefs, deviceId: String): String {
        val cached = prefs.get(PrefKeys.fp)
        val registered = prefs.get(PrefKeys.fpVersion) >= 1
        if (registered && cached.length in 9..64 && cached != "x") return cached

        var seedId = prefs.get(PrefKeys.fpSeedId)
        if (seedId.isBlank() || seedId == "x") {
            seedId = UUID.randomUUID().toString()
            prefs.setNow(PrefKeys.fpSeedId, seedId)
        }
        var seedTime = prefs.get(PrefKeys.fpSeedTime)
        if (seedTime <= 0L) {
            seedTime = System.currentTimeMillis()
            prefs.setNow(PrefKeys.fpSeedTime, seedTime)
        }

        val bbsDeviceId = UUID.nameUUIDFromBytes("$deviceId$seedId".toByteArray()).toString()
        val ext = extFields(context)

        val body = JSONObject()
            .put("app_name", "bbs_cn")
            .put("device_fp", "")
            .put("seed_id", seedId)
            .put("device_id", deviceId)
            .put("bbs_device_id", bbsDeviceId)
            .put("ext_fields", ext)
            .put("platform", "2")
            .put("seed_time", seedTime.toString())

        val headers = mapOf(
            "User-Agent" to Http.UA,
            "Content-Type" to "application/json",
            "x-rpc-app_version" to Http.APP_VERSION,
            "x-rpc-client_type" to "2",
            "x-requested-with" to "com.mihoyo.hyperion",
        )
        val res = runCatching {
            Http.postJson("https://public-data-api.mihoyo.com/device-fp/api/getFp", body, headers)
        }.getOrNull()
        android.util.Log.i("HoYoGet NextLogin", "getFp -> " + (res?.optInt("code") ?: -1) + " " + (res?.optString("message") ?: ""))
        val fp = res?.optJSONObject("data")?.optString("device_fp").orEmpty()
        if (fp.isNotBlank()) {
            prefs.setNow(PrefKeys.fp, fp)
            prefs.setNow(PrefKeys.fpVersion, 1)
            return fp
        }
        // 退化：使用 UUID（不理想，但保证请求可发出）
        val fallback = UUID.randomUUID().toString().replace("-", "")
        prefs.setNow(PrefKeys.fp, fallback)
        return fallback
    }

    private fun extFields(context: Context): String {
        val dm = DisplayMetrics()
        runCatching {
            (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                .defaultDisplay.getRealMetrics(dm)
        }
        val ext = JSONObject()
            .put("deviceName", Build.DEVICE)
            .put("model", Build.MODEL)
            .put("brand", Build.BRAND)
            .put("hardware", Build.HARDWARE)
            .put("deviceType", Build.TYPE)
            .put("productName", Build.PRODUCT)
            .put("board", Build.BOARD)
            .put("display", Build.DISPLAY)
            .put("screenSize", dm.widthPixels.toString() + "x" + dm.heightPixels)
            .put("isTablet", 0)
            .put("buildTime", Build.TIME.toString())
            .put("buildUser", Build.USER)
            .put("devId", "REL")
            .put("romCapacity", "unknown")
            .put("romRemain", "unknown")
            .put("ramRemain", "unknown")
            .put("aaid", "error_1008003")
            .put("proxyStatus", 0)
            .put("isRoot", 0)
        return ext.toString()
    }
}