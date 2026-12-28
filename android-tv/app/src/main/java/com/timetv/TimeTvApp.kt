package com.timetv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.timetv.data.SettingsStore
import com.timetv.data.SourceStore
import com.timetv.data.SpiderRuntime
import com.timetv.data.ImageHeaderInterceptor

class TimeTvApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
        SourceStore.init(this)
        // 仅保存 Application 引用，dex/JAR 包在选中脚本源时按订阅配置自动加载。
        SpiderRuntime.attach(this)
        // CPython 随 APK 内置；只在进程启动时初始化解释器，具体 py 源仍按需下载和加载。
        if (!Python.isStarted()) Python.start(AndroidPlatform(this))
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .crossfade(true)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(java.io.File(cacheDir, "tmdb_images"))
                .maxSizeBytes(300L * 1024 * 1024)
                .build()
        }
        .components {
            add(SvgDecoder.Factory())
            add(ImageHeaderInterceptor())
        }
        .build()
}
