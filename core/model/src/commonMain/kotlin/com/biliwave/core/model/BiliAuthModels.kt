package com.biliwave.core.model

import kotlinx.serialization.Serializable

@Serializable
data class BiliUserSession(
    val sessData: String,
    val biliJct: String = "",
    val dedeUserId: String = "",
    val mid: Long = 0L,
    val uname: String = "",
    val faceUrl: String = "",
)

@Serializable
data class BiliQrSession(
    val qrcodeKey: String,
    val qrUrl: String,
)

enum class BiliQrStatus {
    WAITING_SCAN,
    SCANNED_WAIT_CONFIRM,
    SUCCESS,
    EXPIRED,
    ERROR,
}

@Serializable
data class BiliQrPollResult(
    val status: BiliQrStatus,
    val message: String = "",
    val session: BiliUserSession? = null,
)

@Serializable
data class BiliFavFolder(
    val mediaId: Long,
    val title: String,
    val mediaCount: Int,
)

@Serializable
data class BiliFavMediaItem(
    val aid: Long,
    val bvid: String,
    val title: String,
    val coverUrl: String,
    val uploaderName: String,
    val uploaderMid: Long,
    val durationSec: Int,
)

@Serializable
data class BiliUploaderProfile(
    val mid: Long,
    val name: String,
    val faceUrl: String,
    val sign: String,
)
