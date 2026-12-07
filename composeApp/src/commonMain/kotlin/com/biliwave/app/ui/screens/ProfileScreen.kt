package com.biliwave.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.biliwave.app.state.BiliWaveAppState
import com.biliwave.app.theme.BiliWaveColors
import com.biliwave.app.ui.components.QrCodeImage
import com.biliwave.core.model.BiliAudioQuality

@Composable
fun ProfileScreen(state: BiliWaveAppState) {
    val session = state.userSession

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BiliWaveColors.BackgroundPrimary)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = "我的与设置",
            color = BiliWaveColors.TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(BiliWaveColors.SurfaceElevated)
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (session != null && session.faceUrl.isNotBlank()) {
                AsyncImage(
                    model = session.faceUrl,
                    contentDescription = session.uname,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(CircleShape),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = BiliWaveColors.TextSecondary,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(BiliWaveColors.SurfaceHover)
                        .padding(14.dp),
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session?.uname?.ifBlank { "已登录用户" } ?: "游客模式",
                    color = BiliWaveColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = session?.let { "UID: ${it.mid} · 已解锁个人收藏夹与高音质" }
                        ?: "免登录可搜播，登录后解锁 B站收藏夹与高音质",
                    color = BiliWaveColors.TextSecondary,
                    fontSize = 13.sp,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (session == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { state.startQrLogin() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BiliWaveColors.AccentPrimary,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("B站扫码登录", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { state.isCookieDialogVisible = true },
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = BiliWaveColors.TextPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("导入 Cookie", color = BiliWaveColors.TextPrimary)
                }
            }
        } else {
            OutlinedButton(
                onClick = { state.logout() },
                shape = RoundedCornerShape(10.dp),
            ) {
                Text("退出 B站登录", color = BiliWaveColors.AccentPrimary)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "默认音质偏好（纯音频流）",
            color = BiliWaveColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(BiliWaveColors.SurfaceElevated)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                BiliAudioQuality.LOW,
                BiliAudioQuality.MEDIUM,
                BiliAudioQuality.HIGH,
                BiliAudioQuality.LOSSLESS,
                BiliAudioQuality.HIRES,
            ).forEach { quality ->
                val selected = state.preferredQuality == quality
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) BiliWaveColors.SurfaceHover else Color.Transparent)
                        .clickable { state.updatePreferredQuality(quality) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = quality.label,
                        color = if (selected) BiliWaveColors.AccentPrimary else BiliWaveColors.TextPrimary,
                        fontSize = 14.sp,
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = BiliWaveColors.AccentPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "播放增强与隐私设置",
            color = BiliWaveColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(BiliWaveColors.SurfaceElevated)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("SponsorBlock 自动跳过片段", color = BiliWaveColors.TextPrimary, fontSize = 14.sp)
                    Text("自动跳过片头、片尾与恰饭片段", color = BiliWaveColors.TextSecondary, fontSize = 12.sp)
                }
                Switch(
                    checked = state.sponsorBlockEnabled,
                    onCheckedChange = { state.updateSponsorBlockEnabled(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = BiliWaveColors.AccentPrimary),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("同步播放历史回 B 站", color = BiliWaveColors.TextPrimary, fontSize = 14.sp)
                    Text("默认关闭以保护隐私；开启后仅在登录态上报", color = BiliWaveColors.TextSecondary, fontSize = 12.sp)
                }
                Switch(
                    checked = state.syncHistoryToBili,
                    onCheckedChange = { state.updateSyncHistoryToBili(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = BiliWaveColors.AccentPrimary),
                )
            }
        }
    }

    if (state.isQrLoginDialogVisible) {
        val uriHandler = LocalUriHandler.current
        AlertDialog(
            onDismissRequest = { state.cancelQrLogin() },
            containerColor = BiliWaveColors.SurfaceElevated,
            title = { Text("B站扫码登录", color = BiliWaveColors.TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(state.qrStatusMessage, color = BiliWaveColors.TextSecondary, fontSize = 13.sp)
                    state.qrSession?.let { qr ->
                        QrCodeImage(content = qr.qrUrl, size = 200.dp)
                        Button(
                            onClick = { runCatching { uriHandler.openUri(qr.qrUrl) } },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BiliWaveColors.AccentPrimary,
                                contentColor = Color.Black,
                            ),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("在本机浏览器 / B站打开确认", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { state.cancelQrLogin() }) {
                    Text("取消", color = BiliWaveColors.TextSecondary)
                }
            },
        )
    }

    if (state.isCookieDialogVisible) {
        var rawCookie by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { state.isCookieDialogVisible = false },
            containerColor = BiliWaveColors.SurfaceElevated,
            title = { Text("导入 B站 Cookie", color = BiliWaveColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = rawCookie,
                    onValueChange = { rawCookie = it },
                    placeholder = { Text("粘贴 SESSDATA=...; DedeUserID=...", color = BiliWaveColors.TextSecondary) },
                    maxLines = 4,
                )
            },
            confirmButton = {
                TextButton(onClick = { state.importRawCookie(rawCookie) }) {
                    Text("确认导入", color = BiliWaveColors.AccentPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { state.isCookieDialogVisible = false }) {
                    Text("取消", color = BiliWaveColors.TextSecondary)
                }
            },
        )
    }
}
