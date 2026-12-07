package com.biliwave.core.network.stream

import com.biliwave.core.model.BiliAudioQuality
import com.biliwave.core.model.BiliAudioStream

/**
 * 纯 KMP 音频流筛选与 CDN 节点优先级排序（移植自 NeriPlayer BiliAudioSelector / BiliStreamUrls）
 */
object BiliStreamPolicy {

    private fun extractHost(url: String): String {
        val withoutScheme = url.substringAfter("://", missingDelimiterValue = "")
        if (withoutScheme.isEmpty()) return ""
        return withoutScheme.substringBefore('/').substringBefore(':').lowercase()
    }

    private fun hostMatchesDomain(host: String, domain: String): Boolean {
        return host == domain || host.endsWith(".$domain")
    }

    private fun scoreStreamUrl(url: String): Int {
        val host = extractHost(url)
        val isBiliVideo = hostMatchesDomain(host, "bilivideo.com") || hostMatchesDomain(host, "bilivideo.cn")
        return when {
            host.startsWith("upos-") && isBiliVideo -> 3
            isBiliVideo -> 2
            hostMatchesDomain(host, "mountaintoys.cn") -> 1
            else -> 0
        }
    }

    fun prioritizeUrls(primaryUrl: String, backupUrls: List<String>): List<String> {
        val deduped = buildList {
            add(primaryUrl)
            addAll(backupUrls)
        }.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        return deduped.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<String>> { scoreStreamUrl(it.value) }
                    .thenBy { it.index }
            )
            .map { it.value }
    }

    private fun regularQualityUpperBoundExclusive(quality: BiliAudioQuality): Int = when (quality) {
        BiliAudioQuality.LOSSLESS -> BiliAudioQuality.HIRES.minBitrateKbps
        BiliAudioQuality.HIGH -> BiliAudioQuality.LOSSLESS.minBitrateKbps
        BiliAudioQuality.MEDIUM -> BiliAudioQuality.HIGH.minBitrateKbps
        BiliAudioQuality.LOW -> BiliAudioQuality.MEDIUM.minBitrateKbps
        else -> Int.MAX_VALUE
    }

    private fun BiliAudioStream.normalizedTag(): String? =
        qualityTag?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

    private fun matchesRegularQuality(stream: BiliAudioStream, quality: BiliAudioQuality): Boolean {
        if (stream.normalizedTag() != null) return false
        val upper = regularQualityUpperBoundExclusive(quality)
        return stream.bitrateKbps >= quality.minBitrateKbps && stream.bitrateKbps < upper
    }

    private fun isLosslessLike(stream: BiliAudioStream): Boolean {
        val tag = stream.normalizedTag()
        if (tag == "lossless" || tag == "hires") return true
        val mime = stream.mimeType.substringBefore(';').trim().lowercase()
        return mime == "audio/flac" || mime == "audio/x-flac"
    }

    fun selectByPreference(
        available: List<BiliAudioStream>,
        preferred: BiliAudioQuality,
    ): BiliAudioStream? {
        if (available.isEmpty()) return null
        val regularSorted = available.filter { it.normalizedTag() == null }.sortedByDescending { it.bitrateKbps }
        val taggedSorted = available.filter { it.normalizedTag() != null }.sortedByDescending { it.bitrateKbps }
        val sorted = (regularSorted + taggedSorted).distinctBy { it.url }

        return when (preferred) {
            BiliAudioQuality.DOLBY -> sorted.firstOrNull { it.normalizedTag() == "dolby" }
                ?: sorted.firstOrNull { isLosslessLike(it) }
                ?: regularSorted.firstOrNull()
                ?: sorted.firstOrNull()

            BiliAudioQuality.HIRES -> sorted.firstOrNull { it.normalizedTag() == "hires" }
                ?: sorted.firstOrNull { isLosslessLike(it) }
                ?: regularSorted.firstOrNull()
                ?: sorted.firstOrNull()

            BiliAudioQuality.LOSSLESS -> sorted.firstOrNull { isLosslessLike(it) }
                ?: regularSorted.firstOrNull()
                ?: sorted.firstOrNull()

            BiliAudioQuality.HIGH -> regularSorted.firstOrNull { matchesRegularQuality(it, BiliAudioQuality.HIGH) }
                ?: regularSorted.firstOrNull { matchesRegularQuality(it, BiliAudioQuality.MEDIUM) }
                ?: regularSorted.firstOrNull { matchesRegularQuality(it, BiliAudioQuality.LOW) }
                ?: regularSorted.firstOrNull()
                ?: sorted.firstOrNull()

            BiliAudioQuality.MEDIUM -> regularSorted.firstOrNull { matchesRegularQuality(it, BiliAudioQuality.MEDIUM) }
                ?: regularSorted.firstOrNull { matchesRegularQuality(it, BiliAudioQuality.LOW) }
                ?: regularSorted.lastOrNull()
                ?: sorted.firstOrNull()

            BiliAudioQuality.LOW -> regularSorted.lastOrNull { matchesRegularQuality(it, BiliAudioQuality.LOW) }
                ?: regularSorted.lastOrNull()
                ?: sorted.lastOrNull()
        }
    }
}
