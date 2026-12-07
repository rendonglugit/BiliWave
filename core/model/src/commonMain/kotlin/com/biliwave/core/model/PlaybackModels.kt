package com.biliwave.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class RepeatMode {
    OFF,
    ALL,
    ONE,
    PAUSE_AFTER_CURRENT // 长音频/助眠刚需：播完当前分P后暂停
}

@Serializable
data class PlaybackState(
    val currentTrack: BiliAudioTrack? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val activeQualityLabel: String = "",
    val sleepTimerRemainingMs: Long? = null,
    val errorMessage: String? = null,
    val volume: Float = 1.0f,
)
