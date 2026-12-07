package com.biliwave.core.network.codec

import com.biliwave.core.model.BiliDirectTarget

/**
 * B 站 BV/av 号转换与链接直达解析（纯 KMP commonMain）
 */
object BiliVideoIdCodec {
    private const val ALPHABET = "FcwAPNKTMug3GV5Lj7EJnHpWsx4tb8haYeviqBz6rkCy12mUSDQX9RdoZf"
    private const val XOR_CODE = 23442827791579L
    private const val MAX_AID = 1L shl 51
    private const val BASE = 58
    private const val SWAP_A = 3
    private const val SWAP_B = 9
    private const val SWAP_C = 4
    private const val SWAP_D = 7
    private const val BV_LENGTH = 12
    private const val BV_TEMPLATE = "BV1000000000"

    private val BVID_REGEX = Regex("""BV1[0-9A-Za-z]{9}""")
    private val AVID_REGEX = Regex("""(?i)\bav(\d+)\b""")

    fun aidToBvid(aid: Long): String {
        if (aid <= 0L) return ""
        val chars = BV_TEMPLATE.toCharArray()
        var remainder = (MAX_AID or aid) xor XOR_CODE
        var index = BV_LENGTH - 1
        while (remainder > 0L && index >= SWAP_A) {
            chars[index] = ALPHABET[(remainder % BASE).toInt()]
            remainder /= BASE
            index -= 1
        }
        chars[SWAP_A] = chars[SWAP_B].also { chars[SWAP_B] = chars[SWAP_A] }
        chars[SWAP_C] = chars[SWAP_D].also { chars[SWAP_D] = chars[SWAP_C] }
        return chars.concatToString()
    }

    /**
     * 从用户输入（关键词、BV号、av号或 B站分享链接）中提取直达目标
     */
    fun parseDirectTarget(input: String): BiliDirectTarget? {
        val trimmed = input.trim()
        BVID_REGEX.find(trimmed)?.value?.let { return BiliDirectTarget.Bvid(it) }
        AVID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let {
            if (it > 0L) return BiliDirectTarget.Avid(it)
        }
        return null
    }
}
