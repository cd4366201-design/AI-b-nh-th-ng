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
import android.media.Image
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
        require(width >= 2 && height >= 2 && width % 2 == 0 && height % 2 == 0) {
            "Kích thước video phải là số chẵn."
        }

        val fps = 12
        val totalFrames = durationSeconds * fps
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, width * height * 3)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        val frameSources = mutableListOf<Bitmap>()
        var completed = false
        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val activeMuxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            imageUris.forEach { uri ->
                val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                } ?: throw IllegalArgumentException("Không thể đọc một trong các ảnh.")
                frameSources += bitmap
            }
            encoder.start()
            var frameIndex = 0

            fun drainOutput(timeoutUs: Long): Boolean {
                val outputIndex = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = activeMuxer.addTrack(encoder.outputFormat)
                            activeMuxer.start()
                            muxerStarted = true
                        }
                    }
                    outputIndex >= 0 -> {
                        val encoded = encoder.getOutputBuffer(outputIndex)
                        if (encoded != null && bufferInfo.size > 0) {
                            check(muxerStarted) { "Định dạng đầu ra video chưa được cấu hình." }
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            activeMuxer.writeSampleData(trackIndex, encoded, bufferInfo)
                        }
                        val endOfStream = bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        encoder.releaseOutputBuffer(outputIndex, false)
                        return endOfStream
                    }
                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    outputIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> Unit
                    else -> throw IllegalStateException("Bộ mã hóa trả về trạng thái không hợp lệ: $outputIndex")
                }
                return false
            }

            while (frameIndex < totalFrames) {
                if (cancelled.get()) throw CancellationException()
                val inputIndex = encoder.dequeueInputBuffer(10_000)
                if (inputIndex >= 0) {
                    val source = frameSources[(frameIndex * frameSources.size / totalFrames).coerceIn(0, frameSources.size - 1)]
                    val frame = composeFrame(source, width, height, subtitle)
                    try {
                        val inputImage = encoder.getInputImage(inputIndex)
                            ?: throw IllegalStateException("Thiết bị không hỗ trợ đầu vào YUV flexible.")
                        inputImage.use { writeYuvImage(frame, it) }
                        val presentationTimeUs = frameIndex * 1_000_000L / fps
                        encoder.queueInputBuffer(inputIndex, 0, width * height * 3 / 2, presentationTimeUs, 0)
                    } finally {
                        if (!frame.isRecycled) frame.recycle()
                    }
                    frameIndex++
                    progress(frameIndex.toFloat() / totalFrames)
                }
                if (drainOutput(10_000)) throw IllegalStateException("Bộ mã hóa kết thúc trước khi nhận đủ khung hình.")
            }

            var eosQueued = false
            var eosReceived = false
            var idleCycles = 0
            while (!eosReceived) {
                if (cancelled.get()) throw CancellationException()
                if (!eosQueued) {
                    val endIndex = encoder.dequeueInputBuffer(10_000)
                    if (endIndex >= 0) {
                        encoder.queueInputBuffer(
                            endIndex,
                            0,
                            0,
                            frameIndex * 1_000_000L / fps,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                        eosQueued = true
                    } else if (drainOutput(10_000)) {
                        eosReceived = true
                    }
                }
                if (eosQueued) eosReceived = drainOutput(10_000)
                idleCycles = if (eosReceived) 0 else idleCycles + 1
                check(idleCycles < 60) { "Hết thời gian chờ bộ mã hóa video." }
            }
            check(muxerStarted) { "Bộ mã hóa không tạo được track video." }
            progress(1f)
            completed = true
        } finally {
            frameSources.forEach { if (!it.isRecycled) it.recycle() }
            try {
                encoder.stop()
            } catch (_: Exception) {
            }
            encoder.release()
            try {
                if (muxerStarted) muxer?.stop()
            } catch (_: Exception) {
            }
            muxer?.release()
            if (!completed) output.delete()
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
        val scaled = Bitmap.createScaledBitmap(source, drawnWidth, drawnHeight, true)
        canvas.drawBitmap(scaled, x, y, null)
        if (scaled !== source && !scaled.isRecycled) scaled.recycle()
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

    private fun writeYuvImage(bitmap: Bitmap, image: Image) {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val planes = image.planes
        require(planes.size == 3) { "Định dạng YUV đầu vào không hợp lệ." }
        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = pixels[y * width + x]
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                putPlaneSample(planes[0], x, y, (16 + 66 * r / 100 + 129 * g / 100 + 25 * b / 100).coerceIn(16, 235))
            }
        }
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                var red = 0
                var green = 0
                var blue = 0
                for (dy in 0..1) for (dx in 0..1) {
                    val pixel = pixels[(y + dy) * width + x + dx]
                    red += Color.red(pixel)
                    green += Color.green(pixel)
                    blue += Color.blue(pixel)
                }
                val r = red / 4
                val g = green / 4
                val b = blue / 4
                putPlaneSample(planes[1], x / 2, y / 2, (128 - 38 * r / 100 - 74 * g / 100 + 112 * b / 100).coerceIn(16, 240))
                putPlaneSample(planes[2], x / 2, y / 2, (128 + 112 * r / 100 - 94 * g / 100 - 18 * b / 100).coerceIn(16, 240))
                x += 2
            }
            y += 2
        }
    }

    private fun putPlaneSample(plane: Image.Plane, x: Int, y: Int, value: Int) {
        val index = y * plane.rowStride + x * plane.pixelStride
        plane.buffer.put(index, value.toByte())
    }

    private class CancellationException : RuntimeException()
}
