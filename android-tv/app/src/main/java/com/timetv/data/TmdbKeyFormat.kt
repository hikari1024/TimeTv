package com.timetv.data

/** TMDB 凭据格式：v3 为 32 位十六进制 API Key；v4 Read Access Token 为 JWT，走 Bearer */
object TmdbKeyFormat {
    fun isBearer(key: String): Boolean {
        val value = key.trim()
        return value.startsWith("eyJ", true) && value.count { it == '.' } >= 2
    }

    fun isValid(key: String): Boolean {
        val value = key.trim()
        return Regex("[0-9a-fA-F]{32}").matches(value) || isBearer(value)
    }
}
