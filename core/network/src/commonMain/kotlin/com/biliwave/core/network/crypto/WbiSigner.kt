package com.biliwave.core.network.crypto

import com.biliwave.core.network.platform.currentEpochSeconds
import io.ktor.http.encodeURLParameter

/**
 * Bilibili WBI 签名工具（纯 KMP commonMain 实现）
 */
object WbiSigner {
    private val MIXIN_KEY_ENC_TAB = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
        27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
        37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
        22, 25, 54, 21, 56, 62, 6, 63, 57, 20, 34, 52, 59, 11, 36, 44,
    )

    private val FILTER_REGEX = Regex("[!'()*]")

    fun extractKeyFromUrl(url: String): String {
        val fileName = url.substringAfterLast('/')
        return fileName.substringBefore('.')
    }

    fun generateMixinKey(imgKey: String, subKey: String): String {
        val raw = imgKey + subKey
        return buildString(32) {
            for (index in MIXIN_KEY_ENC_TAB) {
                if (index < raw.length) {
                    append(raw[index])
                }
                if (length >= 32) break
            }
        }
    }

    fun signParams(
        params: Map<String, String>,
        mixinKey: String,
        wtsSeconds: Long = currentEpochSeconds(),
    ): Map<String, String> {
        val filtered = params
            .mapValues { (_, value) -> value.replace(FILTER_REGEX, "") }
            .toMutableMap()
        filtered["wts"] = wtsSeconds.toString()

        val sortedEntries = filtered.entries.sortedBy { it.key }
        val query = sortedEntries.joinToString("&") { (k, v) ->
            "${k.encodeURLParameter(spaceToPlus = false)}=${v.encodeURLParameter(spaceToPlus = false)}"
        }
        val wRid = Md5.hex(query + mixinKey)

        return buildMap {
            sortedEntries.forEach { (k, v) -> put(k, v) }
            put("w_rid", wRid)
        }
    }
}
