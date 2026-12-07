package com.biliwave.core.database

expect object OfflineFileStore {
    fun resolveOfflinePath(fileName: String): String
    fun fileSize(path: String): Long
    fun writeOfflineAudio(fileName: String, bytes: ByteArray): String
    fun exists(path: String): Boolean
    fun delete(path: String): Boolean
}
