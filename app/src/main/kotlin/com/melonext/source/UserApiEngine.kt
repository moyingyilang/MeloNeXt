package com.melonext.source

import android.os.Handler
import android.os.HandlerThread
import app.cash.quickjs.QuickJs
import com.melonext.data.net.Http
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 音源脚本的宿主（Kotlin 侧）。
 *
 * 一个脚本 = 一个 QuickJS 虚拟机 + 一条专属线程。为什么必须独占线程：
 * QuickJS 的上下文**不是线程安全的**，所有 `evaluate` 必须在同一条线程上；
 * 而脚本发起的 HTTP 在 OkHttp 线程上完成，回调时再 post 回这条线程。
 *
 * 为什么要用 HandlerThread 而不是 runBlocking 串行：
 * 脚本里大量 `await`/`Promise`，一次请求可能等几百毫秒；期间宿主线程必须能继续
 * 处理别的回调（否则 `lx.request` 的回应没人接）。
 */
class UserApiEngine(
    val info: ApiInfo,
    private val script: String,
    private val client: OkHttpClient = Http.client,
) {

    data class ApiInfo(
        val id: String,
        val name: String,
        val description: String = "",
        val version: String = "",
        val author: String = "",
        val homepage: String = "",
    )

    /** 脚本在 `inited` 里声明的能力。 */
    data class DeclaredSource(
        val key: String,
        val name: String,
        val actions: List<String>,
        val qualitys: List<String>,
    )

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    private val thread = HandlerThread("lx-script-${info.id}", android.os.Process.THREAD_PRIORITY_BACKGROUND)
    private val handler: Handler by lazy { Handler(thread.looper) }
    private var quickJs: QuickJs? = null

    private val _sources = MutableStateFlow<List<DeclaredSource>>(emptyList())
    val sources: StateFlow<List<DeclaredSource>> = _sources.asStateFlow()

    /** 脚本初始化（发送 `inited`）后完成；失败时带原因。 */
    private val inited = CompletableDeferred<Result<Unit>>()

    /** 宿主发起的请求：reqId → 等待应答。 */
    private val pendingActions = ConcurrentHashMap<String, CompletableDeferred<String>>()

    /** 请求参数暂存在这里，`__lxns_dispatch` 通过 takePayload 取走（避免把 JSON 拼进代码）。 */
    private val payloads = ConcurrentHashMap<String, String>()

    @Volatile
    private var closed = false

    /** 启动虚拟机并执行脚本。返回初始化结果（脚本可能自己报错）。 */
    suspend fun start(timeoutMs: Long = 15_000): Result<Unit> {
        thread.start()
        handler.post { boot() }
        return try {
            withTimeout(timeoutMs) { inited.await() }
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("音源脚本初始化超时（${timeoutMs / 1000} 秒没有发送 inited）"))
        }
    }

    private fun boot() {
        try {
            val qjs = QuickJs.create()
            quickJs = qjs
            qjs.set("__native", LxNative::class.java, NativeBridge())
            qjs.evaluate("lx-bootstrap.js", LxRuntime.BOOTSTRAP_JS)
            qjs.evaluate("${info.id}.js", script)
            // 脚本可能同步发送 inited（多数是这个情况）；异步的等回调
            handler.postDelayed(
                {
                    if (!inited.isCompleted) {
                        inited.complete(Result.failure(IllegalStateException("脚本没有发送 inited：可能不是音源脚本，或初始化报错")))
                    }
                },
                5_000,
            )
        } catch (e: Throwable) {
            inited.complete(Result.failure(e))
        }
    }

    fun close() {
        closed = true
        handler.post {
            runCatching { quickJs?.close() }
            quickJs = null
        }
        thread.quitSafely()
    }

    /**
     * 向脚本发起一次请求（宿主 → 脚本）。
     *
     * @return 脚本 Promise 解析后的 JSON 文本
     */
    suspend fun dispatch(
        action: String,
        source: String,
        infoJson: String,
        timeoutMs: Long = 20_000,
    ): String {
        val reqId = UUID.randomUUID().toString()
        val payload = buildJsonObject {
            put("source", source)
            put("action", action)
            put("info", json.parseToJsonElement(infoJson))
        }.toString()
        payloads[reqId] = payload
        val waiter = CompletableDeferred<String>()
        pendingActions[reqId] = waiter

        handler.post {
            try {
                // reqId 是 UUID，只含十六进制与横线，直接内联是安全的
                quickJs?.evaluate("__lxns_dispatch(\"$reqId\")")
                    ?: run { pendingActions.remove(reqId); waiter.completeExceptionally(IllegalStateException("脚本已卸载")) }
            } catch (e: Throwable) {
                pendingActions.remove(reqId)
                payloads.remove(reqId)
                waiter.completeExceptionally(e)
            }
        }

        return try {
            withTimeout(timeoutMs) { waiter.await() }
        } catch (e: TimeoutCancellationException) {
            pendingActions.remove(reqId)
            throw IllegalStateException("音源脚本 ${info.name} 响应超时")
        } finally {
            payloads.remove(reqId)
        }
    }

    // ---------------- JS 侧可调用的原生桥 ----------------

    /**
     * 暴露给 JS 的对象。**必须是接口**：QuickJS 用 `Proxy` + `InvocationHandler` 实现，
     * 传进来一个 class 的实例是没法被桥接的。
     *
     * 参数与返回值只用 String / Int / Boolean：二进制一律走 base64 文本 ——
     * 桥接层对 byte[]/对象没有可靠支持，混用会出现"值变成 undefined"。
     */
    interface LxNative {
        fun request(url: String, optionsJson: String, cbId: String)
        fun send(action: String, dataJson: String)
        fun resolve(reqId: String, ok: String, payloadJson: String)
        fun takePayload(reqId: String): String
        fun log(level: String, message: String)
        fun timer(id: String, delayMs: String)
        fun b64Decode(b64: String): String
        fun b64Encode(bin: String): String
        fun utf8ToBin(s: String): String
        fun binToUtf8(bin: String): String
        fun md5(s: String): String
        fun sha1(s: String): String
        fun sha256(s: String): String
        fun hmacSha1(text: String, key: String): String
        fun randomB64(size: String): String
        fun aes(encrypt: String, dataB64: String, mode: String, key: String, iv: String): String
        fun rsaEncrypt(dataB64: String, key: String): String
        fun zlibInflate(b64: String): String
        fun zlibDeflate(b64: String): String
    }

    private inner class NativeBridge : LxNative {

        override fun request(url: String, optionsJson: String, cbId: String) {
            val opts = runCatching { json.parseToJsonElement(optionsJson).jsonObject }
                .getOrElse { JsonObject(emptyMap()) }
            val method = opts["method"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: "GET"
            val headers = opts["headers"]?.jsonObject
            val bodyText = opts["body"]?.jsonPrimitive?.contentOrNull

            val builder = Request.Builder().url(url)
            headers?.forEach { (k, v) ->
                val text = v.jsonPrimitive.contentOrNull ?: return@forEach
                runCatching { builder.header(k, text) }
            }
            val body = when {
                bodyText == null -> null
                else -> bodyText.toRequestBody((headers?.get("Content-Type")?.jsonPrimitive?.contentOrNull
                    ?: "application/x-www-form-urlencoded").toMediaType())
            }
            builder.method(method, body)

            client.newCall(builder.build()).enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    // 失败也要回调给脚本，否则它的 Promise 永远不 settle
                    postToJs("__lxns_httpDone(\"$cbId\", ${quoteJson(e.message ?: "网络请求失败")}, null)")
                }

                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    response.use { resp ->
                        val bodyStr = runCatching { resp.body.string() }.getOrDefault("")
                        val resJson = buildJsonObject {
                            put("statusCode", resp.code)
                            put("statusMessage", resp.message)
                            putJsonObject("headers") {
                                resp.headers.forEach { (k, v) -> put(k, v) }
                            }
                            put("body", bodyStr)
                        }
                        postToJs("__lxns_httpDone(\"$cbId\", null, ${quoteJson(resJson.toString())})")
                    }
                }
            })
        }

        override fun send(action: String, dataJson: String) {
            // 脚本 → 宿主：目前只关心 inited；updateAlert 先记下不打扰用户
            if (action == "inited") {
                val declared = parseSources(dataJson)
                _sources.value = declared
                if (declared.isEmpty()) {
                    inited.complete(Result.failure(IllegalStateException("脚本 inited 里没有声明任何可用音源")))
                } else {
                    inited.complete(Result.success(Unit))
                }
            }
        }

        override fun resolve(reqId: String, ok: String, payloadJson: String) {
            val waiter = pendingActions.remove(reqId) ?: return
            if (ok == "1" || ok.equals("true", true)) waiter.complete(payloadJson) else waiter.completeExceptionally(
                IllegalStateException(extractMessage(payloadJson)),
            )
        }

        override fun takePayload(reqId: String): String = payloads[reqId] ?: "{}"

        override fun log(level: String, message: String) {
            // 日志走统一出口；调试脚本时很有用，但不要把整段脚本内容打出来
            com.melonext.source.SourceLog.log(info.name, level, message)
        }

        override fun timer(id: String, delayMs: String) {
            handler.postDelayed({
                if (!closed) postToJs("__lxns_timer(\"$id\")")
            }, (delayMs.toLongOrNull() ?: 0L).coerceIn(0, 60_000))
        }

        override fun b64Decode(b64: String): String =
            LxCrypto.b64DecodeToBinary(b64)

        override fun b64Encode(bin: String): String = LxCrypto.binToBase64(bin)

        override fun utf8ToBin(s: String): String = LxCrypto.utf8ToBinary(s)

        override fun binToUtf8(bin: String): String = LxCrypto.binaryToUtf8(bin)

        override fun md5(s: String): String = LxCrypto.md5(s)

        override fun sha1(s: String): String = LxCrypto.sha1(s)

        override fun sha256(s: String): String = LxCrypto.sha256(s)

        override fun hmacSha1(text: String, key: String): String = LxCrypto.hmacSha1(text, key)

        override fun randomB64(size: String): String =
            LxCrypto.randomBase64((size.toIntOrNull() ?: 0).coerceIn(0, 4096))

        override fun aes(encrypt: String, dataB64: String, mode: String, key: String, iv: String): String =
            LxCrypto.aes(encrypt == "1" || encrypt.equals("true", true), dataB64, mode, key, iv)

        override fun rsaEncrypt(dataB64: String, key: String): String = LxCrypto.rsaEncrypt(dataB64, key)

        override fun zlibInflate(b64: String): String = LxCrypto.zlibInflate(b64)

        override fun zlibDeflate(b64: String): String = LxCrypto.zlibDeflate(b64)
    }

    /** 在 JS 线程上执行一段代码（异步排入，不重入）。 */
    private fun postToJs(code: String) {
        handler.post {
            if (closed) return@post
            runCatching { quickJs?.evaluate(code) }
                .onFailure { SourceLog.log(info.name, "error", "回调执行失败: ${it.message}") }
        }
    }

    private fun parseSources(dataJson: String): List<DeclaredSource> = runCatching {
        val root = json.parseToJsonElement(dataJson).jsonObject
        val sources = root["sources"]?.jsonObject ?: return emptyList()
        sources.map { (key, value) ->
            val obj = value.jsonObject
            DeclaredSource(
                key = key,
                name = obj["name"]?.jsonPrimitive?.contentOrNull ?: key,
                actions = obj["actions"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                qualitys = obj["qualitys"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
            )
        }.filter { it.actions.isNotEmpty() }
    }.getOrElse { emptyList() }

    private fun extractMessage(payloadJson: String): String = runCatching {
        val obj = json.parseToJsonElement(payloadJson).jsonObject
        obj["message"]?.jsonPrimitive?.contentOrNull ?: payloadJson
    }.getOrElse { payloadJson }

    private fun quoteJson(text: String): String =
        Json.encodeToString(kotlinx.serialization.json.JsonPrimitive.serializer(), kotlinx.serialization.json.JsonPrimitive(text))

    private fun String.toMediaTypeOrNull() = runCatching { toMediaType() }.getOrNull()
}
