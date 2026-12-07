package com.biliwave.core.player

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
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.StandardProtocolFamily
import java.net.URL
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets

/**
 * Desktop (macOS/Linux/Windows) 真实纯音频播放器：
 * 1. 优先使用 `mpv` JSON IPC（支持倍速不变调、精确进度、Referer/UA）。
 * 2. 若本机未安装 `mpv`，自动回落到 `VLC` RC 控制台（支持 macOS `/Applications/VLC.app`）。
 */
class DesktopAudioPlayer : AudioPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()
    private val _trackCompleted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val trackCompleted: SharedFlow<Unit> = _trackCompleted.asSharedFlow()

    private enum class Backend { NONE, MPV, VLC }

    private var activeBackend = Backend.NONE
    private var playerProcess: Process? = null
    private var ipcSocketPath: String? = null
    private var vlcWriter: BufferedWriter? = null
    private var vlcReader: BufferedReader? = null
    private var localProxy: LocalAudioProxy? = null
    private var positionJob: Job? = null
    private val pendingBackupUrls = ArrayDeque<String>()

    override suspend fun play(track: BiliAudioTrack, stream: BiliAudioStream, startPositionMs: Long) {
        pendingBackupUrls.clear()
        pendingBackupUrls.addAll(stream.backupUrls)
        _state.value = _state.value.copy(
            currentTrack = track,
            isPlaying = true,
            isBuffering = true,
            positionMs = startPositionMs,
            durationMs = track.durationMs,
            activeQualityLabel = "${stream.bitrateKbps}K",
            errorMessage = null,
        )

        withContext(Dispatchers.IO) {
            if (!ensureBackendStarted()) {
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "未检测到 mpv 或 VLC，请安装后重试",
                )
                return@withContext
            }

            loadUrlIntoBackend(stream.url, startPositionMs)
            _state.value = _state.value.copy(isBuffering = false)
            startPositionTicker()
        }
    }

    private suspend fun loadUrlIntoBackend(url: String, startPositionMs: Long) {
        val startSec = (startPositionMs / 1000.0).coerceAtLeast(0.0)
        when (activeBackend) {
            Backend.MPV -> {
                sendMpvIpc("""{"command":["loadfile","${escapeJson(url)}","replace",0,{"start":"$startSec"}]}""")
                sendMpvIpc("""{"command":["set_property","pause",false]}""")
                sendMpvIpc("""{"command":["set_property","speed",${_state.value.playbackSpeed}]}""")
                sendMpvIpc("""{"command":["set_property","volume",${(_state.value.volume * 100f).toInt()}]}""")
            }
            Backend.VLC -> {
                val targetUrl = if (url.startsWith("http", ignoreCase = true)) {
                    val proxy = ensureLocalProxy()
                    proxy.targetUrl = url
                    proxy.nextProxyUrl()
                } else {
                    url
                }
                sendVlcCommand("clear")
                sendVlcCommand("add $targetUrl")
                if (startSec >= 1.0) {
                    delay(300L)
                    sendVlcCommand("seek ${startSec.toInt()}")
                }
                sendVlcCommand("volume ${(_state.value.volume * 256f).toInt().coerceIn(0, 256)}")
                sendVlcCommand("rate ${_state.value.playbackSpeed}")
            }
            Backend.NONE -> Unit
        }
    }

    override fun pause() {
        if (!_state.value.isPlaying) return
        _state.value = _state.value.copy(isPlaying = false)
        stopPositionTicker()
        scope.launch {
            when (activeBackend) {
                Backend.MPV -> sendMpvIpc("""{"command":["set_property","pause",true]}""")
                Backend.VLC -> sendVlcCommand("pause")
                Backend.NONE -> Unit
            }
        }
    }

    override fun resume() {
        if (_state.value.isPlaying) return
        _state.value = _state.value.copy(isPlaying = true)
        scope.launch {
            when (activeBackend) {
                Backend.MPV -> sendMpvIpc("""{"command":["set_property","pause",false]}""")
                Backend.VLC -> sendVlcCommand("pause")
                Backend.NONE -> Unit
            }
            startPositionTicker()
        }
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _state.value = _state.value.copy(positionMs = clamped)
        val sec = clamped / 1000.0
        scope.launch {
            when (activeBackend) {
                Backend.MPV -> sendMpvIpc("""{"command":["seek",$sec,"absolute"]}""")
                Backend.VLC -> sendVlcCommand("seek ${sec.toInt()}")
                Backend.NONE -> Unit
            }
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        _state.value = _state.value.copy(playbackSpeed = speed)
        scope.launch {
            when (activeBackend) {
                Backend.MPV -> sendMpvIpc("""{"command":["set_property","speed",$speed]}""")
                Backend.VLC -> sendVlcCommand("rate $speed")
                Backend.NONE -> Unit
            }
        }
    }

    override fun setRepeatMode(mode: RepeatMode) {
        _state.value = _state.value.copy(repeatMode = mode)
        // 统一由上层 PlaybackController 在 trackCompleted 时调度，保持各端行为一致
        scope.launch {
            when (activeBackend) {
                Backend.MPV -> sendMpvIpc("""{"command":["set_property","loop-file","no"]}""")
                Backend.VLC -> sendVlcCommand("repeat off")
                Backend.NONE -> Unit
            }
        }
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.value = _state.value.copy(volume = clamped)
        scope.launch {
            when (activeBackend) {
                Backend.MPV -> sendMpvIpc("""{"command":["set_property","volume",${(clamped * 100f).toInt()}]}""")
                Backend.VLC -> sendVlcCommand("volume ${(clamped * 256f).toInt().coerceIn(0, 256)}")
                Backend.NONE -> Unit
            }
        }
    }

    override fun release() {
        stopPositionTicker()
        if (activeBackend == Backend.VLC) {
            runCatching { sendVlcCommand("quit") }
        }
        runCatching { playerProcess?.destroy() }
        playerProcess = null
        vlcWriter = null
        vlcReader = null
        runCatching { localProxy?.close() }
        localProxy = null
        ipcSocketPath?.let { runCatching { File(it).delete() } }
        ipcSocketPath = null
        activeBackend = Backend.NONE
        scope.cancel()
    }

    private suspend fun ensureBackendStarted(): Boolean {
        if (playerProcess?.isAlive == true && activeBackend != Backend.NONE) return true

        val mpvBin = findBinary(
            listOf("/opt/homebrew/bin/mpv", "/usr/local/bin/mpv", "/usr/bin/mpv", "/Applications/mpv.app/Contents/MacOS/mpv"),
            "mpv",
        )
        if (mpvBin != null && startMpv(mpvBin)) {
            activeBackend = Backend.MPV
            return true
        }

        val vlcBin = findBinary(
            listOf("/Applications/VLC.app/Contents/MacOS/VLC", "/opt/homebrew/bin/vlc", "/usr/local/bin/vlc", "/usr/bin/vlc"),
            "vlc",
        )
        if (vlcBin != null && startVlc(vlcBin)) {
            activeBackend = Backend.VLC
            return true
        }

        return false
    }

    private suspend fun startMpv(mpvBin: String): Boolean {
        val socketFile = File(System.getProperty("java.io.tmpdir"), "biliwave-mpv-${ProcessHandle.current().pid()}.sock")
        if (socketFile.exists()) socketFile.delete()
        ipcSocketPath = socketFile.absolutePath

        playerProcess = ProcessBuilder(
            mpvBin,
            "--no-video",
            "--idle=yes",
            "--no-terminal",
            "--audio-pitch-correction=yes",
            "--http-header-fields=Referer: $BILI_REFERER,User-Agent: $BILI_USER_AGENT",
            "--input-ipc-server=${socketFile.absolutePath}",
        ).redirectErrorStream(true).start()

        repeat(20) {
            if (socketFile.exists()) return true
            delay(50L)
        }
        return socketFile.exists()
    }

    private fun startVlc(vlcBin: String): Boolean {
        return runCatching {
            val process = ProcessBuilder(
                vlcBin,
                "-I", "oldrc",
                "--rc-fake-tty",
                "--no-video",
                "--quiet",
            ).redirectErrorStream(true).start()
            playerProcess = process
            vlcWriter = BufferedWriter(OutputStreamWriter(process.outputStream, StandardCharsets.UTF_8))
            vlcReader = BufferedReader(InputStreamReader(process.inputStream, StandardCharsets.UTF_8))
            true
        }.getOrDefault(false)
    }

    private fun ensureLocalProxy(): LocalAudioProxy {
        localProxy?.let { return it }
        return LocalAudioProxy(scope).also { localProxy = it }
    }

    private fun findBinary(candidates: List<String>, commandName: String): String? {
        candidates.firstOrNull { File(it).canExecute() }?.let { return it }
        return runCatching {
            val which = ProcessBuilder("which", commandName).start()
            val out = which.inputStream.bufferedReader().readText().trim()
            if (which.waitFor() == 0 && out.isNotBlank()) out else null
        }.getOrNull()
    }

    private fun sendMpvIpc(jsonLine: String): String? {
        val path = ipcSocketPath ?: return null
        return runCatching {
            SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
                channel.connect(UnixDomainSocketAddress.of(path))
                val payload = (jsonLine + "\n").toByteArray(StandardCharsets.UTF_8)
                channel.write(ByteBuffer.wrap(payload))
                val buf = ByteBuffer.allocate(1024)
                val read = channel.read(buf)
                if (read > 0) String(buf.array(), 0, read, StandardCharsets.UTF_8) else null
            }
        }.getOrNull()
    }

    private fun sendVlcCommand(cmd: String) {
        runCatching {
            vlcWriter?.apply {
                write(cmd)
                newLine()
                flush()
            }
        }
    }

    private fun readVlcIntResponse(): Long? {
        val reader = vlcReader ?: return null
        var result: Long? = null
        while (reader.ready()) {
            val line = reader.readLine()?.trim() ?: break
            val cleaned = line.removePrefix(">").trim()
            cleaned.toLongOrNull()?.let { result = it }
        }
        return result
    }

    private fun startPositionTicker() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive && _state.value.isPlaying) {
                when (activeBackend) {
                    Backend.MPV -> {
                        val resp = sendMpvIpc("""{"command":["get_property","time-pos"]}""")
                        val sec = resp?.let { TIME_POS_REGEX.find(it)?.groupValues?.getOrNull(1)?.toDoubleOrNull() }
                        if (sec != null && sec >= 0.0) {
                            _state.value = _state.value.copy(positionMs = (sec * 1000.0).toLong())
                        }
                        val eofResp = sendMpvIpc("""{"command":["get_property","eof-reached"]}""")
                        if (eofResp?.contains("true") == true) {
                            val earlyFailure = _state.value.positionMs < 1500L && _state.value.durationMs > 5000L
                            val backup = if (earlyFailure) pendingBackupUrls.removeFirstOrNull() else null
                            if (backup != null) {
                                loadUrlIntoBackend(backup, _state.value.positionMs)
                            } else {
                                _state.value = _state.value.copy(isPlaying = false)
                                _trackCompleted.tryEmit(Unit)
                                break
                            }
                        }
                    }
                    Backend.VLC -> {
                        sendVlcCommand("get_time")
                        delay(80L)
                        val sec = readVlcIntResponse()
                        if (sec != null && sec >= 0L) {
                            _state.value = _state.value.copy(positionMs = sec * 1000L)
                        }
                        val durMs = _state.value.durationMs
                        if (durMs > 0L && _state.value.positionMs >= durMs - 2000L) {
                            sendVlcCommand("is_playing")
                            delay(60L)
                            val playingFlag = readVlcIntResponse()
                            if (playingFlag == 0L) {
                                _state.value = _state.value.copy(isPlaying = false)
                                _trackCompleted.tryEmit(Unit)
                                break
                            }
                        }
                    }
                    Backend.NONE -> break
                }
                delay(500L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionJob?.cancel()
        positionJob = null
    }

    private fun escapeJson(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    /**
     * 本地 HTTP 反向代理：为 VLC 提供无 TLS/Referer 限制的 `http://127.0.0.1:<port>/audio.m4s` 入口，
     * 由 JVM 侧携带 B 站 `Referer` / `User-Agent` 并透传 `Range` 请求头。
     */
    private class LocalAudioProxy(
        private val scope: CoroutineScope,
    ) {
        private val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val requestCounter = java.util.concurrent.atomic.AtomicLong(0L)
        @Volatile
        var targetUrl: String? = null
        @Volatile
        private var closed = false

        init {
            scope.launch(Dispatchers.IO) {
                while (!closed && !serverSocket.isClosed) {
                    val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                    scope.launch(Dispatchers.IO) {
                        handleClient(client)
                    }
                }
            }
        }

        fun nextProxyUrl(): String = "http://127.0.0.1:${serverSocket.localPort}/audio-${requestCounter.incrementAndGet()}.m4s"

        fun close() {
            closed = true
            runCatching { serverSocket.close() }
        }

        private fun handleClient(client: Socket) {
            client.use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
                val requestLine = reader.readLine() ?: return
                val method = requestLine.substringBefore(' ').uppercase().ifBlank { "GET" }
                var rangeHeader: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = line.substringAfter(':').trim()
                    }
                }

                val upstreamUrl = targetUrl
                val out = socket.getOutputStream()
                if (upstreamUrl.isNullOrBlank()) {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    out.flush()
                    return
                }

                val conn = (URL(upstreamUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = if (method == "HEAD") "HEAD" else "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    setRequestProperty("Referer", BILI_REFERER)
                    setRequestProperty("User-Agent", BILI_USER_AGENT)
                    if (!rangeHeader.isNullOrBlank()) {
                        setRequestProperty("Range", rangeHeader)
                    }
                }

                try {
                    val code = conn.responseCode
                    val msg = conn.responseMessage ?: "OK"
                    val headerSb = StringBuilder("HTTP/1.1 $code $msg\r\n")
                    listOf("Content-Type", "Content-Length", "Content-Range", "Accept-Ranges").forEach { key ->
                        val value = conn.getHeaderField(key)
                        if (!value.isNullOrBlank()) {
                            headerSb.append("$key: $value\r\n")
                        }
                    }
                    headerSb.append("Connection: close\r\n\r\n")
                    out.write(headerSb.toString().toByteArray(StandardCharsets.US_ASCII))

                    if (method != "HEAD") {
                        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                        stream?.use { input ->
                            val buf = ByteArray(65536)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                            }
                        }
                    }
                    out.flush()
                } catch (_: Throwable) {
                    // Client disconnected (e.g. seek/track switch) or upstream closed
                } finally {
                    conn.disconnect()
                }
            }
        }
    }

    private companion object {
        const val BILI_REFERER = "https://www.bilibili.com/"
        const val BILI_USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        val TIME_POS_REGEX = Regex(""""data"\s*:\s*([0-9]+(?:\.[0-9]+)?)""")
    }
}
