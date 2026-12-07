package com.biliwave.core.network.platform

actual fun currentEpochSeconds(): Long = System.currentTimeMillis() / 1000L
