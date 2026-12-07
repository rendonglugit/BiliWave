package com.biliwave.app.state

import com.biliwave.core.database.BiliWaveDao
import com.biliwave.core.database.BiliWaveDatabase
import com.biliwave.core.database.buildBiliWaveDatabase
import com.biliwave.core.network.BiliApiClient
import com.biliwave.core.network.KtorBiliApiClient
import com.biliwave.core.network.createBiliHttpClient
import com.biliwave.core.network.download.KetchAudioDownloader
import com.biliwave.core.network.lyrics.LrcLibClient
import com.biliwave.core.network.skip.BiliSponsorBlockClient
import com.biliwave.core.player.AudioPlayer
import com.biliwave.core.player.createPlatformAudioPlayer
import io.ktor.client.HttpClient

/**
 * 共享依赖容器：统一管理 HttpClient、API、播放器与数据库实例，避免重复创建连接池。
 */
class AppContainer(
    val httpClient: HttpClient = createBiliHttpClient(),
    val apiClient: BiliApiClient = KtorBiliApiClient(httpClient = httpClient),
    val audioPlayer: AudioPlayer = createPlatformAudioPlayer(),
    val database: BiliWaveDatabase = buildBiliWaveDatabase(),
    val ketchDownloader: KetchAudioDownloader = KetchAudioDownloader(),
    val lrcLibClient: LrcLibClient = LrcLibClient(httpClient = httpClient),
    val sponsorBlockClient: BiliSponsorBlockClient = BiliSponsorBlockClient(httpClient = httpClient),
) {
    val dao: BiliWaveDao = database.biliWaveDao()
}
