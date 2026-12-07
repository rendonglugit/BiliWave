package com.biliwave.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase

object AndroidDatabaseContext {
    lateinit var appContext: Context
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}

actual fun createDatabaseBuilder(): RoomDatabase.Builder<BiliWaveDatabase> {
    val dbFile = AndroidDatabaseContext.appContext.getDatabasePath("biliwave.db")
    return Room.databaseBuilder<BiliWaveDatabase>(
        context = AndroidDatabaseContext.appContext,
        name = dbFile.absolutePath,
    )
}
