package com.biliwave.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.biliwave.core.database.BiliWaveDao
import com.biliwave.core.database.LocalPlaylistEntity
import com.biliwave.core.database.OfflineFileStore
import com.biliwave.core.database.OfflineTrackEntity
import com.biliwave.core.database.PlaylistTrackEntity
import com.biliwave.core.database.RecentPlayEntity
import com.biliwave.core.model.BiliAudioQuality
import com.biliwave.core.model.BiliAudioTrack
import com.biliwave.core.model.BiliFavFolder
import com.biliwave.core.model.BiliFavMediaItem
import com.biliwave.core.model.BiliUserSession
import com.biliwave.core.network.BiliApiClient
import com.biliwave.core.network.download.KetchAudioDownloader
import com.biliwave.core.network.platform.currentEpochSeconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * 曲库、收藏夹、离线下载与最近播放的状态管理。
 */
class LibraryStore(
    private val scope: CoroutineScope,
    private val apiClient: BiliApiClient,
    private val dao: BiliWaveDao,
    private val ketchDownloader: KetchAudioDownloader,
    private val getPreferredQuality: () -> BiliAudioQuality,
    private val getUserSession: () -> BiliUserSession?,
    private val onNotice: (String) -> Unit,
) {
    var localPlaylists by mutableStateOf<List<LocalPlaylistEntity>>(emptyList())
    var selectedPlaylistId by mutableStateOf<Long?>(null)
    var selectedPlaylistTracks by mutableStateOf<List<PlaylistTrackEntity>>(emptyList())
    var playlistPickerTracks by mutableStateOf<List<BiliAudioTrack>?>(null)

    var favFolders by mutableStateOf<List<BiliFavFolder>>(emptyList())
    var selectedFavFolder by mutableStateOf<BiliFavFolder?>(null)
    var favMedias by mutableStateOf<List<BiliFavMediaItem>>(emptyList())
    var isLoadingFavs by mutableStateOf(false)

    var offlineTracks by mutableStateOf<List<OfflineTrackEntity>>(emptyList())
    var downloadingCids by mutableStateOf<Set<Long>>(emptySet())
    var downloadProgressMap by mutableStateOf<Map<Long, Float>>(emptyMap())
    var recentPlays by mutableStateOf<List<RecentPlayEntity>>(emptyList())

    private var playlistTracksJob: Job? = null
    private var favFoldersJob: Job? = null
    private var favMediasJob: Job? = null

    fun startObserving() {
        scope.launch {
            dao.observePlaylists().collectLatest { localPlaylists = it }
        }
        scope.launch {
            dao.observeOfflineTracks().collectLatest { offlineTracks = it }
        }
        scope.launch {
            dao.observeRecentPlays().collectLatest { recentPlays = it }
        }
    }

    fun clearFavCache() {
        favFolders = emptyList()
        selectedFavFolder = null
        favMedias = emptyList()
    }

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
        val mid = getUserSession()?.mid ?: return
        if (mid <= 0L) return
        favFoldersJob?.cancel()
        favFoldersJob = scope.launch {
            isLoadingFavs = true
            apiClient.getCreatedFavFolders(mid)
                .onSuccess { favFolders = it }
            isLoadingFavs = false
        }
    }

    fun openFavFolder(folder: BiliFavFolder) {
        selectedFavFolder = folder
        favMediasJob?.cancel()
        favMediasJob = scope.launch {
            isLoadingFavs = true
            apiClient.getFavFolderMedias(folder.mediaId)
                .onSuccess { favMedias = it }
            isLoadingFavs = false
        }
    }

    fun closeFavFolder() {
        selectedFavFolder = null
        favMediasJob?.cancel()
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
            val semaphore = Semaphore(4)
            val resolvedCids = coroutineScope {
                items.map { item ->
                    async {
                        semaphore.withPermit {
                            apiClient.getVideoCollection(item.bvid).getOrNull()?.parts?.firstOrNull()?.cid
                        }
                    }
                }.awaitAll()
            }
            items.forEachIndexed { idx, item ->
                val cid = resolvedCids[idx]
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
            onNotice("已转存「${folder.title}」到本地歌单")
        }
    }

    fun downloadTracksOffline(tracks: List<BiliAudioTrack>) {
        tracks.forEach { track ->
            if (downloadingCids.contains(track.cid)) return@forEach
            scope.launch {
                downloadingCids = downloadingCids + track.cid
                runCatching {
                    val streams = apiClient.resolveAudioStreams(track.bvid, track.cid, getPreferredQuality()).getOrThrow()
                    val stream = streams.firstOrNull() ?: error("无可用音频流")
                    val ext = if (stream.mimeType.contains("flac", ignoreCase = true)) "flac" else "m4s"
                    val fileName = "${track.bvid}_${track.cid}.$ext"
                    val targetPath = OfflineFileStore.resolveOfflinePath(fileName)
                    val extraHeaders = getUserSession()?.let { session ->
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
