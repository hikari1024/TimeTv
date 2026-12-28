package com.timetv.data

import java.io.File
import java.security.MessageDigest

/** 将订阅中的 JS / Python 入口下载到应用缓存，脚本本身随订阅自动更新，无需手动安装 */
object ScriptDownloader {
    private const val MAX_SCRIPT_BYTES = 8 * 1024 * 1024

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun localScript(url: String, extension: String, cacheDir: File): File {
        if (url.isBlank()) throw IllegalStateException("脚本地址为空")
        val dir = File(cacheDir, "timetv_scripts/${sha256(url).take(24)}").apply { mkdirs() }
        val rawName = UrlUtils.pathOf(url).substringAfterLast('/')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .takeIf { it.isNotBlank() && it.endsWith(extension, true) }
            ?: "source$extension"
        val file = File(dir, rawName)
        // 每次新建会话都重新拉取，避免同一 URL 的源脚本更新后仍使用旧缓存；
        // 同一进程内的会话由 ScriptRuntime 缓存，不会重复下载。
        val text = ScriptHttp.getText(url)
        if (text.toByteArray(Charsets.UTF_8).size > MAX_SCRIPT_BYTES) {
            throw IllegalStateException("脚本文件过大，已拒绝加载")
        }
        file.writeText(text, Charsets.UTF_8)
        return file
    }
}
