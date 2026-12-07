package com.biliwave.core.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.biliwave.core.model.BiliAudioStream
import com.biliwave.core.model.BiliAudioTrack
import com.biliwave.core.model.PlaybackState
import com.biliwave.core.model.RepeatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object AndroidPlatformContext {
    lateinit var appContext: Context
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}

/**
 * Android 端基于 Media3 ExoPlayer 的真实纯音频播放器
 * 自动注入 B 站防盗链 Referer / User-Agent，支持 DASH .m4s / FLAC 音频流与后台播放。
 */
@OptIn(UnstableApi::class)
class AndroidAudioPlayer(
    context: Context = AndroidPlatformContext.appContext,
) : AudioPlayer {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()
    private val _trackCompleted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val trackCompleted: SharedFlow<Unit> = _trackCompleted.asSharedFlow()

    private val httpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(BILI_USER_AGENT)
        .setDefaultRequestProperties(mapOf("Referer" to BILI_REFERER))
        .setAllowCrossProtocolRedirects(true)

    private val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)

    internal val exoPlayer: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private var positionJob: Job? = null

    init {
        BiliWaveMediaSessionHolder.player = exoPlayer
        runCatching {
            val token = SessionToken(appContext, ComponentName(appContext, BiliWavePlaybackService::class.java))
            MediaController.Builder(appContext, token).buildAsync()
        }
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
                if (isPlaying) startPositionTicker() else stopPositionTicker()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val buffering = playbackState == Player.STATE_BUFFERING
                val duration = exoPlayer.duration.takeIf { it > 0L } ?: _state.value.durationMs
                _state.value = _state.value.copy(
                    isBuffering = buffering,
                    durationMs = duration,
                )
                if (playbackState == Player.STATE_ENDED) {
                    _trackCompleted.tryEmit(Unit)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("BiliWavePlayer", "ExoPlayer error: ${error.errorCodeName}", error)
                val backup = pendingBackupUrls.removeFirstOrNull()
                if (backup != null) {
                    Log.w("BiliWavePlayer", "Retrying backup URL: $backup")
                    val current = _state.value.currentTrack
                    if (current != null) {
                        prepareAndPlayUrl(current, backup, _state.value.positionMs)
                        return
                    }
                }
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "播放失败(${error.errorCodeName}): ${error.localizedMessage ?: error.message ?: "未知错误"}",
                )
            }
        })
    }

    private val pendingBackupUrls = ArrayDeque<String>()

    override suspend fun play(track: BiliAudioTrack, stream: BiliAudioStream, startPositionMs: Long) {
        withContext(Dispatchers.Main.immediate) {
            pendingBackupUrls.clear()
            pendingBackupUrls.addAll(stream.backupUrls)
            _state.value = _state.value.copy(
                currentTrack = track,
                isBuffering = true,
                positionMs = startPositionMs,
                durationMs = track.durationMs,
                activeQualityLabel = "${stream.bitrateKbps}K",
                errorMessage = null,
            )
            prepareAndPlayUrl(track, stream.url, startPositionMs)
        }
    }

    private fun prepareAndPlayUrl(track: BiliAudioTrack, url: String, startPositionMs: Long) {
        val mediaUri = if (url.startsWith("/")) {
            Uri.fromFile(java.io.File(url))
        } else {
            Uri.parse(url)
        }
        val mediaItem = MediaItem.Builder()
            .setUri(mediaUri)
            .setMediaId("${track.bvid}_${track.cid}")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.partTitle ?: track.title)
                    .setArtist(track.uploaderName)
                    .setAlbumTitle(track.title)
                    .setArtworkUri(Uri.parse(track.coverUrl))
                    .build()
            )
            .build()

        exoPlayer.setMediaItem(mediaItem, startPositionMs)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    override fun pause() {
        scope.launch { exoPlayer.pause() }
    }

    override fun resume() {
        scope.launch { exoPlayer.play() }
    }

    override fun seekTo(positionMs: Long) {
        scope.launch {
            exoPlayer.seekTo(positionMs.coerceAtLeast(0L))
            _state.value = _state.value.copy(positionMs = positionMs.coerceAtLeast(0L))
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        scope.launch {
            exoPlayer.setPlaybackSpeed(speed)
            _state.value = _state.value.copy(playbackSpeed = speed)
        }
    }

    override fun setRepeatMode(mode: RepeatMode) {
        scope.launch {
            exoPlayer.repeatMode = when (mode) {
                RepeatMode.ONE -> Player.REPEAT_MODE_ONE
                RepeatMode.ALL -> Player.REPEAT_MODE_ALL
                RepeatMode.OFF, RepeatMode.PAUSE_AFTER_CURRENT -> Player.REPEAT_MODE_OFF
            }
            _state.value = _state.value.copy(repeatMode = mode)
        }
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        scope.launch {
            exoPlayer.volume = clamped
            _state.value = _state.value.copy(volume = clamped)
        }
    }

    override fun release() {
        stopPositionTicker()
        exoPlayer.release()
        if (BiliWaveMediaSessionHolder.player === exoPlayer) {
            BiliWaveMediaSessionHolder.player = null
        }
        scope.cancel()
    }

    private fun startPositionTicker() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it > 0L } ?: _state.value.durationMs
                _state.value = _state.value.copy(positionMs = pos, durationMs = dur)
                delay(500L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionJob?.cancel()
        positionJob = null
    }

    private companion object {
        const val BILI_REFERER = "https://www.bilibili.com/"
        const val BILI_USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
