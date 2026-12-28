package com.timetv.data

import coil.intercept.Interceptor
import coil.request.ImageResult

/** 在 Coil 发起图片请求前，把 TVBox 图片 URL 后缀里的 Referer / User-Agent 转成真实请求头 */
class ImageHeaderInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val data = request.data
        if (data is String) {
            val parsed = ImageUrlParser.parse(data)
            if (parsed.headers.isNotEmpty()) {
                val builder = request.newBuilder().data(parsed.url)
                parsed.headers.forEach { (name, value) -> builder.addHeader(name, value) }
                return chain.proceed(builder.build())
            }
        }
        return chain.proceed(request)
    }
}
