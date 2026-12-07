package com.biliwave.core.network

import com.biliwave.core.model.BiliAudioQuality
import com.biliwave.core.model.BiliAudioStream
import com.biliwave.core.model.BiliAudioTrack
import com.biliwave.core.model.BiliFavFolder
import com.biliwave.core.model.BiliFavMediaItem
import com.biliwave.core.model.BiliMediaCollection
import com.biliwave.core.model.BiliQrPollResult
import com.biliwave.core.model.BiliQrSession
import com.biliwave.core.model.BiliQrStatus
import com.biliwave.core.model.BiliSearchVideoItem
import com.biliwave.core.model.BiliSearchVideoPage
import com.biliwave.core.model.BiliUploaderProfile
import com.biliwave.core.model.BiliUserSession
import com.biliwave.core.model.TimedTextLine
import com.biliwave.core.network.codec.BiliVideoIdCodec
import com.biliwave.core.network.crypto.WbiSigner
import com.biliwave.core.network.lyrics.BiliSubtitleFile
import com.biliwave.core.network.lyrics.TimedTextParsers
import com.biliwave.core.network.platform.currentEpochSeconds
import com.biliwave.core.network.stream.BiliStreamPolicy
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.readRawBytes
import io.ktor.http.parameters
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class KtorBiliApiClient(
    private val httpClient: HttpClient = createBiliHttpClient(),
) : BiliApiClient {

    private val wbiMutex = Mutex()
    private val guestMutex = Mutex()
    private var cachedMixinKey: String? = null
    private var cachedAtSeconds: Long = 0L
    private var buvid3: String? = null
    private var buvid4: String? = null
    private var userSession: BiliUserSession? = null

    override fun updateUserSession(session: BiliUserSession?) {
        userSession = session
    }

    override suspend fun generateQrSession(): Result<BiliQrSession> = runCatching {
        val resp: BiliApiEnvelope<BiliQrGenerateData> = httpClient.get(QR_GENERATE_URL).body()
        val data = resp.requireData("qrcode/generate")
        BiliQrSession(qrcodeKey = data.qrcodeKey, qrUrl = data.url)
    }

    override suspend fun pollQrSession(qrcodeKey: String): Result<BiliQrPollResult> = runCatching {
        val httpResp = httpClient.get(QR_POLL_URL) {
            parameter("qrcode_key", qrcodeKey)
        }
        val resp: BiliApiEnvelope<BiliQrPollData> = httpResp.body()
        val data = resp.requireData("qrcode/poll")
        when (data.code) {
            0 -> {
                val cookieMap = extractCookiesFromResponse(httpResp.headers.getAll("Set-Cookie").orEmpty(), data.url)
                val sessData = cookieMap["SESSDATA"].orEmpty()
                val biliJct = cookieMap["bili_jct"].orEmpty()
                val dedeUserId = cookieMap["DedeUserID"].orEmpty()
                val baseSession = BiliUserSession(
                    sessData = sessData,
                    biliJct = biliJct,
                    dedeUserId = dedeUserId,
                    mid = dedeUserId.toLongOrNull() ?: 0L,
                )
                updateUserSession(baseSession)
                val enriched = fetchCurrentUser().getOrNull() ?: baseSession
                BiliQrPollResult(status = BiliQrStatus.SUCCESS, message = "登录成功", session = enriched)
            }
            86101 -> BiliQrPollResult(status = BiliQrStatus.WAITING_SCAN, message = "等待扫码")
            86090 -> BiliQrPollResult(status = BiliQrStatus.SCANNED_WAIT_CONFIRM, message = "已扫码，请在手机端确认")
            86038 -> BiliQrPollResult(status = BiliQrStatus.EXPIRED, message = "二维码已过期")
            else -> BiliQrPollResult(status = BiliQrStatus.ERROR, message = data.message.ifBlank { "扫码状态异常 (${data.code})" })
        }
    }

    override suspend fun fetchCurrentUser(): Result<BiliUserSession?> = runCatching {
        val current = userSession ?: return@runCatching null
        val nav: BiliApiEnvelope<BiliNavData> = httpClient.get(NAV_URL) {
            applyGuestCookie()
        }.body()
        val data = nav.data ?: return@runCatching null
        if (!data.isLogin) return@runCatching null
        val updated = current.copy(
            mid = data.mid,
            uname = data.uname,
            faceUrl = normalizeCoverUrl(data.face),
        )
        userSession = updated
        updated
    }

    override suspend fun getCreatedFavFolders(mid: Long): Result<List<BiliFavFolder>> = runCatching {
        ensureGuestSession()
        val resp: BiliApiEnvelope<BiliFavFolderListData> = httpClient.get(FAV_CREATED_LIST_ALL) {
            applyGuestCookie()
            parameter("up_mid", mid.toString())
        }.body()
        val list = resp.data?.list.orEmpty()
        list.map { folder ->
            BiliFavFolder(
                mediaId = folder.id,
                title = folder.title,
                mediaCount = folder.mediaCount,
            )
        }
    }

    override suspend fun getFavFolderMedias(mediaId: Long, page: Int): Result<List<BiliFavMediaItem>> = runCatching {
        ensureGuestSession()
        val resp: BiliApiEnvelope<BiliFavResourceListData> = httpClient.get(FAV_RESOURCE_LIST) {
            applyGuestCookie()
            parameter("media_id", mediaId.toString())
            parameter("pn", page.toString())
            parameter("ps", "20")
            parameter("platform", "web")
        }.body()
        resp.data?.medias.orEmpty().mapNotNull { media ->
            if (media.bvid.isBlank() && media.id <= 0L) return@mapNotNull null
            BiliFavMediaItem(
                aid = media.id,
                bvid = media.bvid.ifBlank { BiliVideoIdCodec.aidToBvid(media.id) },
                title = media.title,
                coverUrl = normalizeCoverUrl(media.cover),
                uploaderName = media.upper.name,
                uploaderMid = media.upper.mid,
                durationSec = media.duration,
            )
        }
    }

    override suspend fun ensureGuestSession(): Result<Unit> = runCatching {
        if (!buvid3.isNullOrBlank()) return@runCatching
        guestMutex.withLock {
            if (!buvid3.isNullOrBlank()) return@withLock
            val spi: BiliApiEnvelope<BiliSpiData> = httpClient.get(SPI_URL).body()
            val data = spi.requireData("finger/spi")
            buvid3 = data.b3.takeIf { it.isNotBlank() }
            buvid4 = data.b4.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun getVideoCollection(bvid: String): Result<BiliMediaCollection> = runCatching {
        ensureGuestSession()
        val mixinKey = getOrRefreshMixinKey()
        val signed = WbiSigner.signParams(mapOf("bvid" to bvid), mixinKey)
        val response: BiliApiEnvelope<BiliViewData> = httpClient.get(VIEW_URL) {
            applyGuestCookie()
            signed.forEach { (k, v) -> parameter(k, v) }
        }.body()

        val data = response.requireData("view")
        val cover = normalizeCoverUrl(data.pic)
        val parts = data.pages.map { page ->
            BiliAudioTrack(
                bvid = data.bvid,
                aid = data.aid,
                cid = page.cid,
                pageIndex = page.page,
                title = data.title,
                partTitle = page.part.takeIf { it.isNotBlank() },
                uploaderName = data.owner.name,
                uploaderMid = data.owner.mid,
                coverUrl = cover,
                durationMs = page.duration * 1000L,
            )
        }

        val season = data.ugcSeason
        val seasonEpisodes = season?.sections.orEmpty()
            .flatMap { it.episodes.orEmpty() }
            .mapIndexedNotNull { index, ep ->
                val epBvid = ep.bvid.ifBlank { BiliVideoIdCodec.aidToBvid(ep.aid) }
                if (epBvid.isBlank() || ep.cid <= 0L) return@mapIndexedNotNull null
                BiliAudioTrack(
                    bvid = epBvid,
                    aid = ep.aid,
                    cid = ep.cid,
                    pageIndex = index + 1,
                    title = season?.title?.ifBlank { data.title } ?: data.title,
                    partTitle = ep.title.takeIf { it.isNotBlank() },
                    uploaderName = data.owner.name,
                    uploaderMid = data.owner.mid,
                    coverUrl = ep.arc?.pic?.takeIf { it.isNotBlank() }?.let(::normalizeCoverUrl) ?: cover,
                    durationMs = (ep.arc?.duration ?: 0L) * 1000L,
                )
            }

        BiliMediaCollection(
            bvid = data.bvid,
            aid = data.aid,
            title = data.title,
            description = data.desc,
            coverUrl = cover,
            uploaderName = data.owner.name,
            uploaderMid = data.owner.mid,
            parts = parts,
            seasonTitle = season?.title?.takeIf { it.isNotBlank() },
            seasonEpisodes = seasonEpisodes,
        )
    }

    override suspend fun resolveAudioStreams(
        bvid: String,
        cid: Long,
        preferredQuality: BiliAudioQuality,
    ): Result<List<BiliAudioStream>> = runCatching {
        ensureGuestSession()
        val mixinKey = getOrRefreshMixinKey()
        val signed = WbiSigner.signParams(
            params = mapOf(
                "bvid" to bvid,
                "cid" to cid.toString(),
                "fnval" to "4048",
                "fnver" to "0",
                "fourk" to "1",
                "otype" to "json",
                "platform" to "pc",
                "high_quality" to "1",
                "try_look" to "1",
            ),
            mixinKey = mixinKey,
        )

        val response: BiliApiEnvelope<BiliPlayUrlData> = httpClient.get(PLAY_URL) {
            applyGuestCookie()
            signed.forEach { (k, v) -> parameter(k, v) }
        }.body()

        val playData = response.requireData("playurl")
        val dash = playData.dash
        val allStreams = buildList {
            dash?.audio.orEmpty().forEach { item ->
                item.toAudioStream(qualityTag = null)?.let(::add)
            }
            dash?.dolby?.audio.orEmpty().forEach { item ->
                item.toAudioStream(qualityTag = "dolby")?.let(::add)
            }
            dash?.flac?.audio?.let { item ->
                item.toAudioStream(qualityTag = "hires")?.let(::add)
            }
            if (isEmpty()) {
                playData.durl.orEmpty().forEach { durl ->
                    val urls = BiliStreamPolicy.prioritizeUrls(durl.url, durl.backupUrl.orEmpty())
                    val primary = urls.firstOrNull()
                    if (primary != null) {
                        add(
                            BiliAudioStream(
                                url = primary,
                                backupUrls = urls.drop(1),
                                mimeType = "video/mp4",
                                bitrateKbps = 128,
                            )
                        )
                    }
                }
            }
        }

        val preferred = BiliStreamPolicy.selectByPreference(allStreams, preferredQuality)
        if (preferred != null) {
            listOf(preferred) + allStreams.filter { it.url != preferred.url }
        } else {
            allStreams
        }
    }

    override suspend fun searchVideos(
        keyword: String,
        page: Int,
        onlyMusicZone: Boolean,
    ): Result<BiliSearchVideoPage> = runCatching {
        ensureGuestSession()
        val mixinKey = getOrRefreshMixinKey()
        val signed = WbiSigner.signParams(
            params = mapOf(
                "search_type" to "video",
                "keyword" to keyword,
                "order" to "totalrank",
                "duration" to "0",
                "tids" to if (onlyMusicZone) MUSIC_ZONE_TID.toString() else "0",
                "page" to page.toString(),
            ),
            mixinKey = mixinKey,
        )

        val response: BiliApiEnvelope<BiliSearchVideoData> = httpClient.get(SEARCH_TYPE_URL) {
            applyGuestCookie()
            signed.forEach { (k, v) -> parameter(k, v) }
        }.body()

        val data = response.requireData("search/type")
        val items = data.result.mapNotNull { item ->
            if (item.type != "video") return@mapNotNull null
            val titlePlain = stripSearchHighlight(item.title)
            if (item.aid <= 0L || titlePlain.isBlank()) return@mapNotNull null
            val bvid = item.bvid.ifBlank { BiliVideoIdCodec.aidToBvid(item.aid) }
            BiliSearchVideoItem(
                aid = item.aid,
                bvid = bvid,
                title = titlePlain,
                author = stripSearchHighlight(item.author),
                mid = item.mid,
                coverUrl = normalizeCoverUrl(item.pic),
                durationSec = parseDurationSeconds(item.duration),
                playCount = item.play,
                pubdate = item.pubdate,
            )
        }

        BiliSearchVideoPage(
            page = data.page,
            pageSize = data.pagesize,
            totalResults = data.numResults,
            totalPages = data.numPages,
            items = items,
        )
    }

    override suspend fun getMusicHotRank(): Result<List<BiliSearchVideoItem>> = runCatching {
        ensureGuestSession()
        val response: BiliApiEnvelope<List<BiliRankRegionRaw>> = httpClient.get(MUSIC_HOT_RANK_URL) {
            applyGuestCookie()
            parameter("rid", MUSIC_ZONE_TID.toString())
            parameter("type", "all")
            parameter("pn", "1")
            parameter("ps", "50")
        }.body()

        response.requireData("rank/region").mapNotNull { item ->
            val aid = item.param.trim().toLongOrNull() ?: 0L
            val bvid = BiliVideoIdCodec.aidToBvid(aid)
            if (aid <= 0L || bvid.isBlank()) return@mapNotNull null
            BiliSearchVideoItem(
                aid = aid,
                bvid = bvid,
                title = stripSearchHighlight(item.title),
                author = stripSearchHighlight(item.name),
                mid = item.mid,
                coverUrl = normalizeCoverUrl(item.cover),
                durationSec = item.duration,
                playCount = item.play,
                pubdate = item.pubDate,
            )
        }
    }

    override suspend fun getUploaderProfile(mid: Long): Result<BiliUploaderProfile> = runCatching {
        ensureGuestSession()
        val mixinKey = getOrRefreshMixinKey()
        val signed = WbiSigner.signParams(mapOf("mid" to mid.toString()), mixinKey)
        val response: BiliApiEnvelope<BiliSpaceAccInfoRaw> = httpClient.get(SPACE_ACC_INFO_URL) {
            applyGuestCookie()
            signed.forEach { (k, v) -> parameter(k, v) }
        }.body()
        val data = response.requireData("space/acc/info")
        BiliUploaderProfile(
            mid = data.mid,
            name = data.name,
            faceUrl = normalizeCoverUrl(data.face),
            sign = data.sign,
        )
    }

    override suspend fun getUploaderVideos(mid: Long, page: Int, order: String): Result<List<BiliSearchVideoItem>> = runCatching {
        ensureGuestSession()
        val mixinKey = getOrRefreshMixinKey()
        val signed = WbiSigner.signParams(
            params = mapOf(
                "mid" to mid.toString(),
                "pn" to page.toString(),
                "ps" to "30",
                "order" to order,
            ),
            mixinKey = mixinKey,
        )
        val response: BiliApiEnvelope<BiliSpaceArchiveData> = httpClient.get(SPACE_ARCHIVES_URL) {
            applyGuestCookie()
            signed.forEach { (k, v) -> parameter(k, v) }
        }.body()

        val vlist = response.requireData("space/arc/search").list?.vlist.orEmpty()
        vlist.mapNotNull { item ->
            val bvid = item.bvid.ifBlank { BiliVideoIdCodec.aidToBvid(item.aid) }
            if (item.aid <= 0L || bvid.isBlank()) return@mapNotNull null
            BiliSearchVideoItem(
                aid = item.aid,
                bvid = bvid,
                title = item.title,
                author = item.author,
                mid = item.mid,
                coverUrl = normalizeCoverUrl(item.pic),
                durationSec = parseDurationSeconds(item.length),
                playCount = item.play,
                pubdate = item.created,
            )
        }
    }

    override suspend fun getCcSubtitles(
        bvid: String,
        cid: Long,
    ): Result<List<TimedTextLine>> = runCatching {
        ensureGuestSession()
        val mixinKey = getOrRefreshMixinKey()
        val signed = WbiSigner.signParams(
            params = mapOf("bvid" to bvid, "cid" to cid.toString()),
            mixinKey = mixinKey,
        )
        val playerInfo: BiliApiEnvelope<BiliPlayerV2Data> = httpClient.get(PLAYER_V2_URL) {
            applyGuestCookie()
            signed.forEach { (k, v) -> parameter(k, v) }
        }.body()

        val tracks = playerInfo.data?.subtitle?.subtitles.orEmpty()
        val preferredTrack = tracks.firstOrNull { it.lan.startsWith("zh", ignoreCase = true) }
            ?: tracks.firstOrNull()
            ?: return@runCatching emptyList()

        val subtitleUrl = TimedTextParsers.normalizeSubtitleUrl(preferredTrack.subtitleUrl)
        if (subtitleUrl.isBlank()) return@runCatching emptyList()

        val file: BiliSubtitleFile = httpClient.get(subtitleUrl).body()
        TimedTextParsers.parseBiliSubtitleBody(file.body)
    }

    override suspend fun downloadAudioBytes(url: String): Result<ByteArray> = runCatching {
        httpClient.get(url) {
            applyGuestCookie()
        }.readRawBytes()
    }

    override suspend fun resolveShortUrl(shortUrl: String): Result<String> = runCatching {
        val resp = httpClient.get(shortUrl)
        resp.call.request.url.toString()
    }

    override suspend fun reportPlayHeartbeat(aid: Long, cid: Long, playedSec: Long): Result<Unit> = runCatching {
        val session = userSession ?: return@runCatching
        if (session.sessData.isBlank() || session.biliJct.isBlank()) return@runCatching

        val shadow: BiliApiEnvelope<Boolean> = httpClient.get(HISTORY_SHADOW_URL) {
            applyGuestCookie()
        }.body()
        if (shadow.data == true) return@runCatching

        httpClient.submitForm(
            url = HEARTBEAT_URL,
            formParameters = parameters {
                append("aid", aid.toString())
                append("cid", cid.toString())
                append("type", "3")
                append("played_time", playedSec.coerceAtLeast(0L).toString())
                append("csrf", session.biliJct)
            },
        ) {
            applyGuestCookie()
        }
        Unit
    }

    private fun io.ktor.client.request.HttpRequestBuilder.applyGuestCookie() {
        val parts = buildList {
            buvid3?.let { add("buvid3=$it") }
            buvid4?.let { add("buvid4=$it") }
            userSession?.let { s ->
                if (s.sessData.isNotBlank()) add("SESSDATA=${s.sessData}")
                if (s.biliJct.isNotBlank()) add("bili_jct=${s.biliJct}")
                if (s.dedeUserId.isNotBlank()) add("DedeUserID=${s.dedeUserId}")
            }
        }
        if (parts.isNotEmpty()) {
            header("Cookie", parts.joinToString("; "))
        }
    }

    private fun extractCookiesFromResponse(setCookies: List<String>, redirectUrl: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        setCookies.forEach { headerLine ->
            val firstPair = headerLine.substringBefore(';').trim()
            val eq = firstPair.indexOf('=')
            if (eq > 0) {
                result[firstPair.substring(0, eq).trim()] = firstPair.substring(eq + 1).trim()
            }
        }
        val query = redirectUrl.substringAfter('?', "")
        if (query.isNotBlank()) {
            query.split('&').forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val k = pair.substring(0, eq)
                    val v = pair.substring(eq + 1)
                    if (k !in result) result[k] = v
                }
            }
        }
        return result
    }

    private suspend fun getOrRefreshMixinKey(): String {
        val now = currentEpochSeconds()
        cachedMixinKey?.let { key ->
            if (now - cachedAtSeconds < WBI_CACHE_SECONDS) return key
        }
        return wbiMutex.withLock {
            val againNow = currentEpochSeconds()
            cachedMixinKey?.let { key ->
                if (againNow - cachedAtSeconds < WBI_CACHE_SECONDS) return@withLock key
            }
            val nav: BiliApiEnvelope<BiliNavData> = httpClient.get(NAV_URL) {
                applyGuestCookie()
            }.body()
            val wbiImg = nav.data?.wbiImg
                ?: error("Failed to fetch WBI keys from nav: code=${nav.code}, msg=${nav.message}")
            val imgKey = WbiSigner.extractKeyFromUrl(wbiImg.imgUrl)
            val subKey = WbiSigner.extractKeyFromUrl(wbiImg.subUrl)
            val mixinKey = WbiSigner.generateMixinKey(imgKey, subKey)
            cachedMixinKey = mixinKey
            cachedAtSeconds = againNow
            mixinKey
        }
    }

    private fun BiliDashAudioItem.toAudioStream(qualityTag: String?): BiliAudioStream? {
        val rawUrl = baseUrl.ifBlank { baseUrlSnake }
        val candidates = BiliStreamPolicy.prioritizeUrls(
            rawUrl,
            backupUrl.orEmpty() + backupUrlSnake.orEmpty(),
        )
        val primary = candidates.firstOrNull() ?: return null
        return BiliAudioStream(
            url = primary,
            backupUrls = candidates.drop(1),
            mimeType = mimeType.ifBlank { mimeTypeSnake },
            bitrateKbps = (bandwidth / 1000L).toInt().coerceAtLeast(1),
            qualityTag = qualityTag,
        )
    }

    internal companion object {
        const val NAV_URL = "https://api.bilibili.com/x/web-interface/nav"
        const val SPI_URL = "https://api.bilibili.com/x/frontend/finger/spi"
        const val QR_GENERATE_URL = "https://passport.bilibili.com/x/passport-login/web/qrcode/generate"
        const val QR_POLL_URL = "https://passport.bilibili.com/x/passport-login/web/qrcode/poll"
        const val FAV_CREATED_LIST_ALL = "https://api.bilibili.com/x/v3/fav/folder/created/list-all"
        const val FAV_RESOURCE_LIST = "https://api.bilibili.com/x/v3/fav/resource/list"
        const val VIEW_URL = "https://api.bilibili.com/x/web-interface/wbi/view"
        const val PLAY_URL = "https://api.bilibili.com/x/player/wbi/playurl"
        const val PLAYER_V2_URL = "https://api.bilibili.com/x/player/wbi/v2"
        const val SEARCH_TYPE_URL = "https://api.bilibili.com/x/web-interface/wbi/search/type"
        const val SPACE_ACC_INFO_URL = "https://api.bilibili.com/x/space/wbi/acc/info"
        const val SPACE_ARCHIVES_URL = "https://api.bilibili.com/x/space/wbi/arc/search"
        const val MUSIC_HOT_RANK_URL = "https://app.bilibili.com/x/v2/rank/region"
        const val HEARTBEAT_URL = "https://api.bilibili.com/x/click-interface/web/heartbeat"
        const val HISTORY_SHADOW_URL = "https://api.bilibili.com/x/v2/history/shadow"
        const val MUSIC_ZONE_TID = 3
        const val WBI_CACHE_SECONDS = 30 * 60L

        private val SEARCH_HIGHLIGHT_REGEX = Regex("""(?i)</?em\b[^>]*>""")

        fun stripSearchHighlight(raw: String): String = raw.replace(SEARCH_HIGHLIGHT_REGEX, "")

        fun normalizeCoverUrl(raw: String): String = when {
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("http://") -> "https://" + raw.removePrefix("http://")
            else -> raw
        }

        fun parseDurationSeconds(raw: String): Int {
            val parts = raw.trim().split(':').mapNotNull { it.toIntOrNull() }
            return when (parts.size) {
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                else -> parts.firstOrNull() ?: 0
            }
        }
    }
}

@Serializable
private data class BiliApiEnvelope<T>(
    val code: Int = -1,
    val message: String = "",
    val data: T? = null,
) {
    fun requireData(endpoint: String): T {
        if (code != 0 || data == null) {
            error("Bili $endpoint failed: code=$code, message=$message")
        }
        return data
    }
}

@Serializable
private data class BiliSpiData(
    @SerialName("b_3") val b3: String = "",
    @SerialName("b_4") val b4: String = "",
)

@Serializable
private data class BiliNavData(
    val isLogin: Boolean = false,
    val mid: Long = 0L,
    val uname: String = "",
    val face: String = "",
    @SerialName("wbi_img") val wbiImg: BiliWbiImg? = null,
)

@Serializable
private data class BiliQrGenerateData(
    @SerialName("qrcode_key") val qrcodeKey: String = "",
    val url: String = "",
)

@Serializable
private data class BiliQrPollData(
    val code: Int = -1,
    val message: String = "",
    val url: String = "",
)

@Serializable
private data class BiliFavFolderListData(
    val list: List<BiliFavFolderRaw> = emptyList(),
)

@Serializable
private data class BiliFavFolderRaw(
    val id: Long = 0L,
    val title: String = "",
    @SerialName("media_count") val mediaCount: Int = 0,
)

@Serializable
private data class BiliFavResourceListData(
    val medias: List<BiliFavMediaRaw> = emptyList(),
)

@Serializable
private data class BiliFavMediaRaw(
    val id: Long = 0L,
    val bvid: String = "",
    val title: String = "",
    val cover: String = "",
    val duration: Int = 0,
    val upper: BiliOwner = BiliOwner(),
)

@Serializable
private data class BiliWbiImg(
    @SerialName("img_url") val imgUrl: String = "",
    @SerialName("sub_url") val subUrl: String = "",
)

@Serializable
private data class BiliViewData(
    val aid: Long = 0L,
    val bvid: String = "",
    val title: String = "",
    val desc: String = "",
    val pic: String = "",
    val owner: BiliOwner = BiliOwner(),
    val pages: List<BiliPage> = emptyList(),
    @SerialName("ugc_season") val ugcSeason: BiliUgcSeason? = null,
)

@Serializable
private data class BiliUgcSeason(
    val title: String = "",
    val sections: List<BiliUgcSection>? = null,
)

@Serializable
private data class BiliUgcSection(
    val episodes: List<BiliUgcEpisode>? = null,
)

@Serializable
private data class BiliUgcEpisode(
    val aid: Long = 0L,
    val bvid: String = "",
    val cid: Long = 0L,
    val title: String = "",
    val arc: BiliUgcArc? = null,
)

@Serializable
private data class BiliUgcArc(
    val pic: String = "",
    val duration: Long = 0L,
)

@Serializable
private data class BiliOwner(
    val mid: Long = 0L,
    val name: String = "",
)

@Serializable
private data class BiliPage(
    val cid: Long = 0L,
    val page: Int = 1,
    val part: String = "",
    val duration: Long = 0L,
)

@Serializable
private data class BiliPlayUrlData(
    val dash: BiliDashData? = null,
    val durl: List<BiliDurlItem>? = null,
)

@Serializable
private data class BiliDurlItem(
    val url: String = "",
    @SerialName("backup_url") val backupUrl: List<String>? = null,
)

@Serializable
private data class BiliDashData(
    val audio: List<BiliDashAudioItem>? = null,
    val dolby: BiliDolbyData? = null,
    val flac: BiliFlacData? = null,
)

@Serializable
private data class BiliDolbyData(
    val audio: List<BiliDashAudioItem>? = null,
)

@Serializable
private data class BiliFlacData(
    val audio: BiliDashAudioItem? = null,
)

@Serializable
private data class BiliDashAudioItem(
    val id: Int = 0,
    val baseUrl: String = "",
    @SerialName("base_url") val baseUrlSnake: String = "",
    val backupUrl: List<String>? = null,
    @SerialName("backup_url") val backupUrlSnake: List<String>? = null,
    val bandwidth: Long = 0L,
    val mimeType: String = "",
    @SerialName("mime_type") val mimeTypeSnake: String = "",
)

@Serializable
private data class BiliSearchVideoData(
    val page: Int = 1,
    val pagesize: Int = 20,
    val numResults: Int = 0,
    val numPages: Int = 1,
    val result: List<BiliSearchVideoRawItem> = emptyList(),
)

@Serializable
private data class BiliSearchVideoRawItem(
    val type: String = "",
    val aid: Long = 0L,
    val bvid: String = "",
    val title: String = "",
    val author: String = "",
    val mid: Long = 0L,
    val pic: String = "",
    val duration: String = "",
    val play: Long? = null,
    val pubdate: Long? = null,
)

@Serializable
private data class BiliPlayerV2Data(
    val subtitle: BiliSubtitleContainer? = null,
)

@Serializable
private data class BiliSubtitleContainer(
    val subtitles: List<BiliSubtitleTrackMeta> = emptyList(),
)

@Serializable
private data class BiliSubtitleTrackMeta(
    val lan: String = "",
    @SerialName("lan_doc") val lanDoc: String = "",
    @SerialName("subtitle_url") val subtitleUrl: String = "",
)

@Serializable
private data class BiliRankRegionRaw(
    val param: String = "",
    val title: String = "",
    val cover: String = "",
    val duration: Int = 0,
    val name: String = "",
    val mid: Long = 0L,
    val play: Long? = null,
    @SerialName("pub_date") val pubDate: Long? = null,
)

@Serializable
private data class BiliSpaceAccInfoRaw(
    val mid: Long = 0L,
    val name: String = "",
    val face: String = "",
    val sign: String = "",
)

@Serializable
private data class BiliSpaceArchiveData(
    val list: BiliSpaceArchiveList? = null,
)

@Serializable
private data class BiliSpaceArchiveList(
    val vlist: List<BiliSpaceVideoRaw>? = null,
)

@Serializable
private data class BiliSpaceVideoRaw(
    val aid: Long = 0L,
    val bvid: String = "",
    val title: String = "",
    val author: String = "",
    val mid: Long = 0L,
    val pic: String = "",
    val length: String = "",
    val play: Long? = null,
    val created: Long? = null,
)
