package com.biliwave.core.network

import com.biliwave.core.model.BiliAudioQuality
import com.biliwave.core.model.BiliAudioStream
import com.biliwave.core.model.BiliDirectTarget
import com.biliwave.core.network.codec.BiliVideoIdCodec
import com.biliwave.core.network.crypto.Md5
import com.biliwave.core.network.crypto.Sha256
import com.biliwave.core.network.crypto.WbiSigner
import com.biliwave.core.network.lyrics.BiliSubtitleBodyItem
import com.biliwave.core.network.lyrics.LrcLibClient
import com.biliwave.core.network.lyrics.TimedTextParsers
import com.biliwave.core.network.skip.BiliSponsorBlockClient
import com.biliwave.core.network.stream.BiliStreamPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class BiliCoreNetworkTest {

    @Test
    fun md5MatchesRfc1321Vectors() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", Md5.hex(""))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", Md5.hex("abc"))
    }

    @Test
    fun wbiSignerProducesExpectedMixinAndRid() {
        val imgKey = WbiSigner.extractKeyFromUrl("https://i0.hdslb.com/bfs/wbi/7cd084941338484aae1ad9425b84077c.png")
        val subKey = WbiSigner.extractKeyFromUrl("https://i0.hdslb.com/bfs/wbi/4932caff0ff746eab6f01bf08b70ac45.png")
        val mixin = WbiSigner.generateMixinKey(imgKey, subKey)
        assertEquals("ea1db124af3c7062474693fa704f4ff8", mixin)

        val signed = WbiSigner.signParams(
            params = mapOf("foo" to "114", "bar" to "514", "zab" to "1919810"),
            mixinKey = mixin,
            wtsSeconds = 1702204169L,
        )
        assertEquals("8f6f2b5b3d485fe1886cec6a0be8c5d4", signed["w_rid"])
    }

    @Test
    fun parseDirectTargetExtractsBvidAndAvid() {
        val fromUrl = BiliVideoIdCodec.parseDirectTarget("https://www.bilibili.com/video/BV1xx411c7mD/?p=2")
        assertIs<BiliDirectTarget.Bvid>(fromUrl)
        assertEquals("BV1xx411c7mD", fromUrl.bvid)

        val fromAv = BiliVideoIdCodec.parseDirectTarget("av170001")
        assertIs<BiliDirectTarget.Avid>(fromAv)
        assertEquals(170001L, fromAv.aid)

        assertNull(BiliVideoIdCodec.parseDirectTarget("周杰伦 晴天"))
    }

    @Test
    fun streamPolicyPrioritizesUposAndSelectsQuality() {
        val urls = BiliStreamPolicy.prioritizeUrls(
            primaryUrl = "https://xy123.bilivideo.com/a.m4s",
            backupUrls = listOf("https://upos-sz-mirrorcos.bilivideo.com/a.m4s"),
        )
        assertEquals("https://upos-sz-mirrorcos.bilivideo.com/a.m4s", urls.first())

        val streams = listOf(
            BiliAudioStream(url = "https://a/low", mimeType = "audio/mp4", bitrateKbps = 64),
            BiliAudioStream(url = "https://a/high", mimeType = "audio/mp4", bitrateKbps = 192),
            BiliAudioStream(url = "https://a/hires", mimeType = "audio/flac", bitrateKbps = 1411, qualityTag = "hires"),
        )
        assertEquals("https://a/high", BiliStreamPolicy.selectByPreference(streams, BiliAudioQuality.HIGH)?.url)
        assertEquals("https://a/hires", BiliStreamPolicy.selectByPreference(streams, BiliAudioQuality.HIRES)?.url)
        assertEquals("https://a/low", BiliStreamPolicy.selectByPreference(streams, BiliAudioQuality.LOW)?.url)
    }

    @Test
    fun searchHelpersNormalizeHtmlDurationAndCovers() {
        assertEquals("夜曲 - 周杰伦", KtorBiliApiClient.stripSearchHighlight("<em class=\"keyword\">夜曲</em> - 周杰伦"))
        assertEquals("https://i0.hdslb.com/a.jpg", KtorBiliApiClient.normalizeCoverUrl("//i0.hdslb.com/a.jpg"))
        assertEquals(225, KtorBiliApiClient.parseDurationSeconds("03:45"))
        assertEquals(3665, KtorBiliApiClient.parseDurationSeconds("1:01:05"))
    }

    @Test
    fun timedTextParsersHandleBiliSubtitleAndLrc() {
        assertEquals(
            "https://aisubtitle.hdslb.com/bfs/subtitle/123.json",
            TimedTextParsers.normalizeSubtitleUrl("//aisubtitle.hdslb.com/bfs/subtitle/123.json"),
        )
        val cc = TimedTextParsers.parseBiliSubtitleBody(
            listOf(
                BiliSubtitleBodyItem(from = 1.25, to = 4.5, content = "♪ 你好世界 ♫"),
                BiliSubtitleBodyItem(from = 5.0, to = 6.0, content = "   "),
            )
        )
        assertEquals(1, cc.size)
        assertEquals(1250L, cc[0].startMs)
        assertEquals("你好世界", cc[0].text)

        val lrc = TimedTextParsers.parseLrc(
            """
            [00:12.34]第一句歌词
            [01:05.5]第二句歌词
            """.trimIndent()
        )
        assertEquals(2, lrc.size)
        assertEquals(12340L, lrc[0].startMs)
        assertEquals(65500L, lrc[1].startMs)
        assertEquals("晴天 周杰伦", LrcLibClient.sanitizeTitle("【4K修复】晴天 周杰伦 (Live版)"))
    }

    @Test
    fun sha256AndSponsorBlockHashPrefixMatchExpected() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256.hex("abc"),
        )
        assertEquals(4, BiliSponsorBlockClient.hashPrefix("BV1GJ411x7h7").length)
    }
}
