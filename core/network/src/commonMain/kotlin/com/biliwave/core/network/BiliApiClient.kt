package com.biliwave.core.network

import com.biliwave.core.model.BiliAudioQuality
import com.biliwave.core.model.BiliAudioStream
import com.biliwave.core.model.BiliFavFolder
import com.biliwave.core.model.BiliFavMediaItem
import com.biliwave.core.model.BiliMediaCollection
import com.biliwave.core.model.BiliQrPollResult
import com.biliwave.core.model.BiliQrSession
import com.biliwave.core.model.BiliSearchVideoItem
import com.biliwave.core.model.BiliSearchVideoPage
import com.biliwave.core.model.BiliUploaderProfile
import com.biliwave.core.model.BiliUserSession
import com.biliwave.core.model.TimedTextLine
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/**
 * Bilibili API 客户端接口（KMP 共享层）
 */
interface BiliApiClient {
    fun updateUserSession(session: BiliUserSession?)
    suspend fun ensureGuestSession(): Result<Unit>
    suspend fun generateQrSession(): Result<BiliQrSession>
    suspend fun pollQrSession(qrcodeKey: String): Result<BiliQrPollResult>
    suspend fun fetchCurrentUser(): Result<BiliUserSession?>
    suspend fun getCreatedFavFolders(mid: Long): Result<List<BiliFavFolder>>
    suspend fun getFavFolderMedias(mediaId: Long, page: Int = 1): Result<List<BiliFavMediaItem>>
    suspend fun getVideoCollection(bvid: String): Result<BiliMediaCollection>
    suspend fun resolveAudioStreams(
        bvid: String,
        cid: Long,
        preferredQuality: BiliAudioQuality,
    ): Result<List<BiliAudioStream>>
    suspend fun searchVideos(
        keyword: String,
        page: Int = 1,
        onlyMusicZone: Boolean = false,
    ): Result<BiliSearchVideoPage>
    suspend fun getMusicHotRank(): Result<List<BiliSearchVideoItem>>
    suspend fun getUploaderProfile(mid: Long): Result<BiliUploaderProfile>
    suspend fun getUploaderVideos(mid: Long, page: Int = 1, order: String = "pubdate"): Result<List<BiliSearchVideoItem>>
    suspend fun getCcSubtitles(
        bvid: String,
        cid: Long,
    ): Result<List<TimedTextLine>>
    suspend fun downloadAudioBytes(url: String): Result<ByteArray>
    suspend fun resolveShortUrl(shortUrl: String): Result<String>
    suspend fun reportPlayHeartbeat(aid: Long, cid: Long, playedSec: Long): Result<Unit>
}

object BiliHttpHeaders {
    const val REFERER = "https://www.bilibili.com/"
    const val USER_AGENT =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
}

fun createBiliHttpClient(): HttpClient = HttpClient {
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                coerceInputValues = true
            }
        )
    }
    defaultRequest {
        header("Referer", BiliHttpHeaders.REFERER)
        header("User-Agent", BiliHttpHeaders.USER_AGENT)
    }
}
