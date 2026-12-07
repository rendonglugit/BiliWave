package com.biliwave.app.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.biliwave.core.database.BiliSessionEntity
import com.biliwave.core.database.BiliWaveDao
import com.biliwave.core.model.BiliQrSession
import com.biliwave.core.model.BiliQrStatus
import com.biliwave.core.model.BiliUserSession
import com.biliwave.core.network.BiliApiClient
import com.biliwave.core.network.platform.currentEpochSeconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 账号与登录状态管理：负责扫码登录、Cookie 导入、会话恢复与登出。
 */
class AuthStore(
    private val scope: CoroutineScope,
    private val apiClient: BiliApiClient,
    private val dao: BiliWaveDao,
    private val onSessionRestored: () -> Unit,
    private val onSessionCleared: () -> Unit,
) {
    var userSession by mutableStateOf<BiliUserSession?>(null)
    var qrSession by mutableStateOf<BiliQrSession?>(null)
    var qrStatusMessage by mutableStateOf("")
    var isQrLoginDialogVisible by mutableStateOf(false)
    var isCookieDialogVisible by mutableStateOf(false)

    private var qrPollJob: Job? = null

    suspend fun restoreSession() {
        dao.getSession()?.let { saved ->
            val session = BiliUserSession(
                sessData = saved.sessData,
                biliJct = saved.biliJct,
                dedeUserId = saved.dedeUserId,
                mid = saved.mid,
                uname = saved.uname,
                faceUrl = saved.faceUrl,
            )
            userSession = session
            apiClient.updateUserSession(session)
            onSessionRestored()
        }
    }

    fun startQrLogin() {
        isQrLoginDialogVisible = true
        qrSession = null
        qrStatusMessage = "正在生成二维码..."
        qrPollJob?.cancel()
        qrPollJob = scope.launch {
            apiClient.generateQrSession()
                .onSuccess { session ->
                    qrSession = session
                    qrStatusMessage = "请使用 B站手机客户端扫描下方链接/二维码"
                    while (isActive && isQrLoginDialogVisible) {
                        delay(2000L)
                        val poll = apiClient.pollQrSession(session.qrcodeKey).getOrNull() ?: continue
                        qrStatusMessage = poll.message
                        if (poll.status == BiliQrStatus.SUCCESS && poll.session != null) {
                            persistUserSession(poll.session!!)
                            isQrLoginDialogVisible = false
                            break
                        } else if (poll.status == BiliQrStatus.EXPIRED) {
                            break
                        }
                    }
                }
                .onFailure { err ->
                    qrStatusMessage = "生成二维码失败：${err.message}"
                }
        }
    }

    fun cancelQrLogin() {
        qrPollJob?.cancel()
        qrPollJob = null
        isQrLoginDialogVisible = false
    }

    fun importRawCookie(rawCookie: String) {
        val map = rawCookie.split(';').mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq > 0) part.substring(0, eq).trim() to part.substring(eq + 1).trim() else null
        }.toMap()
        val sessData = map["SESSDATA"] ?: rawCookie.trim()
        if (sessData.isBlank()) return

        val candidate = BiliUserSession(
            sessData = sessData,
            biliJct = map["bili_jct"].orEmpty(),
            dedeUserId = map["DedeUserID"].orEmpty(),
            mid = map["DedeUserID"]?.toLongOrNull() ?: 0L,
        )
        scope.launch {
            apiClient.updateUserSession(candidate)
            val verified = apiClient.fetchCurrentUser().getOrNull() ?: candidate
            persistUserSession(verified)
            isCookieDialogVisible = false
        }
    }

    private suspend fun persistUserSession(session: BiliUserSession) {
        userSession = session
        apiClient.updateUserSession(session)
        dao.saveSession(
            BiliSessionEntity(
                sessData = session.sessData,
                biliJct = session.biliJct,
                dedeUserId = session.dedeUserId,
                mid = session.mid,
                uname = session.uname,
                faceUrl = session.faceUrl,
                updatedAtMs = currentEpochSeconds() * 1000L,
            )
        )
        onSessionRestored()
    }

    fun logout() {
        scope.launch {
            dao.clearSession()
            userSession = null
            apiClient.updateUserSession(null)
            onSessionCleared()
        }
    }
}
