package com.timetv.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.IDN
import java.net.URL
import java.nio.charset.Charset

data class ScriptResponse(
    val url: String,
    val code: Int,
    val body: String,
    val headers: Map<String, String>
)

/** 脚本运行时共用的同步 HTTP 客户端（JS 宿主调用、脚本下载与直播列表共用） */
object ScriptHttp {
    const val TVBOX_UA = "okhttp/3.12.1"

    private fun normalize(raw: String): String {
        var value = raw.trim()
        if (!value.contains("://")) value = "http://$value"
        val url = URL(value)
        val host = url.host
        val ascii = runCatching {
            if (host.all { it.code < 128 }) host else IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES)
        }.getOrDefault(host)
        val port = if (url.port > 0) ":${url.port}" else ""
        val path = url.path.ifBlank { "/" }
        val query = url.query?.let { "?$it" }.orEmpty()
        return "${url.protocol}://$ascii$port$path$query"
    }

    private fun charsetOf(contentType: String?): Charset {
        val name = contentType?.substringAfter("charset=", "")?.substringBefore(";")?.trim()
            ?.trim('"', '\'')
        return runCatching { if (name.isNullOrBlank()) Charsets.UTF_8 else Charset.forName(name) }
            .getOrDefault(Charsets.UTF_8)
    }

    fun request(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        connectTimeoutMs: Int = 15000,
        readTimeoutMs: Int = 25000
    ): ScriptResponse {
        var current = normalize(url)
        val httpMethod = method.uppercase()
        for (hop in 0..5) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                requestMethod = httpMethod
                instanceFollowRedirects = false
                setRequestProperty("Accept", "*/*")
                if (!headers.keys.any { it.equals("User-Agent", true) }) {
                    setRequestProperty("User-Agent", TVBOX_UA)
                }
                headers.forEach { (name, value) -> setRequestProperty(name, value) }
                if (body != null) {
                    doOutput = true
                    if (!headers.keys.any { it.equals("Content-Type", true) }) {
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    }
                }
            }
            try {
                if (body != null && httpMethod !in setOf("GET", "HEAD")) {
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val location = conn.getHeaderField("Location")
                if (code in 300..399 && !location.isNullOrBlank()) {
                    current = URL(URL(current), location).toString()
                    continue
                }
                val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                val charset = charsetOf(conn.contentType)
                val text = stream?.let {
                    BufferedReader(InputStreamReader(it, charset)).use { reader -> reader.readText() }
                }.orEmpty()
                val responseHeaders = conn.headerFields
                    .filterKeys { it != null }
                    .mapKeys { it.key.lowercase() }
                    .mapValues { (_, values) -> values.orEmpty().joinToString(", ") }
                return ScriptResponse(current, code, text, responseHeaders)
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("重定向次数过多")
    }

    fun getText(
        url: String,
        headers: Map<String, String> = emptyMap(),
        userAgent: String = TVBOX_UA
    ): String {
        val merged = LinkedHashMap<String, String>()
        if (userAgent.isNotBlank()) merged["User-Agent"] = userAgent
        merged.putAll(headers)
        val response = request(url, headers = merged)
        if (response.code !in 200..299) throw IllegalStateException("HTTP_${response.code}")
        return response.body
    }
}
