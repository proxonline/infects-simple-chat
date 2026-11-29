package com.example.util

import com.example.data.model.LinkPreviewData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

object LinkPreviewFetcher {
    private val titleMetaRegex = Regex(
        """<meta[^>]+(?:property|name)=["'](?:og:title|twitter:title)["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val descMetaRegex = Regex(
        """<meta[^>]+(?:property|name)=["'](?:og:description|description|twitter:description)["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val imageMetaRegex = Regex(
        """<meta[^>]+(?:property|name)=["'](?:og:image|twitter:image)["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val siteMetaRegex = Regex(
        """<meta[^>]+property=["']og:site_name["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val htmlTitleRegex = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)

    suspend fun fetchPreview(rawUrl: String): LinkPreviewData? = withContext(Dispatchers.IO) {
        try {
            val uri = URI(rawUrl)
            if (uri.scheme != "http" && uri.scheme != "https") return@withContext null
            val host = uri.host ?: return@withContext null

            val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SimpleChatPreview/1.0")
            }
            val html = try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader().use { reader ->
                        val buffer = CharArray(32768)
                        val count = reader.read(buffer)
                        if (count > 0) String(buffer, 0, count) else ""
                    }
                } else {
                    ""
                }
            } finally {
                conn.disconnect()
            }

            val title = titleMetaRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
                ?: htmlTitleRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
                ?: host
            val desc = descMetaRegex.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val image = imageMetaRegex.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val siteName = siteMetaRegex.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                .ifBlank { host }

            LinkPreviewData(
                url = rawUrl,
                title = title.take(140),
                description = desc.take(260),
                image = image.take(1024),
                siteName = siteName.take(80),
            )
        } catch (_: Exception) {
            null
        }
    }
}
