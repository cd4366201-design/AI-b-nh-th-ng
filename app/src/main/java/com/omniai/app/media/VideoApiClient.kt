package com.omniai.app.media

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class VideoApiClient {
    fun create(
        endpoint: String,
        apiKey: String,
        model: String,
        prompt: String,
        durationSeconds: Int,
        ratio: String,
        style: String,
        imageDataUri: String? = null,
        cancelled: AtomicBoolean = AtomicBoolean(false),
        activeConnection: AtomicReference<HttpURLConnection?>? = null
    ): String {
        require(URL(endpoint).protocol == "https") { "Endpoint video phải dùng HTTPS." }
        check(!cancelled.get()) { "Đã hủy tạo video." }
        val body = JSONObject()
            .put("model", model)
            .put("prompt", prompt)
            .put("duration", durationSeconds)
            .put("ratio", ratio)
            .put("style", style)
            .put("image", imageDataUri)
            .toString()
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30_000
            readTimeout = 300_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        activeConnection?.set(connection)
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            check(!cancelled.get()) { "Đã hủy tạo video." }
            val status = connection.responseCode
            val response = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException("API video trả về HTTP $status: ${response.take(600)}")
            }
            val direct = findUrl(JSONObject(response))
            require(direct.isNotBlank()) { "API không trả về URL video trực tiếp." }
            return direct
        } finally {
            activeConnection?.compareAndSet(connection, null)
            connection.disconnect()
        }
    }

    fun download(
        urlValue: String,
        output: File,
        maxBytes: Long = MAX_VIDEO_BYTES,
        cancelled: AtomicBoolean = AtomicBoolean(false),
        activeConnection: AtomicReference<HttpURLConnection?>? = null
    ): File {
        val url = URL(urlValue)
        require(url.protocol == "https") { "URL video phải dùng HTTPS." }
        check(!cancelled.get()) { "Đã hủy tải video." }
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 30_000
            readTimeout = 60_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", "video/mp4, video/*, application/octet-stream")
        }
        activeConnection?.set(connection)
        try {
            val status = connection.responseCode
            require(status in 200..299) { "Không tải được video (HTTP $status)." }
            val contentType = connection.contentType.orEmpty().substringBefore(';').trim().lowercase()
            require(contentType.startsWith("video/") || contentType == "application/octet-stream") {
                "Máy chủ không trả về tệp video."
            }
            val declaredLength = connection.contentLengthLong
            require(declaredLength <= maxBytes || declaredLength < 0) { "Video vượt quá giới hạn 500 MB." }
            output.parentFile?.mkdirs()
            var total = 0L
            try {
                connection.inputStream.use { input ->
                    FileOutputStream(output).use { target ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            check(!cancelled.get()) { "Đã hủy tải video." }
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            require(total <= maxBytes) { "Video vượt quá giới hạn 500 MB." }
                            target.write(buffer, 0, read)
                        }
                    }
                }
                check(!cancelled.get()) { "Đã hủy tải video." }
                require(total >= 12) { "Tệp video trả về không hợp lệ." }
                val header = ByteArray(12)
                output.inputStream().use { input ->
                    require(input.read(header) == header.size) { "Không đọc được header MP4." }
                }
                require(String(header, 4, 4, Charsets.US_ASCII) == "ftyp") {
                    "Tệp tải về không phải MP4."
                }
                return output
            } catch (e: Exception) {
                output.delete()
                throw e
            }
        } finally {
            activeConnection?.compareAndSet(connection, null)
            connection.disconnect()
        }
    }

    private fun findUrl(value: Any?): String = when (value) {
        is JSONObject -> {
            val keys = value.keys()
            var result = ""
            while (keys.hasNext() && result.isBlank()) {
                val key = keys.next()
                val child = value.opt(key)
                if (key.lowercase() in setOf("url", "video_url", "download_url", "video", "mp4")) {
                    result = findUrl(child)
                } else if (child is JSONObject || child is JSONArray) {
                    result = findUrl(child)
                }
            }
            result
        }
        is JSONArray -> {
            var result = ""
            for (index in 0 until value.length()) {
                result = findUrl(value.opt(index))
                if (result.isNotBlank()) break
            }
            result
        }
        is String -> value.takeIf {
            runCatching { URL(it).protocol == "https" }.getOrDefault(false)
        }.orEmpty()
        else -> ""
    }

    private companion object {
        const val MAX_VIDEO_BYTES = 500L * 1024 * 1024
    }
}
