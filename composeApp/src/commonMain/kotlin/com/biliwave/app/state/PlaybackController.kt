package com.biliwave.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.biliwave.core.database.AppSettingsEntity
import com.biliwave.core.database.BiliWaveDao
import com.biliwave.core.database.OfflineFileStore
import com.biliwave.core.database.PlaybackProgressEntity
import com.biliwave.core.database.RecentPlayEntity
import com.biliwave.core.database.SavedQueueTrackEntity
import com.biliwave.core.model.BiliAudioQuality
import com.biliwave.core.model.BiliAudioStream
import com.biliwave.core.model.BiliAudioTrack
import com.biliwave.core.model.BiliSkipSegment
import com.biliwave.core.model.BiliUserSession
import com.biliwave.core.model.PlaybackState
import com.biliwave.core.model.RepeatMode
import com.biliwave.core.model.SleepTimerOption
import com.biliwave.core.model.TimedTextLine
import com.biliwave.core.model.TimedTextSourceType
import com.biliwave.core.network.BiliApiClient
import com.biliwave.core.network.lyrics.LrcLibClient
import com.biliwave.core.network.platform.currentEpochSeconds
import com.biliwave.core.network.skip.BiliSponsorBlockClient
import com.biliwave.core.player.AudioPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

/**
 * 播放内核与队列调度控制器：负责切歌、队列持久化、断点续播、睡眠定时、歌词字幕与 SponsorBlock。
 * 每次切歌会自动取消上一首尚未完成的取流/字幕/跳过片段请求，避免快速切歌导致的竞态覆盖。
 */
class PlaybackController(
    private val scope: CoroutineScope,
    private val apiClient: BiliApiClient,
    private val audioPlayer: AudioPlayer,
    private val dao: BiliWaveDao,
    private val lrcLibClient: LrcLibClient,
    private val sponsorBlockClient: BiliSponsorBlockClient,
    private val getUserSession: () -> BiliUserSession?,
) {
    val playbackState: StateFlow<PlaybackState> = audioPlayer.state
    val positionMs: StateFlow<Long> = audioPlayer.state
        .map { it.positionMs }
        .stateIn(scope, SharingStarted.Eagerly, audioPlayer.state.value.positionMs)
    val uiPlaybackState: StateFlow<PlaybackState> = audioPlayer.state
        .map { it.copy(positionMs = 0L) }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, audioPlayer.state.value.copy(positionMs = 0L))

    var queue by mutableStateOf<List<BiliAudioTrack>>(emptyList())
    var currentQueueIndex by mutableStateOf(-1)
    var shuffleEnabled by mutableStateOf(false)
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
    var isSleepTimerDialogVisible by mutableStateOf(false)

    // 偏好开关：SponsorBlock 自动跳过 & 播放历史同步回 B站
    var sponsorBlockEnabled by mutableStateOf(true)
    var syncHistoryToBili by mutableStateOf(false)
    var activeSkipSegments by mutableStateOf<List<BiliSkipSegment>>(emptyList())

    private data class PrefetchedStream(
        val bvid: String,
        val cid: Long,
        val quality: BiliAudioQuality,
        val streams: List<BiliAudioStream>,
        val fetchedAtSec: Long,
    )

    private val shuffleHistory = ArrayDeque<Int>()
    private var restoredQueuePositionMs: Long = 0L
    private var lastQueuePersistEpochSec: Long = 0L
    private var lastPersistedSettingsPosMs: Long = -1L
    private var wasPlaying: Boolean = false
    private var lastSkippedKey: String? = null
    private var prefetchedStream: PrefetchedStream? = null
    private var lastPrefetchAttemptKey: String? = null

    private var playJob: Job? = null
    private var prefetchJob: Job? = null
    private var timedTextJob: Job? = null
    private var sponsorBlockJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var persistSettingsJob: Job? = null
    private var persistQueueJob: Job? = null

    fun start() {
        observeLongAudioProgress()
        observeTrackCompletion()
    }

    suspend fun restoreSettingsAndQueue() {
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

    private fun observeLongAudioProgress() {
        scope.launch {
            var lastSavedAtSec = 0L
            var lastHeartbeatAtSec = 0L
            playbackState.collect { st ->
                val track = st.currentTrack
                if (track == null) {
                    wasPlaying = false
                    return@collect
                }

                // 暂停瞬间落盘一次设置与长音频断点，避免频繁定时写库
                if (wasPlaying && !st.isPlaying) {
                    wasPlaying = false
                    persistAppSettings()
                    if (track.isLongAudio) {
                        val nowSec = currentEpochSeconds()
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
                    return@collect
                }
                if (!st.isPlaying) return@collect
                wasPlaying = true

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

                // 临近曲尾 20 秒内预解析下一首音频流（仅存内存，不落盘）
                if (st.durationMs > 0L && (st.durationMs - st.positionMs) in 1L..20_000L) {
                    maybePrefetchNextTrack(st.repeatMode)
                }

                val nowSec = currentEpochSeconds()
                if (nowSec - lastQueuePersistEpochSec >= 30L &&
                    abs(st.positionMs - lastPersistedSettingsPosMs) >= 5_000L
                ) {
                    lastQueuePersistEpochSec = nowSec
                    persistAppSettings()
                }
                if (track.isLongAudio && nowSec - lastSavedAtSec >= 10L) {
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

                if (syncHistoryToBili && getUserSession() != null && nowSec - lastHeartbeatAtSec >= 15L) {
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

    private fun maybePrefetchNextTrack(repeatMode: RepeatMode) {
        if (queue.isEmpty() || shuffleEnabled || repeatMode == RepeatMode.PAUSE_AFTER_CURRENT) return
        val nextTrack = when (repeatMode) {
            RepeatMode.ONE -> return
            RepeatMode.ALL -> queue[(currentQueueIndex + 1).let { if (it >= queue.size) 0 else it }]
            RepeatMode.OFF -> if (currentQueueIndex in 0 until queue.lastIndex) queue[currentQueueIndex + 1] else return
            RepeatMode.PAUSE_AFTER_CURRENT -> return
        }
        val key = "${nextTrack.bvid}_${nextTrack.cid}_${preferredQuality.key}"
        if (lastPrefetchAttemptKey == key) return
        val cached = prefetchedStream
        val nowSec = currentEpochSeconds()
        if (cached != null && cached.bvid == nextTrack.bvid && cached.cid == nextTrack.cid &&
            cached.quality == preferredQuality && (nowSec - cached.fetchedAtSec) < 600L
        ) {
            return
        }
        lastPrefetchAttemptKey = key
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            if (dao.getOfflineTrack(nextTrack.bvid, nextTrack.cid) != null) return@launch
            apiClient.resolveAudioStreams(nextTrack.bvid, nextTrack.cid, preferredQuality)
                .onSuccess { streams ->
                    if (streams.isNotEmpty()) {
                        prefetchedStream = PrefetchedStream(
                            bvid = nextTrack.bvid,
                            cid = nextTrack.cid,
                            quality = preferredQuality,
                            streams = streams,
                            fetchedAtSec = currentEpochSeconds(),
                        )
                    }
                }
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
        lastPersistedSettingsPosMs = currentPos
        val repeatName = playbackState.value.repeatMode
            .takeIf { it != RepeatMode.PAUSE_AFTER_CURRENT }
            ?.name ?: RepeatMode.OFF.name
        persistSettingsJob?.cancel()
        persistSettingsJob = scope.launch {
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
        persistQueueJob?.cancel()
        persistQueueJob = scope.launch {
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

    fun playTrack(track: BiliAudioTrack, newQueue: List<BiliAudioTrack> = listOf(track)) {
        val queueChanged = newQueue != queue
        queue = newQueue
        currentQueueIndex = newQueue.indexOfFirst { it.cid == track.cid && it.bvid == track.bvid }
            .takeIf { it >= 0 } ?: 0
        restoredQueuePositionMs = 0L
        lastPrefetchAttemptKey = null
        prefetchJob?.cancel()
        if (queueChanged) {
            shuffleHistory.clear()
            persistQueue(newQueue)
        }
        persistAppSettings()

        playJob?.cancel()
        playJob = scope.launch {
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
                    stream = BiliAudioStream(
                        url = offline.localFilePath,
                        mimeType = offline.mimeType,
                        bitrateKbps = offline.bitrateKbps,
                    ),
                    startPositionMs = savedProgress,
                )
                return@launch
            }

            val nowSec = currentEpochSeconds()
            val cached = prefetchedStream?.takeIf {
                it.bvid == track.bvid &&
                    it.cid == track.cid &&
                    it.quality == preferredQuality &&
                    (nowSec - it.fetchedAtSec) < 600L
            }
            if (cached != null) {
                prefetchedStream = null
                val chosen = cached.streams.firstOrNull()
                if (chosen != null) {
                    activeStreamNotice = "${chosen.bitrateKbps}K · ${chosen.mimeType.substringBefore(';')}"
                    audioPlayer.play(track, chosen, savedProgress)
                    return@launch
                }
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
        sponsorBlockJob?.cancel()
        activeSkipSegments = emptyList()
        lastSkippedKey = null
        if (!sponsorBlockEnabled) return
        sponsorBlockJob = scope.launch {
            sponsorBlockClient.fetchSkipSegments(bvid)
                .onSuccess { activeSkipSegments = it }
        }
    }

    private fun loadSubtitlesForTrack(track: BiliAudioTrack) {
        timedTextJob?.cancel()
        timedTextJob = scope.launch {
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
        sleepTimerOption = SleepTimerOption.CUSTOM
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
}
