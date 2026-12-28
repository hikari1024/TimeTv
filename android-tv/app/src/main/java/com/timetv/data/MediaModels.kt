package com.timetv.data

data class MediaItem(
    val id: Int,
    val mediaType: String, // "movie" | "tv"
    val title: String,
    val overview: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val voteAverage: Double = 0.0,
    val releaseDate: String = "",
    val genreIds: List<Int> = emptyList(),
    val popularity: Double = 0.0,
    val seasonCount: Int = 0,
    /** 空壳源模式：来自哪个站点、站点内的影片 ID、当前备注 */
    val siteKey: String = "",
    val vodId: String = "",
    val remarks: String = "",
    /** TMDB 增强结果单独保存，站源图片始终保留作为断网/图片线路不可达时的回退 */
    val tmdbPosterPath: String? = null,
    val tmdbBackdropPath: String? = null,
    /** TMDB 艺术字标题（透明 PNG/SVG），首页 Hero 优先用它替代纯文本标题 */
    val tmdbLogoPath: String? = null,
    /** 首页 Hero 展示的 TMDB 评分与简介；站源数据仍保留用于无匹配时回退 */
    val tmdbVoteAverage: Double = 0.0,
    val tmdbOverview: String = ""
) {
    val key: String get() = "$mediaType:$id"
    val year: String get() = releaseDate.take(4)
    val rating: String get() = if (voteAverage > 0) String.format("%.1f", voteAverage) else "—"
}

data class MediaRow(
    val title: String,
    val items: List<MediaItem>,
    val ranked: Boolean = false
)

data class HomeData(
    val hero: List<MediaItem> = emptyList(),
    val rows: List<MediaRow> = emptyList()
)

data class CastMember(
    val name: String,
    val character: String,
    val profilePath: String?
)

data class VideoItem(
    val key: String,
    val name: String,
    val site: String,
    val type: String
)

data class SeasonInfo(
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int,
    val posterPath: String?
)

data class EpisodeInfo(
    val episodeNumber: Int,
    val name: String,
    val overview: String,
    val stillPath: String?,
    val runtime: Int,
    val voteAverage: Double,
    val seasonNumber: Int
)

data class MediaDetail(
    val item: MediaItem,
    val tagline: String = "",
    val runtime: Int = 0,
    val genres: List<String> = emptyList(),
    val status: String = "",
    val homepage: String = "",
    val cast: List<CastMember> = emptyList(),
    val videos: List<VideoItem> = emptyList(),
    val backdrops: List<String> = emptyList(),
    val logoPath: String? = null,
    val seasons: List<SeasonInfo> = emptyList(),
    val similar: List<MediaItem> = emptyList(),
    /** 空壳源模式：源返回的播放线路与选集 */
    val playGroups: List<PlayGroup> = emptyList()
)
