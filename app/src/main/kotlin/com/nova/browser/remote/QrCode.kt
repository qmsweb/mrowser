package com.nova.browser.remote

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Paints a QR code for the TV: white paper, pure black modules, no anti-aliasing. */
object QrCode {

    fun bitmap(text: String, sizePx: Int): Bitmap {
        val size = sizePx.coerceAtLeast(1)
        val hints: Map<EncodeHintType, Any> = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L
        )
        // Encode at one pixel per module, then scale by whole pixels: a fractional scale is
        // what would blur the edges on a large TV, and a blurred code scans poorly at range.
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 1, 1, hints)
        val module = maxOf(1, minOf(size / matrix.width, size / matrix.height))
        val offsetX = maxOf(0, (size - matrix.width * module) / 2)
        val offsetY = maxOf(0, (size - matrix.height * module) / 2)
        val pixels = IntArray(size * size) { Color.WHITE }
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (!matrix.get(x, y)) continue
                val startX = offsetX + x * module
                val startY = offsetY + y * module
                if (startX >= size || startY >= size) continue
                val width = minOf(module, size - startX)
                val height = minOf(module, size - startY)
                for (dy in 0 until height) {
                    val row = (startY + dy) * size
                    for (dx in 0 until width) {
                        pixels[row + startX + dx] = Color.BLACK
                    }
                }
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }
}
