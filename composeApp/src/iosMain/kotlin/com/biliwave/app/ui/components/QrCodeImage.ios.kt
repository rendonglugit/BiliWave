package com.biliwave.app.ui.components

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.get
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceGray
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreImage.CIContext
import platform.CoreImage.CIFilter
import platform.CoreImage.createCGImage
import platform.CoreImage.filterWithName
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Foundation.setValue

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun encodeQrMatrix(content: String): List<List<Boolean>> {
    if (content.isBlank()) return emptyList()
    val bytes = content.encodeToByteArray()
    val nsData = bytes.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
    }
    val filter = CIFilter.filterWithName("CIQRCodeGenerator") ?: return emptyList()
    filter.setValue(nsData, forKey = "inputMessage")
    filter.setValue("M", forKey = "inputCorrectionLevel")
    val outputImage = filter.outputImage ?: return emptyList()

    val extent = outputImage.extent
    val width = extent.useContents { size.width.toInt() }
    val height = extent.useContents { size.height.toInt() }
    if (width <= 0 || height <= 0) return emptyList()

    val ciContext = CIContext.context()
    val cgImage = ciContext.createCGImage(outputImage, fromRect = extent) ?: return emptyList()
    val colorSpace = CGColorSpaceCreateDeviceGray() ?: run {
        CGImageRelease(cgImage)
        return emptyList()
    }

    val pixelBuffer = ByteArray(width * height)
    pixelBuffer.usePinned { pinned ->
        val bitmapCtx = CGBitmapContextCreate(
            data = pinned.addressOf(0),
            width = width.toULong(),
            height = height.toULong(),
            bitsPerComponent = 8u,
            bytesPerRow = width.toULong(),
            space = colorSpace,
            bitmapInfo = CGImageAlphaInfo.kCGImageAlphaNone.value,
        )
        if (bitmapCtx != null) {
            CGContextDrawImage(bitmapCtx, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), cgImage)
            CGContextRelease(bitmapCtx)
        }
    }
    CGColorSpaceRelease(colorSpace)
    CGImageRelease(cgImage)

    return List(height) { y ->
        List(width) { x ->
            (pixelBuffer[y * width + x].toInt() and 0xFF) < 128
        }
    }
}
