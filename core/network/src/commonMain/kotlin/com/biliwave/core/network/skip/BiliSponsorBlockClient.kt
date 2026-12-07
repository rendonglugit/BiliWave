package com.biliwave.core.network.skip

import com.biliwave.core.model.BiliSkipSegment
import com.biliwave.core.network.crypto.Sha256
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 纯 KMP BiliSponsorBlock 客户端（移植自 NeriPlayer BiliSponsorBlockClient）
 */
class BiliSponsorBlockClient(
    private val httpClient: HttpClient = HttpClient {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true })
        }
    },
) {
    suspend fun fetchSkipSegments(bvid: String): Result<List<BiliSkipSegment>> = runCatching {
        val prefix = hashPrefix(bvid)
        val resp = httpClient.get("$API_URL$prefix") {
            header("User-Agent", "BiliWave/1.0")
        }
        if (resp.status == HttpStatusCode.NotFound) return@runCatching emptyList()
        val entries: List<SponsorBlockVideoEntry> = resp.body()
        val matched = entries.firstOrNull { it.videoID.equals(bvid, ignoreCase = true) }
            ?: return@runCatching emptyList()

        matched.segments.mapNotNull { seg ->
            if (seg.segment.size < 2) return@mapNotNull null
            val startMs = (seg.segment[0] * 1000.0).toLong().coerceAtLeast(0L)
            val endMs = (seg.segment[1] * 1000.0).toLong().coerceAtLeast(startMs)
            if (endMs - startMs < 500L) return@mapNotNull null
            BiliSkipSegment(
                startMs = startMs,
                endMs = endMs,
                category = seg.category,
            )
        }.sortedBy { it.startMs }
    }

    internal companion object {
        const val API_URL = "https://bsbsb.top/api/skipSegments/"

        fun hashPrefix(bvid: String): String = Sha256.hex(bvid).take(4)
    }
}

@Serializable
private data class SponsorBlockVideoEntry(
    val videoID: String = "",
    val segments: List<SponsorBlockSegmentRaw> = emptyList(),
)

@Serializable
private data class SponsorBlockSegmentRaw(
    val segment: List<Double> = emptyList(),
    val category: String = "sponsor",
)
