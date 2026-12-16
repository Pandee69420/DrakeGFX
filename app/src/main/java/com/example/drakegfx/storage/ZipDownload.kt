package com.example.drakegfx.storage

import java.io.FilterInputStream
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal data class BrowserRequest(val url: String, val agent: String, val referer: String?, val cookie: String?)

/** Replay only the download request. Session headers never follow a cross-origin redirect. */
internal fun downloadZip(
    address: String, progress: Progress, browser: BrowserRequest? = null,
    consume: (InputStream) -> List<String>
): List<String> {
    var url = URL(address)
    var session = browser
    repeat(6) {
        require(url.protocol == "https" && url.userInfo == null) { "Unsafe download redirect" }
        val connection = (url.openConnection() as HttpsURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 45000
            instanceFollowRedirects = false
            setRequestProperty("Accept-Encoding", "identity")
            session?.let { request ->
                setRequestProperty("User-Agent", request.agent)
                request.cookie?.let { setRequestProperty("Cookie", it) }
                request.referer?.let { setRequestProperty("Referer", it) }
            }
        }
        try {
            val code = connection.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val next = URL(url, checkNotNull(connection.getHeaderField("Location")))
                if (next.authority != url.authority) session = null
                url = next
                return@repeat
            }
            check(code == 200) { "Download failed (HTTP $code). Try another source." }
            check(!connection.contentType.orEmpty().startsWith("text/", true)) { "Expected a ZIP, received a page" }
            val length = connection.contentLengthLong
            require(length <= 192L * 1024 * 1024) { "ZIP exceeds 192 MiB" }
            val stream = object : FilterInputStream(connection.inputStream) {
                var bytes = 0
                override fun read(buffer: ByteArray, offset: Int, count: Int): Int {
                    val n = super.read(buffer, offset, count)
                    if (n > 0) {
                        bytes += n
                        progress(bytes, length.toInt(), "${bytes / 1024} KiB received")
                    } else if (n == -1) {
                        check(length < 0 || bytes.toLong() == length) { "Incomplete download" }
                    }
                    return n
                }
            }
            return stream.use(consume)
        } finally {
            connection.disconnect()
        }
    }
    error("Too many redirects")
}
