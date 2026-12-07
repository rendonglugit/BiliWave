package com.biliwave.core.player

actual fun createPlatformAudioPlayer(): AudioPlayer = IosAudioPlayer()
