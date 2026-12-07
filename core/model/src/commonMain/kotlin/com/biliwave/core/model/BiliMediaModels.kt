package com.biliwave.core.model

import kotlinx.serialization.Serializable

/**
 * Bilibili 音频音质偏好档位
 */
@Serializable
enum class BiliAudioQuality(val key: String, val label: String, val minBitrateKbps: Int) {
    LOW("low", "省流 64K", 48),
    MEDIUM("medium", "标准 132K", 112),
    HIGH("high", "高清 192K", 160),
    LOSSLESS("lossless", "无损 FLAC", 320),
    DOLBY("dolby", "杜比全景声", 320),
    HIRES("hires", "Hi-Res 无损", 1000);
}

/**
 * Bilibili 单条可播音频源（最小播放单元：对应某个 BV 的特定分P）
 */
@Serializable
data class BiliAudioTrack(
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val pageIndex: Int = 1,
    val title: String,
    val partTitle: String? = null,
    val uploaderName: String,
    val uploaderMid: Long,
    val coverUrl: String,
    val durationMs: Long,
    val isLongAudio: Boolean = durationMs >= 5 * 60 * 1000L,
    val lastPositionMs: Long = 0L,
)

/**
 * Bilibili 分P / 合集详情
 */
@Serializable
data class BiliMediaCollection(
    val bvid: String,
    val aid: Long,
    val title: String,
    val description: String,
    val coverUrl: String,
    val uploaderName: String,
    val uploaderMid: Long,
    val parts: List<BiliAudioTrack>,
    val seasonTitle: String? = null,
    val seasonEpisodes: List<BiliAudioTrack> = emptyList(),
)

@Serializable
data class BiliSkipSegment(
    val startMs: Long,
    val endMs: Long,
    val category: String,
)

/**
 * 解析出的音频流信息
 */
@Serializable
data class BiliAudioStream(
    val url: String,
    val backupUrls: List<String> = emptyList(),
    val mimeType: String,
    val bitrateKbps: Int,
    val qualityTag: String? = null,
)
