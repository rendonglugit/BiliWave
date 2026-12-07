package com.biliwave.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.biliwave.app.navigation.TopLevelDestination
import com.biliwave.core.database.BiliWaveDatabase
import com.biliwave.core.database.LocalPlaylistEntity
import com.biliwave.core.database.OfflineTrackEntity
import com.biliwave.core.database.PlaylistTrackEntity
import com.biliwave.core.database.RecentPlayEntity
import com.biliwave.core.database.buildBiliWaveDatabase
import com.biliwave.core.model.BiliAudioQuality
import com.biliwave.core.model.BiliAudioTrack
import com.biliwave.core.model.BiliFavFolder
import com.biliwave.core.model.BiliFavMediaItem
import com.biliwave.core.model.BiliMediaCollection
import com.biliwave.core.model.BiliQrSession
import com.biliwave.core.model.BiliSearchVideoItem
import com.biliwave.core.model.BiliSkipSegment
import com.biliwave.core.model.BiliUploaderProfile
import com.biliwave.core.model.BiliUserSession
import com.biliwave.core.model.PlaybackState
import com.biliwave.core.model.SleepTimerOption
import com.biliwave.core.model.TimedTextLine
import com.biliwave.core.model.TimedTextSourceType
import com.biliwave.core.network.BiliApiClient
import com.biliwave.core.network.KtorBiliApiClient
import com.biliwave.core.network.createBiliHttpClient
import com.biliwave.core.network.download.KetchAudioDownloader
import com.biliwave.core.network.lyrics.LrcLibClient
import com.biliwave.core.network.skip.BiliSponsorBlockClient
import com.biliwave.core.player.AudioPlayer
import com.biliwave.core.player.createPlatformAudioPlayer
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 应用顶层状态协调器（Facade）：
 * 将网络、播放、发现搜索、曲库与认证职责分别委托给独立的领域 Store/Controller，
 * 保持对现有 UI 层的零破坏兼容，并支持统一释放资源。
 */
class BiliWaveAppState(
    private val scope: CoroutineScope,
    val container: AppContainer,
) {
    constructor(
        scope: CoroutineScope,
        apiClient: BiliApiClient? = null,
        audioPlayer: AudioPlayer = createPlatformAudioPlayer(),
        database: BiliWaveDatabase = buildBiliWaveDatabase(),
        ketchDownloader: KetchAudioDownloader? = null,
        lrcLibClient: LrcLibClient? = null,
        sponsorBlockClient: BiliSponsorBlockClient? = null,
    ) : this(
        scope = scope,
        container = createBiliHttpClient().let { sharedClient ->
            AppContainer(
                httpClient = sharedClient,
                apiClient = apiClient ?: KtorBiliApiClient(httpClient = sharedClient),
                audioPlayer = audioPlayer,
                database = database,
                ketchDownloader = ketchDownloader ?: KetchAudioDownloader(httpClient = sharedClient),
                lrcLibClient = lrcLibClient ?: LrcLibClient(httpClient = sharedClient),
                sponsorBlockClient = sponsorBlockClient ?: BiliSponsorBlockClient(httpClient = sharedClient),
            )
        },
    )

    val httpClient: HttpClient get() = container.httpClient

    val discoveryStore = DiscoverySearchStore(
        scope = scope,
        apiClient = container.apiClient,
        dao = container.dao,
    )

    lateinit var libraryStore: LibraryStore
        private set

    lateinit var authStore: AuthStore
        private set

    val playbackController = PlaybackController(
        scope = scope,
        apiClient = container.apiClient,
        audioPlayer = container.audioPlayer,
        dao = container.dao,
        lrcLibClient = container.lrcLibClient,
        sponsorBlockClient = container.sponsorBlockClient,
        getUserSession = { authStore.userSession },
    )

    init {
        libraryStore = LibraryStore(
            scope = scope,
            apiClient = container.apiClient,
            dao = container.dao,
            ketchDownloader = container.ketchDownloader,
            getPreferredQuality = { playbackController.preferredQuality },
            getUserSession = { authStore.userSession },
            onNotice = { notice -> playbackController.activeStreamNotice = notice },
        )
        authStore = AuthStore(
            scope = scope,
            apiClient = container.apiClient,
            dao = container.dao,
            onSessionRestored = { libraryStore.refreshFavFolders() },
            onSessionCleared = { libraryStore.clearFavCache() },
        )

        libraryStore.startObserving()
        playbackController.start()
        scope.launch {
            playbackController.restoreSettingsAndQueue()
            authStore.restoreSession()
        }
        discoveryStore.loadDiscoverFeed()
    }

    fun dispose() {
        container.audioPlayer.release()
        container.httpClient.close()
    }

    // -------------------------------------------------------------------------
    // UI 壳层与导航状态
    // -------------------------------------------------------------------------
    var selectedDestination by mutableStateOf(TopLevelDestination.SEARCH)
    var isFullPlayerVisible by mutableStateOf(false)
    var isQueuePanelVisible by mutableStateOf(false)
    var isLyricsViewVisible by mutableStateOf(false)
    var isDesktopSidePanelVisible by mutableStateOf(false)

    val canNavigateBack: Boolean
        get() = isFullPlayerVisible || discoveryStore.hasSubPage

    fun handleBackPress(): Boolean {
        if (isFullPlayerVisible) {
            when {
                isQueuePanelVisible -> isQueuePanelVisible = false
                isLyricsViewVisible -> isLyricsViewVisible = false
                else -> isFullPlayerVisible = false
            }
            return true
        }
        if (discoveryStore.hasSubPage) {
            discoveryStore.navigateBackSubPage()
            return true
        }
        return false
    }

    fun selectDestination(dest: TopLevelDestination) {
        selectedDestination = dest
        discoveryStore.clearSubPageStack()
    }

    // -------------------------------------------------------------------------
    // 发现、搜索、详情与 UP 主主页委托
    // -------------------------------------------------------------------------
    val discoverItems: List<BiliSearchVideoItem> get() = discoveryStore.discoverItems
    val isLoadingDiscover: Boolean get() = discoveryStore.isLoadingDiscover
    val discoverError: String? get() = discoveryStore.discoverError

    var searchQuery: String
        get() = discoveryStore.searchQuery
        set(value) { discoveryStore.searchQuery = value }
    var onlyMusicZone: Boolean
        get() = discoveryStore.onlyMusicZone
        set(value) { discoveryStore.onlyMusicZone = value }
    val isSearching: Boolean get() = discoveryStore.isSearching
    val isLoadingMoreSearch: Boolean get() = discoveryStore.isLoadingMoreSearch
    val hasMoreSearchResults: Boolean get() = discoveryStore.hasMoreSearchResults
    val searchResults: List<BiliSearchVideoItem> get() = discoveryStore.searchResults
    val searchHistory: List<String> get() = discoveryStore.searchHistory
    val searchError: String? get() = discoveryStore.searchError

    val activeDetailBvid: String? get() = discoveryStore.activeDetailBvid
    val selectedCollection: BiliMediaCollection? get() = discoveryStore.selectedCollection
    val activeDetailProgressMap: Map<Long, Long> get() = discoveryStore.activeDetailProgressMap
    val isLoadingDetail: Boolean get() = discoveryStore.isLoadingDetail
    val detailError: String? get() = discoveryStore.detailError
    var reversePartsOrder: Boolean
        get() = discoveryStore.reversePartsOrder
        set(value) { discoveryStore.reversePartsOrder = value }

    val activeUploaderMid: Long? get() = discoveryStore.activeUploaderMid
    val activeUploaderName: String get() = discoveryStore.activeUploaderName
    val activeUploaderProfile: BiliUploaderProfile? get() = discoveryStore.activeUploaderProfile
    val uploaderSortOrder: String get() = discoveryStore.uploaderSortOrder
    val uploaderVideos: List<BiliSearchVideoItem> get() = discoveryStore.uploaderVideos
    val isLoadingUploader: Boolean get() = discoveryStore.isLoadingUploader
    val uploaderError: String? get() = discoveryStore.uploaderError

    fun loadDiscoverFeed() = discoveryStore.loadDiscoverFeed()
    fun submitSearch() = discoveryStore.submitSearch()
    fun loadMoreSearchResults() = discoveryStore.loadMoreSearchResults()
    fun deleteSearchHistory(keyword: String) = discoveryStore.deleteSearchHistory(keyword)
    fun clearSearchHistory() = discoveryStore.clearSearchHistory()
    fun openCollectionDetail(bvid: String) = discoveryStore.openCollectionDetail(bvid)
    fun closeCollectionDetail() = discoveryStore.closeCollectionDetail()
    fun openUploaderSpace(mid: Long, name: String) = discoveryStore.openUploaderSpace(mid, name)
    fun switchUploaderSort(order: String) = discoveryStore.switchUploaderSort(order)
    fun closeUploaderSpace() = discoveryStore.closeUploaderSpace()

    // -------------------------------------------------------------------------
    // 播放控制、队列、字幕与定时委托
    // -------------------------------------------------------------------------
    val playbackState: StateFlow<PlaybackState> get() = playbackController.playbackState
    val uiPlaybackState: StateFlow<PlaybackState> get() = playbackController.uiPlaybackState
    val positionMs: StateFlow<Long> get() = playbackController.positionMs
    val queue: List<BiliAudioTrack> get() = playbackController.queue
    val currentQueueIndex: Int get() = playbackController.currentQueueIndex
    val shuffleEnabled: Boolean get() = playbackController.shuffleEnabled
    val preferredQuality: BiliAudioQuality get() = playbackController.preferredQuality
    val activeStreamNotice: String? get() = playbackController.activeStreamNotice

    var activeTextSource: TimedTextSourceType
        get() = playbackController.activeTextSource
        set(value) { playbackController.activeTextSource = value }
    val ccSubtitleLines: List<TimedTextLine> get() = playbackController.ccSubtitleLines
    val lrcLyricLines: List<TimedTextLine> get() = playbackController.lrcLyricLines
    val isLoadingTimedText: Boolean get() = playbackController.isLoadingTimedText
    val timedTextNotice: String? get() = playbackController.timedTextNotice

    val sleepTimerOption: SleepTimerOption get() = playbackController.sleepTimerOption
    val sleepTimerRemainingMs: Long? get() = playbackController.sleepTimerRemainingMs
    var isSleepTimerDialogVisible: Boolean
        get() = playbackController.isSleepTimerDialogVisible
        set(value) { playbackController.isSleepTimerDialogVisible = value }

    val sponsorBlockEnabled: Boolean get() = playbackController.sponsorBlockEnabled
    val syncHistoryToBili: Boolean get() = playbackController.syncHistoryToBili
    val activeSkipSegments: List<BiliSkipSegment> get() = playbackController.activeSkipSegments

    fun updatePreferredQuality(quality: BiliAudioQuality) = playbackController.updatePreferredQuality(quality)
    fun updateSponsorBlockEnabled(enabled: Boolean) = playbackController.updateSponsorBlockEnabled(enabled)
    fun updateSyncHistoryToBili(enabled: Boolean) = playbackController.updateSyncHistoryToBili(enabled)
    fun playTrack(track: BiliAudioTrack, newQueue: List<BiliAudioTrack> = listOf(track)) =
        playbackController.playTrack(track, newQueue)
    fun togglePlayPause() = playbackController.togglePlayPause()
    fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)
    fun seekBy(deltaMs: Long) = playbackController.seekBy(deltaMs)
    fun playNext() = playbackController.playNext()
    fun playPrevious() = playbackController.playPrevious()
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun setPlaybackSpeed(speed: Float) = playbackController.setPlaybackSpeed(speed)
    fun setVolume(volume: Float) = playbackController.setVolume(volume)
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun selectSleepTimer(option: SleepTimerOption) = playbackController.selectSleepTimer(option)
    fun setCustomSleepTimerMinutes(minutes: Int) = playbackController.setCustomSleepTimerMinutes(minutes)

    // -------------------------------------------------------------------------
    // 账号认证委托
    // -------------------------------------------------------------------------
    val userSession: BiliUserSession? get() = authStore.userSession
    val qrSession: BiliQrSession? get() = authStore.qrSession
    val qrStatusMessage: String get() = authStore.qrStatusMessage
    val isQrLoginDialogVisible: Boolean get() = authStore.isQrLoginDialogVisible
    var isCookieDialogVisible: Boolean
        get() = authStore.isCookieDialogVisible
        set(value) { authStore.isCookieDialogVisible = value }

    fun startQrLogin() = authStore.startQrLogin()
    fun cancelQrLogin() = authStore.cancelQrLogin()
    fun importRawCookie(rawCookie: String) = authStore.importRawCookie(rawCookie)
    fun logout() = authStore.logout()

    // -------------------------------------------------------------------------
    // 曲库、收藏夹、离线缓存与最近播放委托
    // -------------------------------------------------------------------------
    val localPlaylists: List<LocalPlaylistEntity> get() = libraryStore.localPlaylists
    val selectedPlaylistId: Long? get() = libraryStore.selectedPlaylistId
    val selectedPlaylistTracks: List<PlaylistTrackEntity> get() = libraryStore.selectedPlaylistTracks
    var playlistPickerTracks: List<BiliAudioTrack>?
        get() = libraryStore.playlistPickerTracks
        set(value) { libraryStore.playlistPickerTracks = value }

    val favFolders: List<BiliFavFolder> get() = libraryStore.favFolders
    val selectedFavFolder: BiliFavFolder? get() = libraryStore.selectedFavFolder
    val favMedias: List<BiliFavMediaItem> get() = libraryStore.favMedias
    val isLoadingFavs: Boolean get() = libraryStore.isLoadingFavs

    val offlineTracks: List<OfflineTrackEntity> get() = libraryStore.offlineTracks
    val downloadingCids: Set<Long> get() = libraryStore.downloadingCids
    val downloadProgressMap: Map<Long, Float> get() = libraryStore.downloadProgressMap
    val recentPlays: List<RecentPlayEntity> get() = libraryStore.recentPlays

    fun createLocalPlaylist(name: String) = libraryStore.createLocalPlaylist(name)
    fun deleteLocalPlaylist(playlistId: Long) = libraryStore.deleteLocalPlaylist(playlistId)
    fun renameLocalPlaylist(playlistId: Long, newName: String) = libraryStore.renameLocalPlaylist(playlistId, newName)
    fun removeTrackFromPlaylist(playlistId: Long, bvid: String, cid: Long) =
        libraryStore.removeTrackFromPlaylist(playlistId, bvid, cid)
    fun clearRecentPlays() = libraryStore.clearRecentPlays()
    fun openLocalPlaylist(playlistId: Long) = libraryStore.openLocalPlaylist(playlistId)
    fun closeLocalPlaylist() = libraryStore.closeLocalPlaylist()
    fun addTracksToPlaylist(playlistId: Long, tracks: List<BiliAudioTrack>) =
        libraryStore.addTracksToPlaylist(playlistId, tracks)
    fun refreshFavFolders() = libraryStore.refreshFavFolders()
    fun openFavFolder(folder: BiliFavFolder) = libraryStore.openFavFolder(folder)
    fun closeFavFolder() = libraryStore.closeFavFolder()
    fun exportFavFolderToLocalPlaylist(folder: BiliFavFolder, items: List<BiliFavMediaItem>) =
        libraryStore.exportFavFolderToLocalPlaylist(folder, items)
    fun downloadTracksOffline(tracks: List<BiliAudioTrack>) = libraryStore.downloadTracksOffline(tracks)
    fun deleteOfflineTrack(entity: OfflineTrackEntity) = libraryStore.deleteOfflineTrack(entity)
}
