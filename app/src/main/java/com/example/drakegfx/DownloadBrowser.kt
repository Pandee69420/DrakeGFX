package com.example.drakegfx

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.drakegfx.storage.BrowserRequest
import com.example.drakegfx.ui.theme.*
import java.net.URI

internal fun webAddress(raw: String?): URI? = runCatching {
    requireNotNull(raw)
    URI(raw).takeIf { it.scheme == "https" && !it.host.isNullOrBlank() && it.userInfo == null && '\\' !in raw }
}.getOrNull()

internal fun isSFileHost(host: String) = listOf("sfile.co", "sfile.mobi").any {
    host.equals(it, true) || host.endsWith(".$it", true)
}

internal fun zipCandidate(name: String, type: String?): Boolean =
    name.endsWith(".zip", true) || type?.substringBefore(';')?.lowercase() in
        setOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

/** No JS bridge, file picker, non-HTTPS handoff or access to local files. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun DownloadBrowser(
    source: Source, label: String, close: () -> Unit, download: (BrowserRequest) -> Unit
) {
    var browser by remember { mutableStateOf<WebView?>(null) }
    var domain by remember { mutableStateOf(source.host) }
    var notice by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Pair<String, BrowserRequest>?>(null) }
    var loading by remember { mutableStateOf(true) }
    val back = {
        val page = browser
        if (page != null && page.canGoBack()) page.goBack() else close()
    }
    Dialog(back, DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            Column(Modifier.safeDrawingPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(back) { Text("Back") }
                    Text(domain, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton({ browser?.reload() }) { Text("Reload") }
                    TextButton(close) { Text("Close") }
                }
                val hint = if (isSFileHost(source.host)) "Long-press the download button after the countdown."
                    else "Choose the matching ZIP on this page."
                val title = source.uploader?.let { "$label • Uploaded by $it" } ?: label
                Text(notice ?: "$title • $hint",
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    color = if (notice == null) Muted else MaterialTheme.colorScheme.error)
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                AndroidView(modifier = Modifier.fillMaxWidth().weight(1f), factory = { context ->
                    WebView(context).apply {
                        browser = this
                        settings.apply {
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            javaScriptEnabled = true
                            javaScriptCanOpenWindowsAutomatically = false
                            // Reject new windows instead of replacing the SFile page with a popup.
                            setSupportMultipleWindows(isSFileHost(source.host))
                            domStorageEnabled = true
                            safeBrowsingEnabled = true
                        }
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                                // Keep third-party ad frames and scripts out of the SFile download flow.
                                if (isSFileHost(source.host) && !isSFileHost(request.url.host.orEmpty())) {
                                    return WebResourceResponse("text/plain", "UTF-8", null)
                                }
                                return null
                            }
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val uri = webAddress(request.url.toString())
                                if (request.isForMainFrame && isSFileHost(source.host) &&
                                    (uri == null || !isSFileHost(uri.host))) {
                                    notice = "Blocked ${uri?.host ?: "an external link"}. Long-press the SFile download button to open its link."
                                    return true
                                }
                                if (uri == null && request.isForMainFrame) notice = "Only HTTPS pages are supported."
                                return uri == null
                            }
                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                domain = webAddress(url)?.host ?: source.host
                                loading = true
                                notice = null
                            }
                            override fun onPageFinished(view: WebView, url: String) {
                                loading = false
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) {
                                    loading = false
                                    notice = "Page unavailable. Reload or choose another source."
                                }
                            }
                        }
                        setDownloadListener { address, agent, disposition, mime, length ->
                            loading = false
                            val name = URLUtil.guessFileName(address, disposition, mime).substringBefore("&k=")
                            val uri = webAddress(address)
                            if (uri == null || (isSFileHost(source.host) && !isSFileHost(uri.host)) ||
                                !zipCandidate(name, mime) || length > 192L * 1024 * 1024) {
                                notice = "Choose an HTTPS ZIP download up to 192 MiB."
                            } else if (pending == null) {
                                val ref = webAddress(url)?.let { "https://${it.rawAuthority}/" }
                                pending = name to BrowserRequest(address, agent ?: settings.userAgentString, ref,
                                    CookieManager.getInstance().getCookie(address))
                            }
                        }
                        if (isSFileHost(source.host)) {
                            setOnLongClickListener {
                                val link = webAddress(hitTestResult.extra)
                                if (link != null && isSFileHost(link.host) && link.fragment == null) {
                                    loadUrl(link.toString())
                                    true
                                } else false
                            }
                        }
                        loadUrl(source.url)
                    }
                }, onRelease = { view ->
                    view.stopLoading()
                    view.setDownloadListener(null)
                    view.destroy()
                })
            }
        }
    }
    pending?.let { (name, request) ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("Save this ZIP?") },
            text = { Text("$label\n\n${URI(request.url).host}\n$name\n\nConfirm the file matches your selected skins.") },
            confirmButton = { TextButton({ pending = null; download(request) }) { Text("Save ZIP") } },
            dismissButton = { TextButton({ pending = null }) { Text("Cancel") } })
    }
}
