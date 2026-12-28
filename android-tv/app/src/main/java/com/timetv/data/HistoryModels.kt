package com.timetv.data

/** 本地播放历史；URL 可能有时效，再次进入详情时会由内容源重新解析 */
data class HistoryEntry(
    val item: MediaItem,
    val episodeTitle: String,
    val url: String,
    val watchedAt: Long
)
