package com.omniai.app.media

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class VideoApiClient {
    fun create(
        endpoint: String,
        apiKey: String,
        model: String,
        prompt: String,
        durationSeconds: Int,
        ratio: String,
        style: String
    ): String {
        require(endpoint.startsWith("https://")) { "Endpoint video phải dùng HTTPS." }
        val body = JSONObject()
            .put("model", model)
            .put("prompt", prompt)
            .put("duration", durationSeconds)
            .put("ratio", ratio)
            .put("style", style)
            .toString()
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30_000
            readTimeout = 300_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val response = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw IllegalStateException("API video trả về HTTP $status: ${response.take(600)}")
            val json = JSONObject(response)
            val direct = findUrl(json)
            require(direct.isNotBlank()) { "API không trả về URL hoặc dữ liệu video." }
            return direct
        } finally {
            connection.disconnect()
        }
    }

    private fun findUrl(value: Any?): String {
        return when (value) {
            is JSONObject -> {
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key.lowercase().contains("url") || key.lowercase() in setOf("video", "mp4")) {
                        val found = findUrl(value.opt(key))
                        if (found.isNotBlank()) return found
                    }
                    val found = findUrl(value.opt(key))
                    if (found.isNotBlank()) return found
                }
                ""
            }
            is JSONArray -> {
                for (i in 0 until value.length()) {
                    val found = findUrl(value.opt(i))
                    if (found.isNotBlank()) return found
                }
                ""
            }
            is String -> if (value.startsWith("https://") || value.startsWith("http://")) value else ""
            else -> ""
        }
    }
}
