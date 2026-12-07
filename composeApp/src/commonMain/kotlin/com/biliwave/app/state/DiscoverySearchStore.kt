package com.biliwave.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.biliwave.core.database.BiliWaveDao
import com.biliwave.core.model.BiliDirectTarget
import com.biliwave.core.model.BiliMediaCollection
import com.biliwave.core.model.BiliSearchVideoItem
import com.biliwave.core.model.BiliUploaderProfile
import com.biliwave.core.network.BiliApiClient
import com.biliwave.core.network.codec.BiliVideoIdCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * 发现页、搜索、分P/合集详情与 UP 主主页的状态管理。
 */
class DiscoverySearchStore(
    private val scope: CoroutineScope,
    private val apiClient: BiliApiClient,
    private val dao: BiliWaveDao,
) {
    // 发现页（音乐区热门榜）
    var discoverItems by mutableStateOf<List<BiliSearchVideoItem>>(emptyList())
    var isLoadingDiscover by mutableStateOf(false)
    var discoverError by mutableStateOf<String?>(null)

    // 搜索状态
    var searchQuery by mutableStateOf("")
    var onlyMusicZone by mutableStateOf(false)
    var isSearching by mutableStateOf(false)
    var searchResults by mutableStateOf<List<BiliSearchVideoItem>>(emptyList())
    var searchError by mutableStateOf<String?>(null)

    // 分P / 合集详情状态
    var activeDetailBvid by mutableStateOf<String?>(null)
    var selectedCollection by mutableStateOf<BiliMediaCollection?>(null)
    var activeDetailProgressMap by mutableStateOf<Map<Long, Long>>(emptyMap())
    var isLoadingDetail by mutableStateOf(false)
    var detailError by mutableStateOf<String?>(null)
    var reversePartsOrder by mutableStateOf(false)

    // UP主音频主页状态
    var activeUploaderMid by mutableStateOf<Long?>(null)
    var activeUploaderName by mutableStateOf("")
    var activeUploaderProfile by mutableStateOf<BiliUploaderProfile?>(null)
    var uploaderSortOrder by mutableStateOf("pubdate")
    var uploaderVideos by mutableStateOf<List<BiliSearchVideoItem>>(emptyList())
    var isLoadingUploader by mutableStateOf(false)
    var uploaderError by mutableStateOf<String?>(null)

    private var discoverJob: Job? = null
    private var searchJob: Job? = null
    private var detailLoadJob: Job? = null
    private var detailProgressJob: Job? = null
    private var uploaderLoadJob: Job? = null

    fun loadDiscoverFeed() {
        discoverJob?.cancel()
        discoverJob = scope.launch {
            isLoadingDiscover = true
            discoverError = null
            apiClient.getMusicHotRank()
                .onSuccess { discoverItems = it }
                .onFailure { err -> discoverError = err.message ?: "加载发现榜失败" }
            isLoadingDiscover = false
        }
    }

    fun submitSearch() {
        val raw = searchQuery.trim()
        if (raw.isEmpty()) return

        val shortUrlMatch = Regex("""https?://b23\.tv/[0-9A-Za-z]+""").find(raw)?.value
        if (shortUrlMatch != null) {
            searchJob?.cancel()
            searchJob = scope.launch {
                isSearching = true
                searchError = null
                apiClient.resolveShortUrl(shortUrlMatch)
                    .onSuccess { resolved ->
                        when (val target = BiliVideoIdCodec.parseDirectTarget(resolved)) {
                            is BiliDirectTarget.Bvid -> openCollectionDetail(target.bvid)
                            is BiliDirectTarget.Avid -> {
                                val bvid = BiliVideoIdCodec.aidToBvid(target.aid)
                                if (bvid.isNotBlank()) openCollectionDetail(bvid)
                            }
                            null -> searchError = "短链未解析到有效视频: $resolved"
                        }
                    }
                    .onFailure { err ->
                        searchError = "短链解析失败：${err.message ?: "网络异常"}"
                    }
                isSearching = false
            }
            return
        }

        when (val direct = BiliVideoIdCodec.parseDirectTarget(raw)) {
            is BiliDirectTarget.Bvid -> {
                openCollectionDetail(direct.bvid)
                return
            }
            is BiliDirectTarget.Avid -> {
                val bvid = BiliVideoIdCodec.aidToBvid(direct.aid)
                if (bvid.isNotBlank()) {
                    openCollectionDetail(bvid)
                    return
                }
            }
            null -> Unit
        }

        searchJob?.cancel()
        searchJob = scope.launch {
            isSearching = true
            searchError = null
            apiClient.searchVideos(keyword = raw, page = 1, onlyMusicZone = onlyMusicZone)
                .onSuccess { page -> searchResults = page.items }
                .onFailure { err -> searchError = err.message ?: "搜索失败" }
            isSearching = false
        }
    }

    fun openCollectionDetail(bvid: String) {
        activeDetailBvid = bvid
        activeDetailProgressMap = emptyMap()
        detailProgressJob?.cancel()
        detailProgressJob = scope.launch {
            dao.observeProgressForBvid(bvid).collectLatest { rows ->
                activeDetailProgressMap = rows.associate { it.cid to it.lastPositionMs }
            }
        }
        detailLoadJob?.cancel()
        detailLoadJob = scope.launch {
            isLoadingDetail = true
            detailError = null
            apiClient.getVideoCollection(bvid)
                .onSuccess { collection -> selectedCollection = collection }
                .onFailure { err -> detailError = err.message ?: "加载分P详情失败" }
            isLoadingDetail = false
        }
    }

    fun closeCollectionDetail() {
        activeDetailBvid = null
        detailError = null
        detailLoadJob?.cancel()
        detailProgressJob?.cancel()
        activeDetailProgressMap = emptyMap()
    }

    fun openUploaderSpace(mid: Long, name: String) {
        activeUploaderMid = mid
        activeUploaderName = name
        activeUploaderProfile = null
        uploaderSortOrder = "pubdate"
        uploaderVideos = emptyList()
        uploaderError = null
        uploaderLoadJob?.cancel()
        uploaderLoadJob = scope.launch {
            isLoadingUploader = true
            apiClient.getUploaderProfile(mid).onSuccess { activeUploaderProfile = it }
            apiClient.getUploaderVideos(mid, order = uploaderSortOrder)
                .onSuccess { uploaderVideos = it }
                .onFailure { err -> uploaderError = err.message ?: "加载 UP 主投稿失败" }
            isLoadingUploader = false
        }
    }

    fun switchUploaderSort(order: String) {
        val mid = activeUploaderMid ?: return
        if (uploaderSortOrder == order) return
        uploaderSortOrder = order
        uploaderLoadJob?.cancel()
        uploaderLoadJob = scope.launch {
            isLoadingUploader = true
            apiClient.getUploaderVideos(mid, order = order)
                .onSuccess { uploaderVideos = it }
                .onFailure { err -> uploaderError = err.message ?: "切换排序失败" }
            isLoadingUploader = false
        }
    }

    fun closeUploaderSpace() {
        activeUploaderMid = null
        uploaderError = null
        uploaderLoadJob?.cancel()
    }
}
