package com.biliwave.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class TimedTextSourceType(val label: String) {
    CC_SUBTITLE("CC 字幕"),
    LRC_LYRIC("LRC 歌词"),
}

@Serializable
data class TimedTextLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val translation: String? = null,
)

enum class SleepTimerOption(val label: String, val durationMs: Long?) {
    OFF("关闭定时", null),
    AFTER_CURRENT("播完当前曲目", -1L),
    MINUTES_15("15 分钟", 15 * 60 * 1000L),
    MINUTES_30("30 分钟", 30 * 60 * 1000L),
    MINUTES_60("60 分钟", 60 * 60 * 1000L),
    CUSTOM("自定义", null),
}
