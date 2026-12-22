package com.omniai.app.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import java.io.File
import kotlin.math.max
import kotlin.math.min

class ImageStudio {
    fun savePng(bitmap: Bitmap, file: File) {
        file.outputStream().use { stream ->
            require(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) { "Không thể mã hóa ảnh PNG." }
        }
    }
    fun brightness(src: Bitmap, value: Float): Bitmap {
        val matrix = ColorMatrix(floatArrayOf(
            1f, 0f, 0f, 0f, value,
            0f, 1f, 0f, 0f, value,
            0f, 0f, 1f, 0f, value,
            0f, 0f, 0f, 1f, 0f
        ))
        return applyColorMatrix(src, matrix)
    }

    fun saturation(src: Bitmap, value: Float): Bitmap {
        val matrix = ColorMatrix()
        matrix.setSaturation(value)
        return applyColorMatrix(src, matrix)
    }

    fun contrast(src: Bitmap, value: Float): Bitmap {
        val offset = 128f * (1f - value)
        val matrix = ColorMatrix(floatArrayOf(
            value, 0f, 0f, 0f, offset,
            0f, value, 0f, 0f, offset,
            0f, 0f, value, 0f, offset,
            0f, 0f, 0f, 1f, 0f
        ))
        return applyColorMatrix(src, matrix)
    }

    fun rotate(src: Bitmap, degrees: Float): Bitmap {
        val normalized = ((degrees % 360f) + 360f) % 360f
        val radians = Math.toRadians(normalized.toDouble())
        val sine = kotlin.math.abs(kotlin.math.sin(radians))
        val cosine = kotlin.math.abs(kotlin.math.cos(radians))
        val width = src.width
        val height = src.height
        val outWidth = (width * cosine + height * sine).toInt()
        val outHeight = (width * sine + height * cosine).toInt()
        val matrix = android.graphics.Matrix().apply {
            postTranslate(-width / 2f, -height / 2f)
            postRotate(normalized)
            postTranslate(outWidth / 2f, outHeight / 2f)
        }
        return Bitmap.createBitmap(src, 0, 0, width, height, matrix, true)
    }

    fun flip(src: Bitmap, horizontal: Boolean): Bitmap {
        val matrix = android.graphics.Matrix().apply {
            postScale(
                if (horizontal) -1f else 1f,
                if (horizontal) 1f else -1f,
                src.width / 2f,
                src.height / 2f
            )
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    fun crop(src: Bitmap, normalizedRect: Rect): Bitmap {
        val left = max(0, min(src.width - 1, normalizedRect.left))
        val top = max(0, min(src.height - 1, normalizedRect.top))
        val right = max(left + 1, min(src.width, normalizedRect.right))
        val bottom = max(top + 1, min(src.height, normalizedRect.bottom))
        return Bitmap.createBitmap(src, left, top, right - left, bottom - top)
    }

    fun removeRegion(src: Bitmap, region: Rect): Bitmap {
        val safe = safeRect(src, region)
        val out = src.copy(src.config ?: Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val sampleY = if (safe.bottom < src.height) safe.bottom else max(0, safe.top - 1)
        val sampleX = if (safe.right < src.width) safe.right else max(0, safe.left - 1)
        val sample = src.getPixel(sampleX, sampleY)
        canvas.drawRect(safe.left.toFloat(), safe.top.toFloat(), safe.right.toFloat(), safe.bottom.toFloat(), Paint().apply {
            color = sample
            style = Paint.Style.FILL
        })
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, Color.red(sample), Color.green(sample), Color.blue(sample))
        }
        canvas.drawRect(safe, paint)
        return out
    }

    fun restoreOldPhoto(src: Bitmap): Bitmap {
        val corrected = contrast(src, 1.12f)
        val pixels = IntArray(corrected.width * corrected.height)
        corrected.getPixels(pixels, 0, corrected.width, 0, 0, corrected.width, corrected.height)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val warmR = min(255, (r * 1.03f).toInt())
            val warmG = min(255, (g * 1.01f).toInt())
            val warmB = min(255, (b * 0.94f).toInt())
            pixels[i] = Color.argb(Color.alpha(c), warmR, warmG, warmB)
        }
        corrected.setPixels(pixels, 0, corrected.width, 0, 0, corrected.width, corrected.height)
        return corrected
    }

    fun extend(src: Bitmap, ratioWidth: Int, ratioHeight: Int): Bitmap {
        val targetWidth = src.width
        val targetHeight = (src.width * ratioHeight / ratioWidth.toFloat()).toInt().coerceAtLeast(src.height)
        val out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val y = ((targetHeight - src.height) / 2f).coerceAtLeast(0f)
        canvas.drawBitmap(src, 0f, y, null)
        return out
    }

    fun addText(src: Bitmap, text: String, xRatio: Float = 0.08f, yRatio: Float = 0.85f): Bitmap {
        val out = src.copy(src.config ?: Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = max(28f, src.width * 0.055f)
            setShadowLayer(6f, 2f, 2f, Color.BLACK)
        }
        canvas.drawText(text.take(160), src.width * xRatio, src.height * yRatio, paint)
        return out
    }

    fun makeMaskTransparent(src: Bitmap, mask: IntArray): Bitmap {
        val out = src.copy(src.config ?: Bitmap.Config.ARGB_8888, true)
        val pixels = IntArray(out.width * out.height)
        out.getPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
        for (i in pixels.indices) {
            if (i < mask.size && mask[i] == 0) pixels[i] = Color.TRANSPARENT
        }
        out.setPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
        return out
    }

    private fun applyColorMatrix(src: Bitmap, matrix: ColorMatrix): Bitmap {
        val out = src.copy(src.config ?: Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun safeRect(src: Bitmap, rect: Rect): Rect {
        val left = min(src.width, max(0, rect.left))
        val top = min(src.height, max(0, rect.top))
        val right = min(src.width, max(left + 1, rect.right))
        val bottom = min(src.height, max(top + 1, rect.bottom))
        return Rect(left, top, right, bottom)
    }
}
