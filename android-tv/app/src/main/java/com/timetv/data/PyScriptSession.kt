package com.timetv.data

import android.app.Application
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONArray
import java.io.File

/**
 * 内嵌 CPython 3.8 的 Python 源运行时。解释器由 Chaquopy 随 APK 打包，
 * 首次真正加载 py 源时才启动，避免拖慢普通 TVBox / CMS 源的启动速度。
 */
class PyScriptSession(site: SourceSite, app: Application) : ScriptSession {
    private val bridge: PyObject

    init {
        if (!Python.isStarted()) Python.start(AndroidPlatform(app))
        val file = ScriptDownloader.localScript(site.resolvedScriptUrl, ".py", app.cacheDir)
        val workDir = File(app.cacheDir, "timetv_py").apply { mkdirs() }
        bridge = Python.getInstance()
            .getModule("timetv_runtime.bridge")
            .callAttr(
                "create_session",
                file.absolutePath,
                site.key,
                site.ext,
                site.resolvedScriptUrl,
                workDir.absolutePath
            )
    }

    @Synchronized
    private fun call(method: String, vararg args: Any?): String {
        val payload = JSONArray()
        args.forEach { value ->
            when (value) {
                is List<*> -> payload.put(JSONArray(value))
                is Map<*, *> -> payload.put(org.json.JSONObject(value))
                else -> payload.put(value ?: org.json.JSONObject.NULL)
            }
        }
        return bridge.callAttr("call", method, payload.toString())
            .toJava(String::class.java)
    }

    override fun homeContent(filter: Boolean): String =
        call("homeContent", filter)

    override fun categoryContent(
        tid: String, page: String, filter: Boolean, extend: Map<String, String>
    ): String = call("categoryContent", tid, page, filter, extend)

    override fun searchContent(keyword: String, quick: Boolean, page: String): String =
        call("searchContent", keyword, quick, page)

    override fun detailContent(ids: List<String>): String =
        call("detailContent", ids)

    override fun playerContent(flag: String, id: String, vipFlags: List<String>): String =
        call("playerContent", flag, id, vipFlags)

    @Synchronized
    override fun close() {
        runCatching { bridge.callAttr("close") }
    }
}
