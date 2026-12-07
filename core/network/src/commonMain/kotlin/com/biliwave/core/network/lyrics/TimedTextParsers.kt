package com.biliwave.core.network.lyrics

import com.biliwave.core.model.TimedTextLine
import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

@Serializable
data class BiliSubtitleBodyItem(
    val from: Double = 0.0,
    val to: Double = 0.0,
    val content: String = "",
)

@Serializable
data class BiliSubtitleFile(
    val body: List<BiliSubtitleBodyItem> = emptyList(),
)

/**
 * 纯 KMP B站 CC 字幕与 LRC 歌词解析器（参考 NeriPlayer BiliSubtitleParser）
 */
object TimedTextParsers {
    private val EDGE_MUSIC_NOTES_REGEX = Regex("""^(?:[♩♪♫♬🎵🎶][\uFE0E\uFE0F]?|\s)+|(?:[♩♪♫♬🎵🎶][\uFE0E\uFE0F]?|\s)+$""")
    private val LRC_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?]""")

    fun normalizeSubtitleUrl(rawUrl: String?): String {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://", ignoreCase = true) -> "https://${trimmed.substring(7)}"
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> "https://$trimmed"
        }
    }

    fun parseBiliSubtitleBody(items: List<BiliSubtitleBodyItem>): List<TimedTextLine> {
        return items.mapNotNull { item ->
            val cleaned = item.content.replace(EDGE_MUSIC_NOTES_REGEX, "").trim()
            if (cleaned.isEmpty()) return@mapNotNull null
            val startMs = (item.from * 1000.0).roundToLong().coerceAtLeast(0L)
            val endMs = (item.to * 1000.0).roundToLong().coerceAtLeast(startMs)
            TimedTextLine(startMs = startMs, endMs = endMs, text = cleaned)
        }.sortedBy { it.startMs }
    }

    fun parseLrc(lrcContent: String): List<TimedTextLine> {
        val rawEntries = mutableListOf<Pair<Long, String>>()
        lrcContent.lineSequence().forEach { line ->
            val matches = LRC_TAG_REGEX.findAll(line).toList()
            if (matches.isEmpty()) return@forEach
            val text = line.replace(LRC_TAG_REGEX, "").trim()
            if (text.isEmpty()) return@forEach

            for (match in matches) {
                val min = match.groupValues[1].toLongOrNull() ?: continue
                val sec = match.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = match.groupValues[3]
                val msPart = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val startMs = min * 60_000L + sec * 1_000L + msPart
                rawEntries += startMs to text
            }
        }

        val sorted = rawEntries.sortedBy { it.first }
        return sorted.mapIndexed { index, (startMs, text) ->
            val nextStart = sorted.getOrNull(index + 1)?.first ?: (startMs + 5_000L)
            TimedTextLine(
                startMs = startMs,
                endMs = nextStart.coerceAtLeast(startMs),
                text = text,
            )
        }
    }
}
