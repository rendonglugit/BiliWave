package com.biliwave.app

import android.app.Application
import com.biliwave.app.state.BiliWaveAppState
import com.biliwave.core.database.AndroidDatabaseContext
import com.biliwave.core.player.AndroidPlatformContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BiliWaveApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val appState: BiliWaveAppState by lazy {
        BiliWaveAppState(scope = appScope)
    }

    override fun onCreate() {
        super.onCreate()
        AndroidPlatformContext.init(this)
        AndroidDatabaseContext.init(this)
        FirebaseTelemetry.initIfConfigured(this)
    }
}
