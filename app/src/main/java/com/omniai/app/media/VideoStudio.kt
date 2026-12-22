package com.omniai.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

class VideoStudio {
    fun createOfflineMontage(
        context: Context,
        imageUris: List<Uri>,
        output: File,
        width: Int,
        height: Int,
        durationSeconds: Int,
        subtitle: String,
        progress: (Float) -> Unit,
        cancelled: AtomicBoolean
    ) {
        require(imageUris.isNotEmpty()) { "Cần ít nhất một ảnh." }
        require(durationSeconds in 2..60) { "Thời lượng phải từ 2 đến 60 giây." }
        require(output.extension.lowercase() == "mp4") { "Tệp đầu ra phải là MP4." }

        val fps = 12
        val totalFrames = durationSeconds * fps
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, width * height * 3)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        val frameSources = imageUris.map { uri ->
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: throw IllegalArgumentException("Không thể đọc một trong các ảnh.")
        }
        try {
            encoder.start()
            var frameIndex = 0
            while (frameIndex < totalFrames) {
                if (cancelled.get()) throw CancellationException()
                val inputIndex = encoder.dequeueInputBuffer(10_000)
                if (inputIndex >= 0) {
                    val source = frameSources[(frameIndex * frameSources.size / totalFrames).coerceIn(0, frameSources.size - 1)]
                    val frame = composeFrame(source, width, height, subtitle)
                    val buffer = encoder.getInputBuffer(inputIndex)
                        ?: throw IllegalStateException("Không lấy được bộ đệm video.")
                    buffer.clear()
                    val yuv = rgbaToYuv(frame)
                    buffer.put(yuv)
                    val presentationTimeUs = frameIndex * 1_000_000L / fps
                    encoder.queueInputBuffer(inputIndex, 0, yuv.size, presentationTimeUs, 0)
                    if (!frame.isRecycled) frame.recycle()
                    frameIndex++
                    progress(frameIndex.toFloat() / totalFrames)
                }

                var outputIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                while (outputIndex != MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outputIndex >= 0) {
                        val encoded = encoder.getOutputBuffer(outputIndex)
                        if (encoded != null && bufferInfo.size != 0 && muxerStarted) {
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outputIndex, false)
                    }
                    outputIndex = encoder.dequeueOutputBuffer(bufferInfo, 0)
                }
            }

            val endIndex = encoder.dequeueInputBuffer(10_000)
            if (endIndex >= 0) {
                encoder.queueInputBuffer(
                    endIndex,
                    0,
                    0,
                    frameIndex * 1_000_000L / fps,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
            }
            var draining = true
            while (draining) {
                val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outputIndex >= 0 -> {
                        val encoded = encoder.getOutputBuffer(outputIndex)
                        if (encoded != null && bufferInfo.size != 0 && muxerStarted) {
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outputIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) draining = false
                    }
                }
            }
            progress(1f)
        } finally {
            frameSources.forEach { if (!it.isRecycled) it.recycle() }
            try {
                encoder.stop()
            } catch (_: Exception) {
            }
            encoder.release()
            try {
                if (muxerStarted) muxer.stop()
            } catch (_: Exception) {
            }
            muxer.release()
        }
    }

    private fun composeFrame(source: Bitmap, width: Int, height: Int, subtitle: String): Bitmap {
        val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        canvas.drawColor(Color.BLACK)
        val scale = maxOf(width.toFloat() / source.width, height.toFloat() / source.height)
        val drawnWidth = (source.width * scale).roundToInt()
        val drawnHeight = (source.height * scale).roundToInt()
        val x = (width - drawnWidth) / 2f
        val y = (height - drawnHeight) / 2f
        canvas.drawBitmap(
            Bitmap.createScaledBitmap(source, drawnWidth, drawnHeight, true),
            x,
            y,
            null
        )
        if (subtitle.isNotBlank()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (height * 0.038f).coerceAtLeast(24f)
                textAlign = Paint.Align.CENTER
                setShadowLayer(8f, 2f, 2f, Color.BLACK)
            }
            val maxWidth = width * 0.88f
            val words = subtitle.split(' ')
            var line = ""
            var lines = mutableListOf<String>()
            for (word in words) {
                val candidate = if (line.isBlank()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth) line = candidate else {
                    if (line.isNotBlank()) lines.add(line)
                    line = word
                }
            }
            if (line.isNotBlank()) lines.add(line)
            val lineHeight = paint.textSize * 1.25f
            val startY = height - 90f - (lines.size - 1) * lineHeight
            lines.forEachIndexed { index, value ->
                canvas.drawText(value, width / 2f, startY + index * lineHeight, paint)
            }
        }
        return frame
    }

    private fun rgbaToYuv(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val yuv = ByteArray(width * height * 3 / 2)
        var index = 0
        for (pixel in pixels) {
            val r = (pixel shr 16) and 0xff
            val g = (pixel shr 8) and 0xff
            val b = pixel and 0xff
            yuv[index++] = (16 + 66 * r / 100 + 129 * g / 100 + 25 * b / 100).coerceIn(16, 235).toByte()
        }
        val uvStart = width * height
        var uvIndex = uvStart
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val pixel = pixels[y * width + x]
                val r = (pixel shr 16) and 0xff
                val g = (pixel shr 8) and 0xff
                val b = pixel and 0xff
                yuv[uvIndex++] = (128 - 38 * r / 100 - 74 * g / 100 + 112 * b / 100).coerceIn(16, 240).toByte()
                yuv[uvIndex++] = (128 + 112 * r / 100 - 94 * g / 100 - 18 * b / 100).coerceIn(16, 240).toByte()
                x += 2
            }
            y += 2
        }
        return yuv
    }

    private class CancellationException : RuntimeException()
}
