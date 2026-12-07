package com.biliwave.core.network.lyrics

import com.biliwave.core.model.TimedTextLine
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * 基于 LrcLib (lrclib.net) 的纯 KMP 在线 LRC 歌词匹配客户端
 */
class LrcLibClient(
    private val httpClient: HttpClient = HttpClient {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true })
        }
    },
) {
    suspend fun searchSyncedLyrics(
        rawTitle: String,
        durationSec: Int? = null,
    ): Result<List<TimedTextLine>> = runCatching {
        val cleanQuery = sanitizeTitle(rawTitle)
        if (cleanQuery.isBlank()) return@runCatching emptyList()

        val candidates: List<LrcLibEntry> = httpClient.get(SEARCH_URL) {
            header("User-Agent", "BiliWave/1.0 (https://github.com/biliwave)")
            parameter("q", cleanQuery)
        }.body()

        val syncedCandidates = candidates.filter { !it.syncedLyrics.isNullOrBlank() }
        val best = if (durationSec != null && durationSec > 0) {
            syncedCandidates.minByOrNull { item ->
                val itemDur = item.duration?.toInt() ?: durationSec
                abs(itemDur - durationSec)
            }
        } else {
            syncedCandidates.firstOrNull()
        }

        val rawLrc = best?.syncedLyrics ?: return@runCatching emptyList()
        TimedTextParsers.parseLrc(rawLrc)
    }

    internal companion object {
        const val SEARCH_URL = "https://lrclib.net/api/search"
        private val BRACKET_TAG_REGEX = Regex("""[【\[（(].*?[】\]）)]""")

        fun sanitizeTitle(raw: String): String {
            return raw.replace(BRACKET_TAG_REGEX, " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }
    }
}

@Serializable
private data class LrcLibEntry(
    val id: Long = 0L,
    val trackName: String = "",
    val artistName: String = "",
    val duration: Double? = null,
    val syncedLyrics: String? = null,
)
