package com.biliwave.core.player

actual fun createPlatformAudioPlayer(): AudioPlayer =
    BiliWaveMediaSessionHolder.getOrCreateAudioPlayer(AndroidPlatformContext.appContext)
