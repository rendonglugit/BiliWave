package com.biliwave.core.network.crypto

/**
 * 纯 Kotlin MD5 实现（用于 KMP commonMain WBI 签名，无 JVM/Android 依赖）
 */
internal object Md5 {
    private val SHIFT = intArrayOf(
        7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
        5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
        4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
        6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21,
    )

    private val TABLE = intArrayOf(
        0xd76aa478u.toInt(), 0xe8c7b756u.toInt(), 0x242070dbu.toInt(), 0xc1bdceeeu.toInt(),
        0xf57c0fafu.toInt(), 0x4787c62au.toInt(), 0xa8304613u.toInt(), 0xfd469501u.toInt(),
        0x698098d8u.toInt(), 0x8b44f7afu.toInt(), 0xffff5bb1u.toInt(), 0x895cd7beu.toInt(),
        0x6b901122u.toInt(), 0xfd987193u.toInt(), 0xa679438eu.toInt(), 0x49b40821u.toInt(),
        0xf61e2562u.toInt(), 0xc040b340u.toInt(), 0x265e5a51u.toInt(), 0xe9b6c7aau.toInt(),
        0xd62f105du.toInt(), 0x02441453u.toInt(), 0xd8a1e681u.toInt(), 0xe7d3fbc8u.toInt(),
        0x21e1cde6u.toInt(), 0xc33707d6u.toInt(), 0xf4d50d87u.toInt(), 0x455a14edu.toInt(),
        0xa9e3e905u.toInt(), 0xfcefa3f8u.toInt(), 0x676f02d9u.toInt(), 0x8d2a4c8au.toInt(),
        0xfffa3942u.toInt(), 0x8771f681u.toInt(), 0x6d9d6122u.toInt(), 0xfde5380cu.toInt(),
        0xa4beea44u.toInt(), 0x4bdecfa9u.toInt(), 0xf6bb4b60u.toInt(), 0xbebfbc70u.toInt(),
        0x289b7ec6u.toInt(), 0xeaa127fau.toInt(), 0xd4ef3085u.toInt(), 0x04881d05u.toInt(),
        0xd9d4d039u.toInt(), 0xe6db99e5u.toInt(), 0x1fa27cf8u.toInt(), 0xc4ac5665u.toInt(),
        0xf4292244u.toInt(), 0x432aff97u.toInt(), 0xab9423a7u.toInt(), 0xfc93a039u.toInt(),
        0x655b59c3u.toInt(), 0x8f0ccc92u.toInt(), 0xffeff47du.toInt(), 0x85845dd1u.toInt(),
        0x6fa87e4fu.toInt(), 0xfe2ce6e0u.toInt(), 0xa3014314u.toInt(), 0x4e0811a1u.toInt(),
        0xf7537e82u.toInt(), 0xbd3af235u.toInt(), 0x2ad7d2bbu.toInt(), 0xeb86d391u.toInt(),
    )

    fun hex(input: String): String {
        val bytes = input.encodeToByteArray()
        val msgLen = bytes.size
        val numBlocks = ((msgLen + 8) ushr 6) + 1
        val totalLen = numBlocks shl 6
        val padding = ByteArray(totalLen)
        bytes.copyInto(padding)
        padding[msgLen] = 0x80.toByte()

        val bitLen = msgLen.toLong() shl 3
        for (i in 0 until 8) {
            padding[totalLen - 8 + i] = ((bitLen ushr (i * 8)) and 0xFFL).toByte()
        }

        var a = 0x67452301
        var b = -0x10325477
        var c = -0x67452302
        var d = 0x10325476
        val buffer = IntArray(16)

        for (block in 0 until numBlocks) {
            val offset = block shl 6
            for (j in 0 until 16) {
                val idx = offset + (j shl 2)
                buffer[j] = (padding[idx].toInt() and 0xFF) or
                    ((padding[idx + 1].toInt() and 0xFF) shl 8) or
                    ((padding[idx + 2].toInt() and 0xFF) shl 16) or
                    ((padding[idx + 3].toInt() and 0xFF) shl 24)
            }

            val origA = a
            val origB = b
            val origC = c
            val origD = d

            for (j in 0 until 64) {
                val div16 = j ushr 4
                var f = 0
                var bufferIndex = j
                when (div16) {
                    0 -> f = (b and c) or (b.inv() and d)
                    1 -> {
                        f = (b and d) or (c and d.inv())
                        bufferIndex = (bufferIndex * 5 + 1) and 0x0F
                    }
                    2 -> {
                        f = b xor c xor d
                        bufferIndex = (bufferIndex * 3 + 5) and 0x0F
                    }
                    3 -> {
                        f = c xor (b or d.inv())
                        bufferIndex = (bufferIndex * 7) and 0x0F
                    }
                }
                val temp = b + (a + f + buffer[bufferIndex] + TABLE[j]).rotateLeft(SHIFT[j])
                a = d
                d = c
                c = b
                b = temp
            }

            a += origA
            b += origB
            c += origC
            d += origD
        }

        return buildString(32) {
            appendLittleEndianHex(a)
            appendLittleEndianHex(b)
            appendLittleEndianHex(c)
            appendLittleEndianHex(d)
        }
    }

    private fun StringBuilder.appendLittleEndianHex(value: Int) {
        for (i in 0 until 4) {
            val byteVal = (value ushr (i * 8)) and 0xFF
            append(byteVal.toString(16).padStart(2, '0'))
        }
    }
}
