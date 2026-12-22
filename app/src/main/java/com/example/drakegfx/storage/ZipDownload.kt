package com.example.drakegfx.storage

import java.io.FilterInputStream
import java.io.InputStream
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal data class BrowserRequest(val url: String, val agent: String, val referer: String?, val cookie: String?)

internal class DownloadCancelled : IOException("Download cancelled")

/** One transfer, including redirects. Accept cancellation only until EOF hands the ZIP to verification. */
internal class DownloadControl {
    @Volatile private var cancelled = false
    private var finished = false
    private var disconnect: () -> Unit = {}

    fun checkActive() {
        if (cancelled) throw DownloadCancelled()
    }

    @Synchronized fun attach(close: () -> Unit) {
        checkActive()
        disconnect = close
    }

    @Synchronized fun detach() {
        disconnect = {}
    }

    // Capture the current connection so the caller can interrupt blocking I/O off the UI thread.
    @Synchronized fun requestCancel(): (() -> Unit)? {
        if (finished || cancelled) return null
        cancelled = true
        return disconnect
    }

    @Synchronized fun finish() {
        checkActive()
        finished = true
    }
}

internal class DownloadStream(
    input: InputStream, private val total: Int, private val control: DownloadControl = DownloadControl(),
    private val progress: Progress
) : FilterInputStream(input) {
    private var bytes = 0

    override fun read(): Int {
        control.checkActive()
        val byte = super.read()
        record(if (byte < 0) -1 else 1)
        return byte
    }

    override fun read(buffer: ByteArray, offset: Int, count: Int): Int {
        control.checkActive()
        val n = super.read(buffer, offset, count)
        record(n)
        return n
    }

    private fun record(n: Int) {
        control.checkActive()
        if (n > 0) {
            bytes += n
            progress(ProgressUpdate(Stage.DOWNLOAD, bytes, total))
        } else if (n == -1) {
            check(total < 0 || bytes == total) { "Incomplete download" }
            control.finish()
            progress(ProgressUpdate(Stage.VERIFY, 0, 0))
        }
    }
}

/** Replay only the download request. Session headers never follow a cross-origin redirect. */
internal fun downloadZip(
    address: String, progress: Progress, browser: BrowserRequest? = null,
    control: DownloadControl = DownloadControl(), consume: (InputStream) -> List<String>
): List<String> {
    var url = URL(address)
    var session = browser
    progress(ProgressUpdate(Stage.DOWNLOAD, 0, -1))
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
            control.attach(connection::disconnect)
            val code = connection.responseCode
            control.checkActive()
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
            progress(ProgressUpdate(Stage.DOWNLOAD, 0, length.toInt()))
            control.checkActive()
            return DownloadStream(connection.inputStream, length.toInt(), control, progress).use(consume)
        } catch (e: IOException) {
            // Disconnecting a stalled request may throw before the next stream read.
            control.checkActive()
            throw e
        } finally {
            control.detach()
            connection.disconnect()
        }
    }
    error("Too many redirects")
}
