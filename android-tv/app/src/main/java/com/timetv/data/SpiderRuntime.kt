package com.timetv.data

import android.app.Application
import android.content.Context
import android.system.Os
import android.util.Log
import dalvik.system.DexClassLoader
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * catvod / FongMi TV 生态的 dex spider 运行时（实验性，默认关闭）。
 *
 * 背景：用户订阅里的 sites 全部是 type=3，api 形如 `csp_XxxGuard`，其逻辑来自订阅根的
 * `spider` 字段——一个伪装成 jpg 的 zip 包，内含 classes.dex 与 assets/wexguard_v7.so（32 位）。
 * 宿主只需提供 `com.github.catvod.crawler.Spider` 基类、把包交给 DexClassLoader、
 * 调用 `Init.init(application)`，即可通过 `Init.getSpider(name)` 拿到标准 spider 实例，
 * 再反射调用 homeContent / categoryContent / detailContent / searchContent / playerContent。
 *
 * 安全说明：这本质是**加载并执行订阅方下发的 dex 与 native so**，属于任意代码执行。
 * 因此：默认关闭、必须用户在设置里显式开启、下载包按订阅给出的 md5 严格校验，
 * 且在设置页明确展示风险。不校验签名，只校验订阅自带的 md5。
 */
object SpiderRuntime {
    private const val TAG = "TimeTvSpider"
    private const val UA = "okhttp/3.12.1"

    @Volatile
    private var app: Application? = null

    @Volatile
    private var loader: DexClassLoader? = null

    @Volatile
    private var initClass: Class<*>? = null

    @Volatile
    private var loadedSpec: String = ""

    @Volatile
    private var statusText: String = "未启用"

    fun attach(application: Application) {
        app = application
    }

    fun context(): Application? = app
    fun status(): String = statusText

    /** spider 字段格式：`URL;md5;<32位十六进制>`，也可能只有 URL */
    private fun parseSpec(spec: String): Pair<String, String> {
        val parts = spec.split(";").map { it.trim() }
        val url = parts.firstOrNull().orEmpty()
        val md5Index = parts.indexOfFirst { it.equals("md5", true) }
        val md5 = if (md5Index >= 0) parts.getOrNull(md5Index + 1).orEmpty() else ""
        return url to md5
    }

    private fun md5(bytes: ByteArray): String {
        val d = MessageDigest.getInstance("MD5").digest(bytes)
        return d.joinToString("") { "%02x".format(it) }
    }

    private fun download(url: String): ByteArray {
        var current = url
        for (hop in 0..4) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "*/*")
            }
            try {
                val code = conn.responseCode
                val location = conn.getHeaderField("Location")
                if (code in 300..399 && !location.isNullOrBlank()) {
                    current = URL(URL(current), location).toString()
                    continue
                }
                if (code !in 200..299) throw IllegalStateException("spider 下载失败：HTTP_$code")
                return conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("spider 下载重定向过多")
    }

    private fun setInstanceField(target: Any, name: String, value: Any?) {
        val f = target.javaClass.getDeclaredField(name).apply { isAccessible = true }
        f.set(target, value)
    }

    /**
     * 同步准备运行时，必须在后台线程调用。重复调用同一 spec 直接复用。
     */
    @Synchronized
    fun ensure(spec: String) {
        if (spec.isBlank()) throw IllegalStateException("订阅未提供 spider 包地址")
        if (loader != null && loadedSpec == spec) return
        val application = app ?: throw IllegalStateException("运行时尚未初始化")
        statusText = "正在下载 spider 包…"
        val (url, expectedMd5) = parseSpec(spec)
        val bytes = download(url)
        if (expectedMd5.length == 32 && !md5(bytes).equals(expectedMd5, true)) {
            throw IllegalStateException("spider 包 MD5 校验失败，已拒绝加载（订阅可能被篡改）")
        }

        val dir = File(application.cacheDir, "timetv_spider").apply { mkdirs() }
        val pkg = File(dir, "spider.jar")
        if (pkg.exists()) pkg.delete()
        pkg.writeBytes(bytes)
        // Android 14 (targetSdk 34) 拒绝加载任何带写位的 dex / so，必须改成完全只读
        runCatching { Os.chmod(pkg.absolutePath, 0b100100100) } // 0444

        // 把包内 assets/*.so 释放到 nativeLibraryDir，供 System.load 使用
        val libDir = File(dir, "lib").apply { mkdirs() }
        ZipInputStream(bytes.inputStream()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name.startsWith("assets/") && entry.name.endsWith(".so")) {
                    val out = File(libDir, entry.name.removePrefix("assets/"))
                    if (out.exists()) out.delete()
                    FileOutputStream(out).use { os -> zis.copyTo(os) }
                    runCatching { Os.chmod(out.absolutePath, 0b100100100) }
                }
                zis.closeEntry()
            }
        }
        val optDir = File(dir, "opt").apply { mkdirs() }
        val dl = DexClassLoader(
            pkg.absolutePath,
            optDir.absolutePath,
            libDir.absolutePath,
            application.classLoader
        )

        statusText = "正在初始化 spider 宿主…"
        val init = dl.loadClass("com.github.catvod.spider.Init")
        val instance = init.getMethod("get").invoke(null)
            ?: throw IllegalStateException("无法创建 Init 实例")
        // Init.context() 与 Init.classLoader() 由 DexNative 的静态初始化读取：
        // 前者提供 cacheDir，后者提供 assets/wexguard_v7.so 资源流。
        runCatching { setInstanceField(instance, "oOoOoOoOoOoOoO0o", application) }
        runCatching { setInstanceField(instance, "oOoOoOo0oOo0oO0Oo", dl) }

        // 触发 DexNative.<clinit> → 释放并 System.load 32 位加固 so，再初始化 loader
        runCatching {
            init.getMethod("init", Context::class.java).invoke(null, application)
        }.onFailure { e ->
            statusText = "spider 宿主初始化失败：${e.rootMessage()}"
            Log.w(TAG, "Init.init failed", e)
        }

        loader = dl
        initClass = init
        loadedSpec = spec
        if (!statusText.startsWith("spider 宿主初始化失败")) {
            statusText = "已加载 ${File(url).name}"
        }
        Log.i(TAG, "spider ready: $url, ${bytes.size} bytes, classLoader=$dl")
    }

    private fun Throwable.rootMessage(): String {
        var t: Throwable? = this
        while (t?.cause != null) t = t.cause
        return t?.message ?: this.toString()
    }

    /** 取得某个站点对应的 spider 实例（catvod Spider 子类） */
    @Synchronized
    fun spider(site: SourceSite): Any {
        ensure(site.spider)
        val init = initClass ?: throw IllegalStateException("spider 宿主未就绪")
        val getSpider = init.getMethod("getSpider", String::class.java)
        val names = listOfNotNull(
            site.api,
            site.api.removePrefix("csp_").takeIf { it != site.api }
        )
        val errors = mutableListOf<String>()
        for (name in names) {
            try {
                val o = getSpider.invoke(null, name)
                if (o != null) return o
            } catch (e: Exception) {
                errors.add("$name: ${e.rootMessage()}")
                Log.w(TAG, "Init.getSpider($name) failed", e)
            }
        }
        // 兜底：直接实例化 Guard 类（构造函数内部同样走 Init.getSpider）
        val simple = site.api.removePrefix("csp_")
        runCatching {
            val c = loader?.loadClass("com.github.catvod.spider.$simple")
            if (c != null) return c.getDeclaredConstructor().newInstance()
        }.onFailure { e -> errors.add("direct: ${e.rootMessage()}") }
        throw IllegalStateException("无法创建 spider（${errors.joinToString("; ").take(200)}）")
    }

    /** 反射调用 spider 标准方法，返回 JSON 字符串 */
    fun call(spider: Any, method: String, vararg args: Any?): String {
        val target = spider.javaClass.methods.firstOrNull { m ->
            m.name == method && m.parameterTypes.size == args.size
        } ?: throw IllegalStateException("spider 不支持方法 $method/${args.size}")
        return try {
            val result = target.invoke(spider, *args)?.toString().orEmpty()
            Log.i(TAG, "$method(${args.map { it?.javaClass?.simpleName }.joinToString()}) -> ${result.length} chars: ${result.take(180)}")
            result
        } catch (e: Exception) {
            val cause = e.cause ?: e
            throw IllegalStateException("$method 执行失败：${cause.message ?: cause.toString()}", cause)
        }
    }

    /** 把 playerContent 的结果转成播放地址 */
    fun playUrl(json: String): String {
        if (json.isBlank()) return ""
        return try {
            val o = JSONObject(json)
            listOf("url", "playUrl", "playUrl").firstNotNullOfOrNull { k ->
                o.optString(k, "").takeIf { it.startsWith("http", true) }
            }.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }
}
