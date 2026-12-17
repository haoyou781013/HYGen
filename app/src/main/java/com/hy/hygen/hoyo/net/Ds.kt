package com.hy.hygen.hoyo.net

import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

/**
 * 米游社 DS2 签名（还原自原版 o60.C(int)）：
 *   salt 以 Base64 存放并逐字节 ^0x94 混淆，解出为 "salt=<key>&t="
 *   DS = t + "," + r + "," + md5(salt + t + "&r=" + r)
 * client_type 5 用 salt1（api-takumi 绑定接口），client_type 2 用 salt2（社区接口）。
 */
object Ds {
    private val SALT_B64 = mapOf(
        5 to "5/X44Kn38azw8KKhpK328qakpq2i8vfx9q2go62n96z3paT28LLgqQ==",
        2 to "5/X44Kn2o/emrfGi8fCl8qCk8fGiofalpPKlpqyh8qSspaanprLgqQ==",
    )
    private val CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    private val rnd = java.security.SecureRandom()

    private fun salt(clientType: Int): ByteArray {
        val b64 = SALT_B64[clientType] ?: return ByteArray(0)
        val raw = android.util.Base64.decode(b64, 0)
        for (i in raw.indices) raw[i] = (raw[i].toInt() xor 148).toByte()
        return raw
    }

    fun sign(clientType: Int): String {
        val t = (System.currentTimeMillis() / 1000).toString()
        val r = buildString { repeat(6) { append(CHARS[rnd.nextInt(CHARS.length)]) } }
        val md = MessageDigest.getInstance("MD5")
        md.update(salt(clientType))
        md.update(t.toByteArray(Charsets.UTF_8))
        md.update("&r=".toByteArray(Charsets.UTF_8))
        md.update(r.toByteArray(Charsets.UTF_8))
        val hex = md.digest().joinToString("") { String.format(Locale.ROOT, "%02x", it) }
        return "$t,$r,$hex"
    }

    fun urlEncode(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
