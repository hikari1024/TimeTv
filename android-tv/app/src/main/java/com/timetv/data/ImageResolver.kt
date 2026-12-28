package com.timetv.data

/** 一张图片的主地址与兜底地址（均为原始站源 URL 或 TMDB path） */
data class ImageChoice(
    val primary: String? = null,
    val fallback: String? = null
)

/**
 * 图片策略：
 *  - 未配置 TMDB Key：只使用站源图片，详情背景在站源未提供横图时回退到站源竖图；
 *  - 已配置 TMDB Key：详情与 Hero 优先 TMDB，失败时回退站源；
 *  - 首页片单按需求优先显示站源海报；站源图加载失败或缺失时，才用 TMDB 补位。
 */
object ImageResolver {
    private fun String?.valid(): String? = this?.trim()?.takeIf { it.isNotBlank() }

    fun poster(item: MediaItem, tmdbEnabled: Boolean, preferSource: Boolean = false): ImageChoice {
        val source = item.posterPath.valid()
        val tmdb = item.tmdbPosterPath.valid()
        if (!tmdbEnabled) return ImageChoice(source, null)

        if (preferSource) {
            return when {
                source != null && source != tmdb -> ImageChoice(source, tmdb)
                tmdb != null -> ImageChoice(tmdb, source?.takeIf { it != tmdb })
                else -> ImageChoice(source, null)
            }
        }
        return when {
            tmdb != null -> ImageChoice(tmdb, source?.takeIf { it != tmdb })
            else -> ImageChoice(source, null)
        }
    }

    fun backdrop(item: MediaItem, tmdbEnabled: Boolean): ImageChoice {
        val sourceBackdrop = (item.backdropPath.valid() ?: item.posterPath.valid())
        val tmdbBackdrop = (item.tmdbBackdropPath.valid() ?: item.tmdbPosterPath.valid())
        if (!tmdbEnabled) return ImageChoice(sourceBackdrop, null)
        return when {
            tmdbBackdrop != null ->
                ImageChoice(tmdbBackdrop, sourceBackdrop?.takeIf { it != tmdbBackdrop })
            else -> ImageChoice(sourceBackdrop, null)
        }
    }
}
