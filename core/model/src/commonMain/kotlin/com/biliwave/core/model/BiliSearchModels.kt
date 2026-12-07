package com.biliwave.core.model

import kotlinx.serialization.Serializable

@Serializable
data class BiliSearchVideoItem(
    val aid: Long,
    val bvid: String,
    val title: String,
    val author: String,
    val mid: Long,
    val coverUrl: String,
    val durationSec: Int,
    val playCount: Long? = null,
    val pubdate: Long? = null,
)

@Serializable
data class BiliSearchVideoPage(
    val page: Int,
    val pageSize: Int,
    val totalResults: Int,
    val totalPages: Int,
    val items: List<BiliSearchVideoItem>,
)

sealed interface BiliDirectTarget {
    data class Bvid(val bvid: String) : BiliDirectTarget
    data class Avid(val aid: Long) : BiliDirectTarget
}
