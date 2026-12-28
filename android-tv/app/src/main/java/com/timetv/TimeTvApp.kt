package com.timetv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.timetv.data.SettingsStore
import com.timetv.data.SourceStore
import com.timetv.data.SpiderRuntime

class TimeTvApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
        SourceStore.init(this)
        // 仅保存 Application 引用，不在此加载任何 spider 包（须用户显式开启）
        SpiderRuntime.attach(this)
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
        .build()
}
