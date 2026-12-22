package com.omniai.app.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class WebResult(val title: String, val url: String, val snippet: String)

object WebSearch {
    fun search(query: String): List<WebResult> {
        require(query.isNotBlank()) { "Nhập từ khóa trước khi tìm web." }
        val url = URL("https://html.duckduckgo.com/html/?q=${URLEncoder.encode(query, "UTF-8")}")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 18_000
            setRequestProperty("User-Agent", "OmniAI/1.0 (Android; web search)")
            setRequestProperty("Accept", "text/html")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("Tìm kiếm web trả về HTTP $status.")
            val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(1_500_000) }
            val results = mutableListOf<WebResult>()
            val anchors = Regex(
                """<a\b[^>]*class=["'][^"']*\bresult__a\b[^"']*["'][^>]*href=["']([^"']+)["'][^>]*>([\s\S]*?)</a>""",
                RegexOption.IGNORE_CASE
            )
            val snippets = Regex(
                """<a\b[^>]*class=["'][^"']*\bresult__a\b[^"']*["'][\s\S]*?</a>[\s\S]*?<a\b[^>]*class=["'][^"']*\bresult__snippet\b[^"']*["'][^>]*>([\s\S]*?)</a>""",
                RegexOption.IGNORE_CASE
            ).findAll(html).map { cleanHtml(it.groupValues[1]) }.iterator()

            anchors.findAll(html).forEach { match ->
                val destination = unwrapSearchUrl(decodeHtml(match.groupValues[1]))
                val parsed = runCatching { URL(destination) }.getOrNull() ?: return@forEach
                if (parsed.protocol != "https" && parsed.protocol != "http") return@forEach
                if (parsed.host.endsWith("duckduckgo.com")) return@forEach
                val title = cleanHtml(match.groupValues[2])
                val snippet = if (snippets.hasNext()) snippets.next() else ""
                if (title.isNotBlank() && results.none { it.url == destination }) {
                    results += WebResult(title, destination, snippet)
                }
                if (results.size == MAX_RESULTS) return results
            }
            return results
        } finally {
            connection.disconnect()
        }
    }

    private fun unwrapSearchUrl(value: String): String {
        if (value.startsWith("//")) return "https:$value"
        val parsed = runCatching { URL(value) }.getOrNull() ?: return value
        if (!parsed.host.endsWith("duckduckgo.com")) return value
        val target = parsed.query.orEmpty().split('&')
            .firstOrNull { it.startsWith("uddg=") }
            ?.substringAfter("uddg=")
            ?: return value
        return java.net.URLDecoder.decode(target, "UTF-8")
    }

    private fun cleanHtml(value: String): String = decodeHtml(
        value.replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    )

    private fun decodeHtml(value: String): String = value
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")

    private const val MAX_RESULTS = 5
}
