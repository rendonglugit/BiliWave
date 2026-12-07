package com.biliwave.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.biliwave.app.navigation.TopLevelDestination
import com.biliwave.core.database.AppSettingsEntity
import com.biliwave.core.database.BiliSessionEntity
import com.biliwave.core.database.BiliWaveDatabase
import com.biliwave.core.database.LocalPlaylistEntity
import com.biliwave.core.database.OfflineFileStore
import com.biliwave.core.database.OfflineTrackEntity
import com.biliwave.core.database.PlaybackProgressEntity
import com.biliwave.core.database.PlaylistTrackEntity
import com.biliwave.core.database.RecentPlayEntity
import com.biliwave.core.database.SavedQueueTrackEntity
import com.biliwave.core.database.buildBiliWaveDatabase
import com.biliwave.core.model.BiliAudioQuality
import com.biliwave.core.model.BiliAudioTrack
import com.biliwave.core.model.BiliDirectTarget
import com.biliwave.core.model.BiliFavFolder
import com.biliwave.core.model.BiliFavMediaItem
import com.biliwave.core.model.BiliMediaCollection
import com.biliwave.core.model.BiliQrSession
import com.biliwave.core.model.BiliQrStatus
import com.biliwave.core.model.BiliSearchVideoItem
import com.biliwave.core.model.BiliSkipSegment
import com.biliwave.core.model.BiliUploaderProfile
import com.biliwave.core.model.BiliUserSession
import com.biliwave.core.model.PlaybackState
import com.biliwave.core.model.RepeatMode
import com.biliwave.core.model.SleepTimerOption
import com.biliwave.core.model.TimedTextLine
import com.biliwave.core.model.TimedTextSourceType
import com.biliwave.core.network.BiliApiClient
import com.biliwave.core.network.KtorBiliApiClient
import com.biliwave.core.network.codec.BiliVideoIdCodec
import com.biliwave.core.network.download.KetchAudioDownloader
import com.biliwave.core.network.lyrics.LrcLibClient
import com.biliwave.core.network.platform.currentEpochSeconds
import com.biliwave.core.network.skip.BiliSponsorBlockClient
import com.biliwave.core.player.AudioPlayer
import com.biliwave.core.player.createPlatformAudioPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class BiliWaveAppState(
    private val scope: CoroutineScope,
    private val apiClient: BiliApiClient = KtorBiliApiClient(),
    private val audioPlayer: AudioPlayer = createPlatformAudioPlayer(),
    private val database: BiliWaveDatabase = buildBiliWaveDatabase(),
    private val ketchDownloader: KetchAudioDownloader = KetchAudioDownloader(),
    private val lrcLibClient: LrcLibClient = LrcLibClient(),
    private val sponsorBlockClient: BiliSponsorBlockClient = BiliSponsorBlockClient(),
) {
    private val dao = database.biliWaveDao()
    val playbackState: StateFlow<PlaybackState> = audioPlayer.state

    var selectedDestination by mutableStateOf(TopLevelDestination.SEARCH)
    var isFullPlayerVisible by mutableStateOf(false)
    var isQueuePanelVisible by mutableStateOf(false)
    var isLyricsViewVisible by mutableStateOf(false)
    var isDesktopSidePanelVisible by mutableStateOf(false)
    var isSleepTimerDialogVisible by mutableStateOf(false)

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

    private var detailProgressJob: Job? = null

    // 队列与音质偏好
    var queue by mutableStateOf<List<BiliAudioTrack>>(emptyList())
    var currentQueueIndex by mutableStateOf(-1)
    var shuffleEnabled by mutableStateOf(false)
    private val shuffleHistory = ArrayDeque<Int>()
    private var restoredQueuePositionMs: Long = 0L
    private var lastQueuePersistEpochSec: Long = 0L
    var preferredQuality by mutableStateOf(BiliAudioQuality.HIGH)
    var activeStreamNotice by mutableStateOf<String?>(null)

    // CC 字幕 / LRC 歌词状态
    var activeTextSource by mutableStateOf(TimedTextSourceType.CC_SUBTITLE)
    var ccSubtitleLines by mutableStateOf<List<TimedTextLine>>(emptyList())
    var lrcLyricLines by mutableStateOf<List<TimedTextLine>>(emptyList())
    var isLoadingTimedText by mutableStateOf(false)
    var timedTextNotice by mutableStateOf<String?>(null)

    // 睡眠定时状态
    var sleepTimerOption by mutableStateOf(SleepTimerOption.OFF)
    var sleepTimerRemainingMs by mutableStateOf<Long?>(null)
    private var sleepTimerJob: Job? = null

    // 偏好开关：SponsorBlock 自动跳过 & 播放历史同步回 B站
    var sponsorBlockEnabled by mutableStateOf(true)
    var syncHistoryToBili by mutableStateOf(false)
    var activeSkipSegments by mutableStateOf<List<BiliSkipSegment>>(emptyList())
    private var lastSkippedKey: String? = null

    // 账号与登录状态
    var userSession by mutableStateOf<BiliUserSession?>(null)
    var qrSession by mutableStateOf<BiliQrSession?>(null)
    var qrStatusMessage by mutableStateOf("")
    var isQrLoginDialogVisible by mutableStateOf(false)
    var isCookieDialogVisible by mutableStateOf(false)
    private var qrPollJob: Job? = null

    // 曲库：本地歌单 & B站收藏夹
    var localPlaylists by mutableStateOf<List<LocalPlaylistEntity>>(emptyList())
    var selectedPlaylistId by mutableStateOf<Long?>(null)
    var selectedPlaylistTracks by mutableStateOf<List<PlaylistTrackEntity>>(emptyList())
    var playlistPickerTracks by mutableStateOf<List<BiliAudioTrack>?>(null)

    var favFolders by mutableStateOf<List<BiliFavFolder>>(emptyList())
    var selectedFavFolder by mutableStateOf<BiliFavFolder?>(null)
    var favMedias by mutableStateOf<List<BiliFavMediaItem>>(emptyList())
    var isLoadingFavs by mutableStateOf(false)

    // 离线缓存与最近播放
    var offlineTracks by mutableStateOf<List<OfflineTrackEntity>>(emptyList())
    var downloadingCids by mutableStateOf<Set<Long>>(emptySet())
    var downloadProgressMap by mutableStateOf<Map<Long, Float>>(emptyMap())
    var recentPlays by mutableStateOf<List<RecentPlayEntity>>(emptyList())

    private var playlistTracksJob: Job? = null

    init {
        restoreSessionAndObservePlaylists()
        observeLongAudioProgress()
        observeTrackCompletion()
        loadDiscoverFeed()
    }

    private fun observeTrackCompletion() {
        scope.launch {
            audioPlayer.trackCompleted.collect {
                val current = playbackState.value.currentTrack ?: return@collect
                when (playbackState.value.repeatMode) {
                    RepeatMode.ONE -> playTrack(current.copy(lastPositionMs = 0L), queue)
                    RepeatMode.PAUSE_AFTER_CURRENT -> {
                        audioPlayer.pause()
                        audioPlayer.setRepeatMode(RepeatMode.OFF)
                        sleepTimerOption = SleepTimerOption.OFF
                    }
                    RepeatMode.ALL -> playNext()
                    RepeatMode.OFF -> {
                        if (shuffleEnabled && queue.size > 1) {
                            playNext()
                        } else if (currentQueueIndex in 0 until queue.lastIndex) {
                            playTrack(queue[currentQueueIndex + 1], queue)
                        }
                    }
                }
            }
        }
    }

    fun loadDiscoverFeed() {
        scope.launch {
            isLoadingDiscover = true
            discoverError = null
            apiClient.getMusicHotRank()
                .onSuccess { discoverItems = it }
                .onFailure { err -> discoverError = err.message ?: "加载发现榜失败" }
            isLoadingDiscover = false
        }
    }

    private fun restoreSessionAndObservePlaylists() {
        scope.launch {
            dao.getSettings()?.let { st ->
                preferredQuality = BiliAudioQuality.entries.firstOrNull { it.key == st.preferredQualityKey }
                    ?: BiliAudioQuality.HIGH
                sponsorBlockEnabled = st.sponsorBlockEnabled
                syncHistoryToBili = st.syncHistoryToBili
                shuffleEnabled = st.shuffleEnabled
                val savedRepeat = RepeatMode.entries.firstOrNull { it.name == st.repeatModeName }
                    ?.takeIf { it != RepeatMode.PAUSE_AFTER_CURRENT }
                    ?: RepeatMode.OFF
                audioPlayer.setRepeatMode(savedRepeat)
                restoredQueuePositionMs = st.lastQueuePositionMs.coerceAtLeast(0L)
                val savedQueue = dao.getSavedQueue().map { item ->
                    BiliAudioTrack(
                        bvid = item.bvid,
                        aid = item.aid,
                        cid = item.cid,
                        pageIndex = item.pageIndex,
                        title = item.title,
                        partTitle = item.partTitle,
                        uploaderName = item.uploaderName,
                        uploaderMid = item.uploaderMid,
                        coverUrl = item.coverUrl,
                        durationMs = item.durationMs,
                    )
                }
                if (savedQueue.isNotEmpty() && queue.isEmpty()) {
                    queue = savedQueue
                    currentQueueIndex = st.lastQueueIndex.coerceIn(0, savedQueue.lastIndex)
                    activeStreamNotice = "已恢复上次队列 · 点击继续播放"
                }
            }
            dao.getSession()?.let { saved ->
                val session = BiliUserSession(
                    sessData = saved.sessData,
                    biliJct = saved.biliJct,
                    dedeUserId = saved.dedeUserId,
                    mid = saved.mid,
                    uname = saved.uname,
                    faceUrl = saved.faceUrl,
                )
                userSession = session
                apiClient.updateUserSession(session)
                refreshFavFolders()
            }
        }
        scope.launch {
            dao.observePlaylists().collectLatest { list ->
                localPlaylists = list
            }
        }
        scope.launch {
            dao.observeOfflineTracks().collectLatest { list ->
                offlineTracks = list
            }
        }
        scope.launch {
            dao.observeRecentPlays().collectLatest { list ->
                recentPlays = list
            }
        }
    }

    private fun observeLongAudioProgress() {
        scope.launch {
            var lastSavedAtSec = 0L
            var lastHeartbeatAtSec = 0L
            playbackState.collect { st ->
                val track = st.currentTrack ?: return@collect
                if (!st.isPlaying) return@collect

                if (sponsorBlockEnabled && activeSkipSegments.isNotEmpty()) {
                    val hit = activeSkipSegments.firstOrNull { seg ->
                        st.positionMs in seg.startMs until (seg.endMs - 300L)
                    }
                    val hitKey = hit?.let { "${track.bvid}_${it.startMs}_${it.endMs}" }
                    if (hit != null && hitKey != lastSkippedKey) {
                        lastSkippedKey = hitKey
                        audioPlayer.seekTo(hit.endMs)
                        activeStreamNotice = "已跳过 ${hit.category} 片段"
                    }
                }

                val nowSec = currentEpochSeconds()
                if (nowSec - lastQueuePersistEpochSec >= 5L) {
                    lastQueuePersistEpochSec = nowSec
                    persistAppSettings()
                }
                if (track.isLongAudio && nowSec - lastSavedAtSec >= 5L) {
                    lastSavedAtSec = nowSec
                    dao.saveProgress(
                        PlaybackProgressEntity(
                            bvid = track.bvid,
                            cid = track.cid,
                            pageIndex = track.pageIndex,
                            lastPositionMs = st.positionMs,
                            durationMs = st.durationMs,
                            updatedAtMs = nowSec * 1000L,
                        )
                    )
                }

                if (syncHistoryToBili && userSession != null && nowSec - lastHeartbeatAtSec >= 15L) {
                    lastHeartbeatAtSec = nowSec
                    scope.launch {
                        apiClient.reportPlayHeartbeat(
                            aid = track.aid,
                            cid = track.cid,
                            playedSec = st.positionMs / 1000L,
                        )
                    }
                }
            }
        }
    }

    fun selectDestination(dest: TopLevelDestination) {
        selectedDestination = dest
        activeDetailBvid = null
        activeUploaderMid = null
    }

    fun submitSearch() {
        val raw = searchQuery.trim()
        if (raw.isEmpty()) return

        val shortUrlMatch = Regex("""https?://b23\.tv/[0-9A-Za-z]+""").find(raw)?.value
        if (shortUrlMatch != null) {
            scope.launch {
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

        scope.launch {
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
        scope.launch {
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
        scope.launch {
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
        scope.launch {
            isLoadingUploader = true
            apiClient.getUploaderVideos(mid, order = order)
                .onSuccess { uploaderVideos = it }
                .onFailure { err -> uploaderError = err.message ?: "切换排序失败" }
            isLoadingUploader = false
        }
    }

    fun updatePreferredQuality(quality: BiliAudioQuality) {
        preferredQuality = quality
        persistAppSettings()
    }

    fun updateSponsorBlockEnabled(enabled: Boolean) {
        sponsorBlockEnabled = enabled
        persistAppSettings()
    }

    fun updateSyncHistoryToBili(enabled: Boolean) {
        syncHistoryToBili = enabled
        persistAppSettings()
    }

    private fun persistAppSettings() {
        val currentPos = if (playbackState.value.currentTrack != null) {
            playbackState.value.positionMs
        } else {
            restoredQueuePositionMs
        }
        val repeatName = playbackState.value.repeatMode
            .takeIf { it != RepeatMode.PAUSE_AFTER_CURRENT }
            ?.name ?: RepeatMode.OFF.name
        scope.launch {
            dao.saveSettings(
                AppSettingsEntity(
                    preferredQualityKey = preferredQuality.key,
                    sponsorBlockEnabled = sponsorBlockEnabled,
                    syncHistoryToBili = syncHistoryToBili,
                    shuffleEnabled = shuffleEnabled,
                    repeatModeName = repeatName,
                    lastQueueIndex = currentQueueIndex,
                    lastQueuePositionMs = currentPos,
                )
            )
        }
    }

    private fun persistQueue(targetQueue: List<BiliAudioTrack>) {
        scope.launch {
            val entities = targetQueue.mapIndexed { idx, item ->
                SavedQueueTrackEntity(
                    positionIndex = idx,
                    bvid = item.bvid,
                    aid = item.aid,
                    cid = item.cid,
                    pageIndex = item.pageIndex,
                    title = item.title,
                    partTitle = item.partTitle,
                    uploaderName = item.uploaderName,
                    uploaderMid = item.uploaderMid,
                    coverUrl = item.coverUrl,
                    durationMs = item.durationMs,
                )
            }
            dao.replaceSavedQueue(entities)
        }
    }

    fun closeUploaderSpace() {
        activeUploaderMid = null
        uploaderError = null
    }

    fun playTrack(track: BiliAudioTrack, newQueue: List<BiliAudioTrack> = listOf(track)) {
        val queueChanged = newQueue != queue
        queue = newQueue
        currentQueueIndex = newQueue.indexOfFirst { it.cid == track.cid && it.bvid == track.bvid }
            .takeIf { it >= 0 } ?: 0
        restoredQueuePositionMs = 0L
        if (queueChanged) {
            shuffleHistory.clear()
            persistQueue(newQueue)
        }
        persistAppSettings()

        scope.launch {
            dao.upsertRecentPlay(
                RecentPlayEntity(
                    bvid = track.bvid,
                    aid = track.aid,
                    cid = track.cid,
                    pageIndex = track.pageIndex,
                    title = track.title,
                    partTitle = track.partTitle,
                    uploaderName = track.uploaderName,
                    uploaderMid = track.uploaderMid,
                    coverUrl = track.coverUrl,
                    durationMs = track.durationMs,
                    playedAtMs = currentEpochSeconds() * 1000L,
                )
            )
            val savedProgress = if (track.isLongAudio && track.lastPositionMs == 0L) {
                dao.getProgress(track.bvid, track.cid)?.lastPositionMs ?: 0L
            } else {
                track.lastPositionMs
            }

            val offline = dao.getOfflineTrack(track.bvid, track.cid)
            if (offline != null && OfflineFileStore.exists(offline.localFilePath)) {
                activeStreamNotice = "离线播放 · ${offline.bitrateKbps}K"
                audioPlayer.play(
                    track = track,
                    stream = com.biliwave.core.model.BiliAudioStream(
                        url = offline.localFilePath,
                        mimeType = offline.mimeType,
                        bitrateKbps = offline.bitrateKbps,
                    ),
                    startPositionMs = savedProgress,
                )
                return@launch
            }

            activeStreamNotice = "正在解析纯音频流..."
            apiClient.resolveAudioStreams(track.bvid, track.cid, preferredQuality)
                .onSuccess { streams ->
                    val chosen = streams.firstOrNull()
                    if (chosen != null) {
                        activeStreamNotice = "${chosen.bitrateKbps}K · ${chosen.mimeType.substringBefore(';')}"
                        audioPlayer.play(track, chosen, savedProgress)
                    } else {
                        activeStreamNotice = "未找到可用纯音频流"
                    }
                }
                .onFailure { err ->
                    activeStreamNotice = "取流失败：${err.message ?: "未知错误"}"
                }
        }
        loadSubtitlesForTrack(track)
        loadSponsorBlockSegments(track.bvid)
    }

    private fun loadSponsorBlockSegments(bvid: String) {
        activeSkipSegments = emptyList()
        lastSkippedKey = null
        if (!sponsorBlockEnabled) return
        scope.launch {
            sponsorBlockClient.fetchSkipSegments(bvid)
                .onSuccess { activeSkipSegments = it }
        }
    }

    private fun loadSubtitlesForTrack(track: BiliAudioTrack) {
        scope.launch {
            isLoadingTimedText = true
            timedTextNotice = null
            ccSubtitleLines = emptyList()
            lrcLyricLines = emptyList()
            apiClient.getCcSubtitles(track.bvid, track.cid)
                .onSuccess { lines ->
                    ccSubtitleLines = lines
                    if (lines.isEmpty()) {
                        timedTextNotice = "当前视频暂无 CC 字幕（未登录或 UP 主未上传）"
                    }
                }
                .onFailure { timedTextNotice = "CC 字幕加载失败" }

            val queryTitle = track.partTitle ?: track.title
            lrcLibClient.searchSyncedLyrics(
                rawTitle = queryTitle,
                durationSec = (track.durationMs / 1000L).toInt().takeIf { it > 0 },
            ).onSuccess { lrc ->
                lrcLyricLines = lrc
            }
            isLoadingTimedText = false
        }
    }

    fun togglePlayPause() {
        if (playbackState.value.currentTrack == null && queue.isNotEmpty()) {
            val idx = currentQueueIndex.coerceIn(0, queue.lastIndex)
            playTrack(queue[idx].copy(lastPositionMs = restoredQueuePositionMs), queue)
            return
        }
        if (playbackState.value.isPlaying) audioPlayer.pause() else audioPlayer.resume()
    }

    fun seekTo(positionMs: Long) {
        audioPlayer.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun seekBy(deltaMs: Long) {
        val current = playbackState.value.positionMs
        val duration = playbackState.value.durationMs
        audioPlayer.seekTo((current + deltaMs).coerceIn(0L, duration.coerceAtLeast(0L)))
    }

    fun playNext() {
        if (queue.isEmpty()) return
        val nextIndex = if (shuffleEnabled && queue.size > 1) {
            if (currentQueueIndex in queue.indices) {
                shuffleHistory.addLast(currentQueueIndex)
                if (shuffleHistory.size > 50) shuffleHistory.removeFirst()
            }
            var candidate = Random.nextInt(queue.size)
            if (candidate == currentQueueIndex) {
                candidate = (currentQueueIndex + 1 + Random.nextInt(queue.size - 1)) % queue.size
            }
            candidate
        } else {
            (currentQueueIndex + 1).let { if (it >= queue.size) 0 else it }
        }
        playTrack(queue[nextIndex], queue)
    }

    fun playPrevious() {
        if (queue.isEmpty()) return
        val prevIndex = if (shuffleEnabled && shuffleHistory.isNotEmpty()) {
            shuffleHistory.removeLast().coerceIn(0, queue.lastIndex)
        } else {
            (currentQueueIndex - 1).let { if (it < 0) queue.lastIndex else it }
        }
        playTrack(queue[prevIndex], queue)
    }

    fun toggleShuffle() {
        shuffleEnabled = !shuffleEnabled
        if (!shuffleEnabled) shuffleHistory.clear()
        persistAppSettings()
    }

    fun setPlaybackSpeed(speed: Float) = audioPlayer.setPlaybackSpeed(speed)

    fun setVolume(volume: Float) = audioPlayer.setVolume(volume)

    fun cycleRepeatMode() {
        val modes = RepeatMode.entries
        val current = playbackState.value.repeatMode
        audioPlayer.setRepeatMode(modes[(modes.indexOf(current) + 1) % modes.size])
        persistAppSettings()
    }

    fun selectSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerOption = option

        when (option) {
            SleepTimerOption.OFF -> {
                sleepTimerRemainingMs = null
                if (playbackState.value.repeatMode == RepeatMode.PAUSE_AFTER_CURRENT) {
                    audioPlayer.setRepeatMode(RepeatMode.OFF)
                }
            }
            SleepTimerOption.AFTER_CURRENT -> {
                sleepTimerRemainingMs = null
                audioPlayer.setRepeatMode(RepeatMode.PAUSE_AFTER_CURRENT)
            }
            else -> {
                val totalMs = option.durationMs ?: return
                startSleepCountdownMs(totalMs)
            }
        }
        isSleepTimerDialogVisible = false
    }

    fun setCustomSleepTimerMinutes(minutes: Int) {
        if (minutes <= 0) return
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerOption = SleepTimerOption.MINUTES_15 // mark active
        startSleepCountdownMs(minutes * 60_000L)
        isSleepTimerDialogVisible = false
    }

    private fun startSleepCountdownMs(totalMs: Long) {
        sleepTimerRemainingMs = totalMs
        sleepTimerJob = scope.launch {
            var remaining = totalMs
            while (remaining > 0L) {
                delay(1000L)
                remaining = (remaining - 1000L).coerceAtLeast(0L)
                sleepTimerRemainingMs = remaining
            }
            audioPlayer.pause()
            sleepTimerOption = SleepTimerOption.OFF
            sleepTimerRemainingMs = null
        }
    }

    // 账号登录与登出
    fun startQrLogin() {
        isQrLoginDialogVisible = true
        qrSession = null
        qrStatusMessage = "正在生成二维码..."
        qrPollJob?.cancel()
        qrPollJob = scope.launch {
            apiClient.generateQrSession()
                .onSuccess { session ->
                    qrSession = session
                    qrStatusMessage = "请使用 B站手机客户端扫描下方链接/二维码"
                    while (isActive && isQrLoginDialogVisible) {
                        delay(2000L)
                        val poll = apiClient.pollQrSession(session.qrcodeKey).getOrNull() ?: continue
                        qrStatusMessage = poll.message
                        if (poll.status == BiliQrStatus.SUCCESS && poll.session != null) {
                            persistUserSession(poll.session!!)
                            isQrLoginDialogVisible = false
                            break
                        } else if (poll.status == BiliQrStatus.EXPIRED) {
                            break
                        }
                    }
                }
                .onFailure { err ->
                    qrStatusMessage = "生成二维码失败：${err.message}"
                }
        }
    }

    fun cancelQrLogin() {
        qrPollJob?.cancel()
        qrPollJob = null
        isQrLoginDialogVisible = false
    }

    fun importRawCookie(rawCookie: String) {
        val map = rawCookie.split(';').mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq > 0) part.substring(0, eq).trim() to part.substring(eq + 1).trim() else null
        }.toMap()
        val sessData = map["SESSDATA"] ?: rawCookie.trim()
        if (sessData.isBlank()) return

        val candidate = BiliUserSession(
            sessData = sessData,
            biliJct = map["bili_jct"].orEmpty(),
            dedeUserId = map["DedeUserID"].orEmpty(),
            mid = map["DedeUserID"]?.toLongOrNull() ?: 0L,
        )
        scope.launch {
            apiClient.updateUserSession(candidate)
            val verified = apiClient.fetchCurrentUser().getOrNull() ?: candidate
            persistUserSession(verified)
            isCookieDialogVisible = false
        }
    }

    private suspend fun persistUserSession(session: BiliUserSession) {
        userSession = session
        apiClient.updateUserSession(session)
        dao.saveSession(
            BiliSessionEntity(
                sessData = session.sessData,
                biliJct = session.biliJct,
                dedeUserId = session.dedeUserId,
                mid = session.mid,
                uname = session.uname,
                faceUrl = session.faceUrl,
                updatedAtMs = currentEpochSeconds() * 1000L,
            )
        )
        refreshFavFolders()
    }

    fun logout() {
        scope.launch {
            dao.clearSession()
            userSession = null
            favFolders = emptyList()
            selectedFavFolder = null
            favMedias = emptyList()
            apiClient.updateUserSession(null)
        }
    }

    // 曲库：本地歌单与 B站收藏夹
    fun createLocalPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            dao.upsertPlaylist(
                LocalPlaylistEntity(
                    name = trimmed,
                    createdAtMs = currentEpochSeconds() * 1000L,
                )
            )
        }
    }

    fun deleteLocalPlaylist(playlistId: Long) {
        scope.launch {
            dao.deletePlaylist(playlistId)
            if (selectedPlaylistId == playlistId) {
                selectedPlaylistId = null
                selectedPlaylistTracks = emptyList()
            }
        }
    }

    fun renameLocalPlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            dao.renamePlaylist(playlistId, trimmed)
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, bvid: String, cid: Long) {
        scope.launch {
            dao.removePlaylistTrack(playlistId, bvid, cid)
        }
    }

    fun clearRecentPlays() {
        scope.launch {
            dao.clearRecentPlays()
        }
    }

    fun openLocalPlaylist(playlistId: Long) {
        selectedPlaylistId = playlistId
        playlistTracksJob?.cancel()
        playlistTracksJob = scope.launch {
            dao.observePlaylistTracks(playlistId).collectLatest { tracks ->
                selectedPlaylistTracks = tracks
            }
        }
    }

    fun closeLocalPlaylist() {
        selectedPlaylistId = null
        playlistTracksJob?.cancel()
        selectedPlaylistTracks = emptyList()
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<BiliAudioTrack>) {
        scope.launch {
            val now = currentEpochSeconds() * 1000L
            tracks.forEachIndexed { idx, track ->
                dao.upsertPlaylistTrack(
                    PlaylistTrackEntity(
                        playlistId = playlistId,
                        bvid = track.bvid,
                        aid = track.aid,
                        cid = track.cid,
                        pageIndex = track.pageIndex,
                        title = track.title,
                        partTitle = track.partTitle,
                        uploaderName = track.uploaderName,
                        uploaderMid = track.uploaderMid,
                        coverUrl = track.coverUrl,
                        durationMs = track.durationMs,
                        addedAtMs = now + idx,
                    )
                )
            }
            playlistPickerTracks = null
        }
    }

    fun refreshFavFolders() {
        val mid = userSession?.mid ?: return
        if (mid <= 0L) return
        scope.launch {
            isLoadingFavs = true
            apiClient.getCreatedFavFolders(mid)
                .onSuccess { favFolders = it }
            isLoadingFavs = false
        }
    }

    fun openFavFolder(folder: BiliFavFolder) {
        selectedFavFolder = folder
        scope.launch {
            isLoadingFavs = true
            apiClient.getFavFolderMedias(folder.mediaId)
                .onSuccess { favMedias = it }
            isLoadingFavs = false
        }
    }

    fun closeFavFolder() {
        selectedFavFolder = null
        favMedias = emptyList()
    }

    fun exportFavFolderToLocalPlaylist(folder: BiliFavFolder, items: List<BiliFavMediaItem>) {
        if (items.isEmpty()) return
        scope.launch {
            val now = currentEpochSeconds() * 1000L
            val playlistId = dao.upsertPlaylist(
                LocalPlaylistEntity(
                    name = folder.title,
                    coverUrl = items.firstOrNull()?.coverUrl,
                    createdAtMs = now,
                )
            )
            items.forEachIndexed { idx, item ->
                val cid = apiClient.getVideoCollection(item.bvid).getOrNull()?.parts?.firstOrNull()?.cid
                if (cid != null && cid > 0L) {
                    dao.upsertPlaylistTrack(
                        PlaylistTrackEntity(
                            playlistId = playlistId,
                            bvid = item.bvid,
                            aid = item.aid,
                            cid = cid,
                            pageIndex = 1,
                            title = item.title,
                            partTitle = null,
                            uploaderName = item.uploaderName,
                            uploaderMid = item.uploaderMid,
                            coverUrl = item.coverUrl,
                            durationMs = item.durationSec * 1000L,
                            addedAtMs = now + idx,
                        )
                    )
                }
            }
            activeStreamNotice = "已转存「${folder.title}」到本地歌单"
        }
    }

    fun downloadTracksOffline(tracks: List<BiliAudioTrack>) {
        tracks.forEach { track ->
            if (downloadingCids.contains(track.cid)) return@forEach
            scope.launch {
                downloadingCids = downloadingCids + track.cid
                runCatching {
                    val streams = apiClient.resolveAudioStreams(track.bvid, track.cid, preferredQuality).getOrThrow()
                    val stream = streams.firstOrNull() ?: error("无可用音频流")
                    val ext = if (stream.mimeType.contains("flac", ignoreCase = true)) "flac" else "m4s"
                    val fileName = "${track.bvid}_${track.cid}.$ext"
                    val targetPath = OfflineFileStore.resolveOfflinePath(fileName)
                    val extraHeaders = userSession?.let { session ->
                        val cookie = buildList {
                            if (session.sessData.isNotBlank()) add("SESSDATA=${session.sessData}")
                            if (session.biliJct.isNotBlank()) add("bili_jct=${session.biliJct}")
                            if (session.dedeUserId.isNotBlank()) add("DedeUserID=${session.dedeUserId}")
                        }.joinToString("; ")
                        if (cookie.isNotBlank()) mapOf("Cookie" to cookie) else emptyMap()
                    } ?: emptyMap()
                    val localPath = ketchDownloader.downloadToPath(
                        url = stream.url,
                        targetPath = targetPath,
                        extraHeaders = extraHeaders,
                        onProgress = { pct ->
                            downloadProgressMap = downloadProgressMap + (track.cid to pct)
                        },
                    ).getOrThrow()
                    val sizeBytes = OfflineFileStore.fileSize(localPath)
                    dao.upsertOfflineTrack(
                        OfflineTrackEntity(
                            bvid = track.bvid,
                            aid = track.aid,
                            cid = track.cid,
                            pageIndex = track.pageIndex,
                            title = track.title,
                            partTitle = track.partTitle,
                            uploaderName = track.uploaderName,
                            uploaderMid = track.uploaderMid,
                            coverUrl = track.coverUrl,
                            durationMs = track.durationMs,
                            localFilePath = localPath,
                            mimeType = stream.mimeType,
                            bitrateKbps = stream.bitrateKbps,
                            fileSizeBytes = sizeBytes,
                            downloadedAtMs = currentEpochSeconds() * 1000L,
                        )
                    )
                }
                downloadingCids = downloadingCids - track.cid
                downloadProgressMap = downloadProgressMap - track.cid
            }
        }
    }

    fun deleteOfflineTrack(entity: OfflineTrackEntity) {
        scope.launch {
            OfflineFileStore.delete(entity.localFilePath)
            dao.deleteOfflineTrack(entity.bvid, entity.cid)
        }
    }
}
