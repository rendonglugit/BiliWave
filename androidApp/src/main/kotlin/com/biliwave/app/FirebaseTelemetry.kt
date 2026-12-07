package com.biliwave.app

import android.content.Context
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

internal object FirebaseTelemetry {
    fun initIfConfigured(context: Context) {
        runCatching {
            val apps = FirebaseApp.getApps(context)
            if (apps.isEmpty()) return
            FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = true
            FirebaseAnalytics.getInstance(context).logEvent(
                FirebaseAnalytics.Event.APP_OPEN,
                Bundle(),
            )
        }
    }
}
