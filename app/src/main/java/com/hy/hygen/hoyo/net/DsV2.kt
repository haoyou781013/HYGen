package com.hy.hygen.hoyo.net

import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

/**
 * 米游社账号 SDK（2.120.0）使用的 DS2 变体：
 *   md5("salt=" + salt + "&t=" + t + "&r=" + r + "&b=" + bodyJson + "&q=" + query)
 *   DS = "t,r,md5"
 *
 * salt 常量来自 com.mihoyo.platform.account.sdk.network.RequestUtils：
 *   SALT_PROD = JwYDpKvLj6MrMqqYU6jTKF17KNO2PXoS
 *   SALT_DEV  = IZPgfb0dRPtBeLuFkdDznSZ6f4wWt6y2
 */
object DsV2 {
    const val SALT_PROD = "JwYDpKvLj6MrMqqYU6jTKF17KNO2PXoS"
    const val SALT_DEV = "IZPgfb0dRPtBeLuFkdDznSZ6f4wWt6y2"
    private const val CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890"

    /** 每个进程一个 lifecycle id（官方 getHeader 会带 x-rpc-lifecycle_id）。 */
    val lifecycleId: String by lazy { UUID.randomUUID().toString() }

    fun sign(bodyJson: String = "{}", query: String = "", salt: String = SALT_PROD): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val rnd = java.security.SecureRandom()
        val r = buildString { repeat(6) { append(CHARS[rnd.nextInt(CHARS.length)]) } }
        val raw = "salt=" + salt + "&t=" + t + "&r=" + r + "&b=" + bodyJson + "&q=" + query
        val md = MessageDigest.getInstance("MD5")
        val hex = md.digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format(Locale.ROOT, "%02x", it) }
        return "$t,$r,$hex"
    }
}
