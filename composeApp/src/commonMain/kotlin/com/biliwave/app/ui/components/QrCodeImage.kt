package com.biliwave.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

expect fun encodeQrMatrix(content: String): List<List<Boolean>>

@Composable
fun QrCodeImage(
    content: String,
    size: Dp = 200.dp,
) {
    val matrix = remember(content) { encodeQrMatrix(content) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .padding(12.dp),
    ) {
        if (matrix.isNotEmpty()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val count = matrix.size
                val cellSize = this.size.minDimension / count.toFloat()
                for (y in 0 until count) {
                    val row = matrix[y]
                    for (x in 0 until row.size) {
                        if (row[x]) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(x * cellSize, y * cellSize),
                                size = Size(cellSize + 0.5f, cellSize + 0.5f),
                            )
                        }
                    }
                }
            }
        }
    }
}
