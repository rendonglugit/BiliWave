package com.biliwave.core.database

import java.io.File

actual object OfflineFileStore {
    actual fun resolveOfflinePath(fileName: String): String {
        val userHome = System.getProperty("user.home") ?: "."
        val dir = File(userHome, ".biliwave/offline_audio")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, fileName).absolutePath
    }

    actual fun fileSize(path: String): Long = File(path).let { if (it.exists()) it.length() else 0L }

    actual fun writeOfflineAudio(fileName: String, bytes: ByteArray): String {
        val outFile = File(resolveOfflinePath(fileName))
        outFile.writeBytes(bytes)
        return outFile.absolutePath
    }

    actual fun exists(path: String): Boolean = File(path).exists()

    actual fun delete(path: String): Boolean = runCatching { File(path).delete() }.getOrDefault(false)
}
