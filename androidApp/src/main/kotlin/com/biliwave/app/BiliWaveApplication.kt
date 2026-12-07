package com.biliwave.app

import android.app.Application
import com.biliwave.core.database.AndroidDatabaseContext
import com.biliwave.core.player.AndroidPlatformContext

class BiliWaveApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidPlatformContext.init(this)
        AndroidDatabaseContext.init(this)
        FirebaseTelemetry.initIfConfigured(this)
    }
}
