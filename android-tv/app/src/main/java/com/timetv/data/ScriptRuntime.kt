package com.timetv.data

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import com.quickjs.JSArray
import com.quickjs.JSContext
import com.quickjs.JSFunction
import com.quickjs.JSObject
import com.quickjs.JavaCallback
import com.quickjs.JavaVoidCallback
import com.quickjs.QuickJS
import com.quickjs.plugin.ConsolePlugin
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** JS / Python / Dex 三种脚本入口统一成同一套 Spider 协议 */
interface ScriptSession {
    fun homeContent(filter: Boolean): String
    fun categoryContent(tid: String, page: String, filter: Boolean, extend: Map<String, String>): String
    fun searchContent(keyword: String, quick: Boolean, page: String): String
    fun detailContent(ids: List<String>): String
    fun playerContent(flag: String, id: String, vipFlags: List<String>): String
    fun close() {}
}

/** 解析后的播放地址与请求头；脚本源常要求 Referer / User-Agent / Cookie 才能起播 */
data class PlaybackSource(
    val url: String,
    val headers: Map<String, String> = emptyMap()
)

/**
 * 脚本运行时工厂：运行时本身全部随 APK 打包，用户只需配置内容源订阅。
 * 这里不读取、也不要求任何“启用脚本运行时”的设置项。
 */
object ScriptRuntime {
    private const val TAG = "TimeTvScript"
    private val sessions = LinkedHashMap<String, ScriptSession>()

    @Synchronized
    fun session(site: SourceSite, app: Application): ScriptSession {
        val key = listOf(
            site.key, site.scriptKind.name, site.resolvedScriptUrl,
            site.effectiveDexSpec, site.ext.hashCode().toString()
        ).joinToString("|")
        sessions[key]?.let { return it }
        val created = when (site.scriptKind) {
            ScriptKind.DEX -> DexScriptSession(site)
            ScriptKind.JAVASCRIPT -> JsScriptSession(site, app)
            ScriptKind.PYTHON -> PyScriptSession(site, app)
            ScriptKind.NONE -> throw IllegalStateException("该站点没有可执行的脚本入口，请刷新订阅")
        }
        sessions[key] = created
        return created
    }

    @Synchronized
    fun closeAll() {
        sessions.values.forEach { runCatching { it.close() } }
        sessions.clear()
    }

    /** 兼容 playerContent 中 url 为字符串 / 成对数组 / {values:[{v}]} 三种写法 */
    fun playUrl(json: String): String {
        if (json.isBlank()) return ""
        val trimmed = json.trim()
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) ||
            trimmed.startsWith("rtmp://", true) || trimmed.startsWith("rtsp://", true)
        ) {
            return trimmed.trim('"')
        }
        return try {
            val root = JSONObject(trimmed)
            when (val raw = root.opt("url")) {
                is String -> raw
                is JSONArray -> if (raw.length() >= 2) raw.optString(1) else raw.optString(0)
                is JSONObject -> {
                    val values = raw.optJSONArray("values")
                    if (values != null) values.optJSONObject(0)?.optString("v").orEmpty()
                    else raw.optString("url")
                }
                else -> root.optString("playUrl")
            }
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * 同 [playUrl]，同时读取 CatVod playerContent 返回的 header / headers。
     * 请求头既可能是 JSON 对象，也可能是序列化后的 JSON 字符串。
     */
    fun playbackSource(json: String): PlaybackSource {
        val url = playUrl(json)
        if (url.isBlank()) return PlaybackSource("")
        val headers = try {
            val root = JSONObject(json.trim())
            parseHeaders(root.opt("header") ?: root.opt("headers"))
        } catch (_: Exception) {
            emptyMap()
        }
        return PlaybackSource(url, headers)
    }

    private fun parseHeaders(raw: Any?): Map<String, String> {
        val obj = when (raw) {
            is JSONObject -> raw
            is String -> runCatching { JSONObject(raw) }.getOrNull()
            else -> null
        } ?: return emptyMap()
        return buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next().trim()
                val value = obj.optString(key, "").replace("\r", "").replace("\n", "")
                if (key.isNotBlank() && value.isNotBlank()) put(key, value)
            }
        }
    }
}

class DexScriptSession(site: SourceSite) : ScriptSession {
    private val spider = SpiderRuntime.spider(site)

    init {
        runCatching {
            SpiderRuntime.call(spider, "init", SpiderRuntime.context(), site.ext)
        }
    }

    @Synchronized
    override fun homeContent(filter: Boolean): String =
        SpiderRuntime.call(spider, "homeContent", filter)

    @Synchronized
    override fun categoryContent(
        tid: String, page: String, filter: Boolean, extend: Map<String, String>
    ): String = SpiderRuntime.call(spider, "categoryContent", tid, page, filter, HashMap(extend))

    @Synchronized
    override fun searchContent(keyword: String, quick: Boolean, page: String): String =
        SpiderRuntime.call(spider, "searchContent", keyword, quick).ifBlank {
            // 少数 JAR 只覆写了带分页的 3 参数版本
            runCatching {
                SpiderRuntime.call(spider, "searchContent", keyword, quick, page)
            }.getOrDefault("")
        }

    @Synchronized
    override fun detailContent(ids: List<String>): String =
        SpiderRuntime.call(spider, "detailContent", ids)

    @Synchronized
    override fun playerContent(flag: String, id: String, vipFlags: List<String>): String =
        SpiderRuntime.call(spider, "playerContent", flag, id, vipFlags)

    @Synchronized
    override fun close() {
        runCatching { SpiderRuntime.call(spider, "destroy") }
    }
}

/**
 * QuickJS 宿主。提供 TVBox 常见的同步网络与编码工具；脚本可以导出
 * `export default { homeContent, ... }`、全局方法或 demo 里的 home/category/detail/search/play 别名。
 */
class JsScriptSession(site: SourceSite, app: Application) : ScriptSession {
    private val scriptUrl = site.resolvedScriptUrl
    private val runtime: QuickJS
    private val context: JSContext
    private val target: JSObject
    private val closed = AtomicBoolean(false)

    init {
        val file = ScriptDownloader.localScript(scriptUrl, ".js", app.cacheDir)
        val source = file.readText(Charsets.UTF_8)
        runtime = QuickJS.createRuntimeWithEventQueue()
        context = runtime.createContext()
        context.addPlugin(ConsolePlugin())
        val bridge = JsHostBridge(scriptUrl)

        register(context, "fetch", bridge, "fetch", void = false)
        register(context, "post", bridge, "post", void = false)
        register(context, "getHtml", bridge, "getHtml", void = false)
        register(context, "req", bridge, "req", void = false)
        register(context, "http", bridge, "req", void = false)
        register(context, "base64", bridge, "base64", void = false)
        register(context, "md5", bridge, "md5", void = false)
        register(context, "md5X", bridge, "md5", void = false)
        register(context, "joinUrl", bridge, "joinUrl", void = false)
        register(context, "sleep", bridge, "sleep", void = true)
        register(context, "log", bridge, "log", void = true)
        // JS 源常用 local.get/set/delete 保存登录态与偏好；按站点隔离并真正落盘。
        val localStore = JsLocalStore(
            app.getSharedPreferences("timetv_js_local", Context.MODE_PRIVATE),
            site.key
        )
        val localObject = JSObject(context)
        localObject.registerJavaMethod(JavaCallback { _, args -> localStore.get(context, args) }, "get")
        localObject.registerJavaMethod(JavaVoidCallback { _, args -> localStore.set(args) }, "set")
        localObject.registerJavaMethod(JavaVoidCallback { _, args -> localStore.delete(args) }, "delete")
        context.set("local", localObject)
        context.set("cache", localObject)
        val commonJs = if (Regex("""\b(module\.exports|exports\.)""").containsMatchIn(source)) {
                """
                globalThis.module = { exports: {} };
                globalThis.exports = globalThis.module.exports;
                """.trimIndent()
            } else ""
        if (commonJs.isNotBlank()) {
            runCatching { context.executeScript(commonJs, "timetv_prelude.js") }
        }

        // 将 ES module 的默认导出 / 命名导出改成普通脚本可读取的全局对象，
        // 这样无需构建额外的 QuickJS 模块解析器。
        val transformed = transformExports(source)
        val result = try {
            context.executeScript(transformed, file.name)
        } catch (first: Exception) {
            // 某些脚本没有 export，直接执行；再失败则保留第一次错误信息
            context.executeScript(source, file.name)
        }
        val moduleExports = runCatching {
            (context.get("module") as? JSObject)?.get("exports")
        }.getOrNull()
        val evalReturn = runCatching {
            if (context.contains("__jsEvalReturn")) {
                context.executeFunction("__jsEvalReturn", JSArray(context))
            } else null
        }.getOrNull()
        val exported = when {
            context.contains("__timetvDefault") -> context.get("__timetvDefault")
            evalReturn is JSObject -> evalReturn
            moduleExports is JSObject && moduleExports.getKeys().isNotEmpty() -> moduleExports
            else -> result
        }
        target = when (exported) {
            is JSFunction -> {
                val value = exported.call(null, JSArray(context))
                (value as? JSObject) ?: context
            }
            is JSObject -> exported
            else -> context
        }
        runCatching { invoke("init", listOf("init"), site.ext) }
        Log.i(Tag, "QuickJS source ready: $scriptUrl")
    }

    private fun register(ctx: JSContext, name: String, bridge: JsHostBridge, method: String, void: Boolean) {
        if (void) {
            ctx.registerJavaMethod(JavaVoidCallback { _, args -> bridge.callVoid(method, args) }, name)
        } else {
            ctx.registerJavaMethod(JavaCallback { _, args -> bridge.call(method, args) }, name)
        }
    }

    private fun transformExports(source: String): String {
        var text = source
        text = text.replace(Regex("""\bexport\s+default\s+"""), "globalThis.__timetvDefault = ")
        text = text.replace(
            Regex("""(?m)^(\s*)export\s+(?=(async\s+)?(function|const|let|var|class)\b)"""),
            "$1"
        )
        text = text.replace(Regex("""(?m)^\s*export\s*\{[^}]*\}\s*;?\s*$"""), "")
        return text
    }

    private fun resolveName(primary: String, aliases: List<String>): String {
        if (closed.get()) throw IllegalStateException("JS 运行时已关闭")
        return aliases.firstOrNull { target.contains(it) }
            ?: throw IllegalStateException("JS 源不支持方法 $primary")
    }

    private fun invoke(primary: String, aliases: List<String>, vararg args: Any?): String =
        invokeNamed(primary, resolveName(primary, aliases), args.toList())

    private fun invokeNamed(primary: String, name: String, args: List<Any?>): String {
        val jsArgs = JSArray(context)
        args.forEach { value ->
            when (value) {
                null -> jsArgs.push(JSObject.Undefined(context))
                is Boolean -> jsArgs.push(value)
                is Int -> jsArgs.push(value)
                is Double -> jsArgs.push(value)
                is String -> jsArgs.push(value)
                is JSObject -> jsArgs.push(value)
                is Map<*, *> -> jsArgs.push(JSObject(context, JSONObject(value)))
                is List<*> -> {
                    val arr = JSArray(context)
                    value.forEach { item -> if (item is String) arr.push(item) }
                    jsArgs.push(arr)
                }
                else -> jsArgs.push(value.toString())
            }
        }
        val result = try {
            target.executeFunction(name, jsArgs)
        } catch (e: Exception) {
            throw IllegalStateException("$primary 执行失败：${rootMessage(e)}", e)
        }
        return toJson(result)
    }

    private fun toJson(value: Any?): String = when (value) {
        null -> ""
        is JSArray -> value.toJSONArray().toString()
        is JSObject -> value.toJSONObject().toString()
        is JSONArray -> value.toString()
        is JSONObject -> value.toString()
        is String -> value
        else -> value.toString()
    }

    private fun rootMessage(error: Throwable): String {
        var current: Throwable? = error
        while (current?.cause != null) current = current.cause
        return current?.message ?: error.toString()
    }

    @Synchronized
    override fun homeContent(filter: Boolean): String =
        invoke("homeContent", listOf("homeContent", "home"), filter)

    @Synchronized
    override fun categoryContent(
        tid: String, page: String, filter: Boolean, extend: Map<String, String>
    ): String = invoke("categoryContent", listOf("categoryContent", "category"), tid, page, filter, extend)

    @Synchronized
    override fun searchContent(keyword: String, quick: Boolean, page: String): String =
        invoke("searchContent", listOf("searchContent", "search"), keyword, quick, page)

    @Synchronized
    override fun detailContent(ids: List<String>): String =
        // 旧版 QuickJS 的 detail(id) 只接受单个 ID；新版 detailContent(ids) 才接收数组。
        resolveName("detailContent", listOf("detailContent", "detail")).let { name ->
            invokeNamed(
                "detailContent",
                name,
                if (name == "detail") listOf(ids.firstOrNull().orEmpty()) else listOf(ids)
            )
        }

    @Synchronized
    override fun playerContent(flag: String, id: String, vipFlags: List<String>): String =
        invoke("playerContent", listOf("playerContent", "play"), flag, id, vipFlags)

    @Synchronized
    override fun close() {
        if (closed.get()) return
        runCatching { invoke("destroy", listOf("destroy")) }
        closed.set(true)
        runCatching { context.close() }
        runCatching { runtime.close() }
    }

    companion object {
        private const val Tag = "TimeTvJs"
    }
}

/** QuickJS 与 Kotlin 网络/编码层之间的桥接 */
private class JsHostBridge(private val scriptUrl: String) {
    private fun resolve(url: String): String = UrlUtils.resolve(scriptUrl, url)

    fun call(method: String, args: JSArray): Any? = when (method) {
        "fetch" -> fetch(args)
        "post" -> post(args)
        "getHtml" -> getHtml(args)
        "req" -> req(args)
        "base64" -> base64(args)
        "md5" -> md5(args)
        "joinUrl" -> joinUrl(args)
        else -> ""
    }

    fun callVoid(method: String, args: JSArray) {
        when (method) {
            "sleep" -> runCatching { Thread.sleep(args.getInteger(0).toLong()) }
            "log" -> Log.i("TimeTvJs", buildString {
                for (i in 0 until args.length()) append(args.get(i)?.toString() ?: "null")
            })
        }
    }

    private fun options(args: JSArray, index: Int = 1): JSObject? = runCatching { args.getObject(index) }.getOrNull()

    private fun headersOf(obj: JSObject?): Map<String, String> {
        val raw = obj?.get("headers") ?: obj?.get("header") ?: return emptyMap()
        val headers = raw as? JSObject ?: return emptyMap()
        return headers.getKeys().associateWith { key ->
            headers.get(key)?.toString().orEmpty()
        }
    }

    private fun bodyOf(value: Any?): String? = when (value) {
        null -> null
        is JSObject -> value.toJSONObject().toString()
        is JSArray -> value.toJSONArray().toString()
        is String -> value
        else -> value.toString()
    }

    private fun send(url: String, opts: JSObject?): ScriptResponse {
        val method = opts?.getString("method")?.takeIf { it.isNotBlank() }?.uppercase() ?: "GET"
        val body = bodyOf(opts?.get("body") ?: opts?.get("data"))
        return ScriptHttp.request(resolve(url), method, headersOf(opts), body)
    }

    fun fetch(args: JSArray): String {
        val response = send(args.getString(0).orEmpty(), options(args))
        return response.body
    }

    fun post(args: JSArray): String {
        val url = args.getString(0).orEmpty()
        val data = runCatching { args.get(1) }.getOrNull()
        val headers = (runCatching { args.getObject(2) }.getOrNull() as? JSObject)
        val headerMap = headers?.getKeys()?.associateWith { key ->
            headers.get(key)?.toString().orEmpty()
        }.orEmpty()
        return ScriptHttp.request(resolve(url), "POST", headerMap, bodyOf(data)).body
    }

    fun getHtml(args: JSArray): String = fetch(args)

    fun req(args: JSArray): String {
        val response = send(args.getString(0).orEmpty(), options(args))
        return JSONObject()
            .put("url", response.url)
            .put("code", response.code)
            .put("content", response.body)
            .put("headers", JSONObject(response.headers))
            .toString()
    }

    fun base64(args: JSArray): String {
        val value = args.get(0).let { if (it is JSObject) it.toJSONObject().toString() else it?.toString().orEmpty() }
        return Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    fun md5(args: JSArray): String {
        val value = args.get(0)?.toString().orEmpty()
        return MessageDigest.getInstance("MD5").digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    fun joinUrl(args: JSArray): String =
        UrlUtils.resolve(args.getString(0).orEmpty(), args.getString(1).orEmpty())
}

/** QuickJS local/cache 的持久化实现，键按 Site.key 隔离，值以 JSON 文本保存 */
private class JsLocalStore(
    private val prefs: SharedPreferences,
    private val scope: String
) {
    private fun prefKey(key: String): String = "$scope:$key"

    fun get(ctx: JSContext, args: JSArray): Any? {
        val key = args.getString(0).orEmpty()
        val fallback = runCatching { args.get(1) }.getOrNull()
        val raw = prefs.getString(prefKey(key), null) ?: return fallback
        return runCatching {
            when (val value = JSONTokener(raw).nextValue()) {
                is JSONObject -> JSObject(ctx, value)
                is JSONArray -> JSArray(ctx, value)
                JSONObject.NULL -> null
                else -> value
            }
        }.getOrDefault(fallback)
    }

    fun set(args: JSArray) {
        val key = args.getString(0).orEmpty()
        if (key.isBlank()) return
        val value: Any? = runCatching { args.get(1) }.getOrNull()
        val raw = when (value) {
            is JSArray -> value.toJSONArray().toString()
            is JSObject -> value.toJSONObject().toString()
            is String -> JSONObject.quote(value)
            is Boolean, is Number -> value.toString()
            null -> "null"
            else -> JSONObject.quote(value.toString())
        }
        prefs.edit().putString(prefKey(key), raw).apply()
    }

    fun delete(args: JSArray) {
        val key = args.getString(0).orEmpty()
        if (key.isNotBlank()) prefs.edit().remove(prefKey(key)).apply()
    }
}
