package com.hy.hygen.hoyo.net

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object Http {
    const val UA = "Mozilla/5.0 miHoYoBBS/2.111.0 HoYoGet/2.4.1"
    const val APP_VERSION = "2.111.0"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()

    class HttpException(val code: Int, message: String) : Exception(message)

    /** 带响应头的 JSON 结果（登录风控需要读取 X-Rpc-Aigis）。 */
    class JsonResponse(val json: JSONObject, val headers: Map<String, String>) {
        fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, true) }?.value
    }

    suspend fun getJson(url: String, headers: Map<String, String> = emptyMap()): JSONObject =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).get().apply {
                headers.forEach { (k, v) -> header(k, v) }
            }.build()
            exec(req)
        }

    suspend fun postJson(
        url: String,
        body: JSONObject,
        headers: Map<String, String> = emptyMap(),
    ): JSONObject = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .post(body.toString().toRequestBody(JSON))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        exec(req)
    }

    suspend fun postJsonWithHeaders(
        url: String,
        body: JSONObject,
        headers: Map<String, String> = emptyMap(),
    ): JsonResponse = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .post(body.toString().toRequestBody(JSON))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val json = try {
                JSONObject(text)
            } catch (e: Exception) {
                throw HttpException(resp.code, "响应解析失败: ${text.take(200)}")
            }
            val map = mutableMapOf<String, String>()
            resp.headers.names().forEach { name -> resp.headers[name]?.let { map[name] = it } }
            JsonResponse(json, map)
        }
    }

    suspend fun postForm(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
    ): JSONObject = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .post(body.toRequestBody("application/x-www-form-urlencoded; charset=utf-8".toMediaType()))
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        exec(req)
    }

    /** 不跟随跳转的客户端：用来读 releases/latest 的 Location 拿最新 tag。 */
    val noRedirectClient: OkHttpClient = client.newBuilder().followRedirects(false).build()

    /** 读 raw 文本（公告 / 版本清单 / CHANGELOG）用的短超时客户端，避免回退源不可达时卡住。 */
    private val textClient: OkHttpClient = client.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    /** 读二进制内容（内置随机背景图下载）。 */
    suspend fun getBytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).get().apply {
                headers.forEach { (k, v) -> header(k, v) }
            }.build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw HttpException(resp.code, "HTTP ${resp.code}")
                resp.body?.bytes() ?: throw HttpException(resp.code, "empty body")
            }
        }

    suspend fun getText(url: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).get().apply {
                headers.forEach { (k, v) -> header(k, v) }
            }.build()
            textClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw HttpException(resp.code, "HTTP ${resp.code}")
                text
            }
        }

    private fun exec(req: Request): JSONObject {
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && text.isBlank()) throw HttpException(resp.code, "HTTP ${resp.code}")
            return try {
                JSONObject(text)
            } catch (e: Exception) {
                throw HttpException(resp.code, "响应解析失败: ${text.take(200)}")
            }
        }
    }

    /** 米游社小程序（APP 端）公共请求头。 */
    fun appHeaders(clientType: Int, cookie: String? = null): MutableMap<String, String> {
        val map = mutableMapOf(
            "User-Agent" to UA,
            "x-rpc-app_version" to APP_VERSION,
            "x-rpc-client_type" to clientType.toString(),
            "DS" to Ds.sign(clientType),
            "Accept" to "application/json",
        )
        if (clientType == 2) map["x-rpc-verify_key"] = "bll8iq97cem8"
        if (!cookie.isNullOrBlank()) map["Cookie"] = cookie
        return map
    }

    fun deviceModel(): String = Build.MODEL ?: "Unknown"
}