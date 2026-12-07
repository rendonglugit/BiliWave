package com.biliwave.app.ui.components

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

actual fun encodeQrMatrix(content: String): List<List<Boolean>> {
    if (content.isBlank()) return emptyList()
    return runCatching {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        List(bitMatrix.height) { y ->
            List(bitMatrix.width) { x -> bitMatrix.get(x, y) }
        }
    }.getOrDefault(emptyList())
}
