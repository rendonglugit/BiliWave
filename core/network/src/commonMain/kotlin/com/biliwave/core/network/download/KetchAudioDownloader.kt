package com.biliwave.core.network.download

import com.biliwave.core.network.BiliHttpHeaders
import com.biliwave.core.network.createBiliHttpClient
import com.linroid.ketch.api.Destination
import com.linroid.ketch.api.DownloadRequest
import com.linroid.ketch.api.DownloadState
import com.linroid.ketch.core.Ketch
import com.linroid.ketch.engine.KtorHttpEngine
import io.ktor.client.HttpClient
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 基于 linroid/Ketch (KMP) 的离线音频下载器。
 * 支持断点续传、实时进度回调与 B 站防盗链 Referer/User-Agent 请求头注入。
 */
class KetchAudioDownloader(
    httpClient: HttpClient = createBiliHttpClient(),
) {
    private val ketch = Ketch(httpEngine = KtorHttpEngine(httpClient))
    private val startMutex = Mutex()
    private var started = false

    private suspend fun ensureStarted() {
        if (started) return
        startMutex.withLock {
            if (!started) {
                ketch.start()
                started = true
            }
        }
    }

    suspend fun downloadToPath(
        url: String,
        targetPath: String,
        extraHeaders: Map<String, String> = emptyMap(),
        onProgress: (Float) -> Unit = {},
    ): Result<String> = runCatching {
        ensureStarted()
        val headers = buildMap {
            put("Referer", BiliHttpHeaders.REFERER)
            put("User-Agent", BiliHttpHeaders.USER_AGENT)
            putAll(extraHeaders)
        }
        val task = ketch.download(
            DownloadRequest(
                url = url,
                destination = Destination(targetPath),
                headers = headers,
            )
        )
        coroutineScope {
            val progressJob = launch {
                task.state.collect { state ->
                    if (state is DownloadState.Downloading) {
                        onProgress(state.progress.percent.coerceIn(0f, 100f))
                    }
                }
            }
            try {
                task.await().getOrThrow()
            } finally {
                progressJob.cancel()
            }
        }
    }
}
