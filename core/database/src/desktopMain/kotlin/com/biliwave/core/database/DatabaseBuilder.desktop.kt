package com.biliwave.core.database

import androidx.room.Room
import androidx.room.RoomDatabase
import java.io.File

actual fun createDatabaseBuilder(): RoomDatabase.Builder<BiliWaveDatabase> {
    val userHome = System.getProperty("user.home") ?: "."
    val dbDir = File(userHome, ".biliwave")
    if (!dbDir.exists()) dbDir.mkdirs()
    val dbFile = File(dbDir, "biliwave.db")
    return Room.databaseBuilder<BiliWaveDatabase>(
        name = dbFile.absolutePath,
    )
}
