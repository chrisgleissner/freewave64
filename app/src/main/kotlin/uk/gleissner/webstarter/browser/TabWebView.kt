package uk.gleissner.webstarter.browser

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.webkit.*

/** Events a tab reports to its owner. */
internal interface TabHost {
    fun pageStarted(tab: WebView, url: String)
    fun pageFailed(tab: WebView, url: String, message: String)
    /** Returns true when the WebView must not load [url] itself. */
    fun linkRequested(tab: WebView, url: String): Boolean
    fun pageChanged(tab: WebView)
    fun pageFinished(tab: WebView, url: String)
    fun videoShown(tab: WebView, view: View, callback: WebChromeClient.CustomViewCallback)
    fun videoHidden(tab: WebView)
    fun downloadRequested(url: String, disposition: String?, mime: String?)
}

internal fun createTabWebView(context: Context, host: TabHost): WebView {
    val tab = WebView(context)
    tab.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        builtInZoomControls = true
        displayZoomControls = false
        useWideViewPort = true
        loadWithOverviewMode = true
    }
    tab.webViewClient = object : WebViewClient() {
        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) = host.pageStarted(view, url)

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) host.pageFailed(view, request.url.toString(), describeError(error.errorCode))
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (request.isForMainFrame && response.statusCode >= 500)
                host.pageFailed(view, request.url.toString(), "The website reported a server error (${response.statusCode}).")
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
            request.isForMainFrame && host.linkRequested(view, request.url.toString())

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = host.pageChanged(view)

        override fun onPageFinished(view: WebView, url: String) = host.pageFinished(view, url)
    }
    tab.webChromeClient = object : WebChromeClient() {
        override fun onShowCustomView(view: View, callback: CustomViewCallback) = host.videoShown(tab, view, callback)
        override fun onHideCustomView() = host.videoHidden(tab)
        override fun onProgressChanged(view: WebView, progress: Int) = host.pageChanged(view)
    }
    tab.setDownloadListener { link, _, disposition, mime, _ -> host.downloadRequested(link, disposition, mime) }
    return tab
}

private fun describeError(code: Int) = when (code) {
    WebViewClient.ERROR_HOST_LOOKUP -> "Could not find this website. Check the address and your network settings."
    WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> "Could not establish a secure connection. Check the device clock and try again."
    WebViewClient.ERROR_CONNECT, WebViewClient.ERROR_IO -> "Could not connect to this website. Check your network connection."
    WebViewClient.ERROR_TIMEOUT -> "The website took too long to respond."
    else -> "This page could not be loaded."
}
