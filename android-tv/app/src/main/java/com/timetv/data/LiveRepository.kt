package com.timetv.data

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** 解析订阅根 lives[] 指向的 TVBox 常见直播列表（M3U / TXT） */
object LiveRepository {
    private val executor = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    private fun <T> async(callable: Callable<T>, onSuccess: (T) -> Unit, onError: (Exception) -> Unit) {
        executor.submit {
            try {
                val result = callable.call()
                main.post { onSuccess(result) }
            } catch (e: Exception) {
                main.post { onError(e) }
            }
        }
    }

    /** 优先使用当前站点的直播列表；当前站点没有时回退为所有已导入订阅的 lives */
    fun sourcesForCurrent(): List<LiveSource> {
        val all = SourceStore.liveSources()
        val active = SourceStore.activeSite()
        val preferred = if (active != null) {
            all.filter { it.subscription == active.subscription }
        } else emptyList()
        return (preferred.ifEmpty { all }).distinctBy { it.url }
    }

    fun load(onSuccess: (List<LiveGroup>) -> Unit, onError: (Exception) -> Unit) {
        async({
            val sources = sourcesForCurrent()
            if (sources.isEmpty()) {
                throw IllegalStateException("当前订阅未包含直播列表（lives）")
            }
            val merged = LinkedHashMap<String, MutableList<LiveChannel>>()
            val errors = mutableListOf<String>()
            var loaded = 0
            sources.take(8).forEach { source ->
                try {
                    val text = ScriptHttp.getText(
                        source.url,
                        userAgent = source.ua.ifBlank { ScriptHttp.TVBOX_UA }
                    )
                    val channels = LivePlaylistParser.parse(text, source.group, source.logo)
                    if (channels.isNotEmpty()) {
                        loaded++
                        channels.forEach { channel ->
                            merged.getOrPut(channel.group.ifBlank { source.name }) { mutableListOf() }
                                .add(channel)
                        }
                    }
                } catch (e: Exception) {
                    errors.add("${source.name}: ${e.message ?: "加载失败"}")
                }
            }
            if (loaded == 0) {
                throw IllegalStateException(
                    if (errors.isEmpty()) "直播列表为空"
                    else "直播列表加载失败：${errors.take(2).joinToString("；")}"
                )
            }
            merged.map { (name, channels) ->
                LiveGroup(name, channels.distinctBy { it.name + "|" + it.url })
            }.filter { it.channels.isNotEmpty() }
        }, onSuccess, onError)
    }

}
