package uk.gleissner.webstarter

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.*
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.*
import android.widget.*
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.IdentityHashMap
import java.util.Locale
import kotlin.math.roundToInt
import org.json.JSONArray

class Main : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var offlineVoice: OfflineVoice
    private lateinit var updates: Updates
    private lateinit var sites: Array<Array<String>>
    private lateinit var address: EditText
    private lateinit var toolbar: LinearLayout
    private lateinit var top: LinearLayout
    private lateinit var page: FrameLayout
    private lateinit var progress: ProgressBar
    private lateinit var reload: Button
    private lateinit var tabCount: Button
    private lateinit var start: ScrollView
    private lateinit var speak: Button
    private lateinit var web: WebView
    private val tabs = mutableListOf<WebView>()
    private val failures = IdentityHashMap<WebView, PageFailure>()
    private var errorPanel: LinearLayout? = null
    private var fullscreenActive = false
    private var video: View? = null
    private var videoCallback: WebChromeClient.CustomViewCallback? = null
    private var handsFreeStatus: Button? = null
    private var beforeVideoFullscreen = false
    private var pendingAutoplay: String? = null
    private data class VideoRequest(val tab: WebView, val query: String)
    private var requestedVideo: VideoRequest? = null
    private var reader: TextToSpeech? = null
    private var readerReady = false

    private data class PageFailure(val url: String, val message: String)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        prefs = getPreferences(0)
        offlineVoice = OfflineVoice(this)
        updates = Updates(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(SURFACE)
            setOnApplyWindowInsetsListener { view, insets ->
                @Suppress("DEPRECATION")
                view.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
                insets
            }
        }
        top = row(root)
        address = EditText(this).apply {
            textSize = 16f
            setSingleLine()
            setSelectAllOnFocus(true)
            hint = "Search or enter address"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnClickListener { selectAll() }
            setOnEditorActionListener { _, action, event ->
                val go = action == EditorInfo.IME_ACTION_GO || event?.keyCode == KeyEvent.KEYCODE_ENTER
                if (go && (event == null || event.action == KeyEvent.ACTION_DOWN)) go()
                go
            }
        }
        top.addView(address, LinearLayout.LayoutParams(0, dp(44), 6f))
        key(top, "Go", "Navigate", ::go)
        key(top, "", "Offline voice search", ::startVoice).apply {
            setCompoundDrawablesWithIntrinsicBounds(0, microphone(), 0, 0)
            setPadding(0, dp(9), 0, 0)
            tooltipText = "Offline voice"
        }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        root.addView(progress, -1, dp(3))
        page = FrameLayout(this)
        root.addView(page, LinearLayout.LayoutParams(-1, 0, 1f))
        toolbar = row(root)
        key(toolbar, "←", "Back", ::back)
        key(toolbar, "→", "Forward") {
            if (atHome() && web.url != null) reveal() else if (web.canGoForward()) web.goForward()
        }
        reload = key(toolbar, "↻", "Reload or stop") {
            val failure = failures[web]
            when {
                atHome() -> home()
                failure != null -> load(failure.url)
                web.progress < 100 -> web.stopLoading()
                else -> web.reload()
            }
        }
        key(toolbar, "⌂", "Home") {
            val url = prefs.getString("homepage", null)
            if (valid(url)) load(url) else home()
        }.setOnLongClickListener { home(); true }
        tabCount = key(toolbar, "1", "Tabs", ::tabMenu)
        key(toolbar, "⋮", "Menu", ::menu)
        setContentView(root)
        val bundled = readSites(assets.open("sites.txt"))
        sites = runCatching { Sites.parse(prefs.getString("sites", null) ?: bundled) }
            .getOrElse { Sites.parse(bundled) }
        createHome()
        restoreSession()
    }

    private fun dp(n: Int) = (resources.displayMetrics.density * n).roundToInt()
    private fun microphone() = resources.getIdentifier("microphone", "drawable", packageName)
    private fun keyboard() = getSystemService(InputMethodManager::class.java)
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun row(parent: LinearLayout) = LinearLayout(this).apply {
        isBaselineAligned = false
        parent.addView(this, -1, -2)
    }

    private fun key(row: LinearLayout, title: String, label: String, action: () -> Unit) =
        Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = title
            textSize = 18f
            contentDescription = label
            setTextColor(0xff93f5ea.toInt())
            setPadding(0, 0, 0, 0)
            setOnClickListener { action() }
            row.addView(this, LinearLayout.LayoutParams(0, dp(44), 1f))
        }

    private fun createHome() {
        start = ScrollView(this).apply { setBackgroundColor(SURFACE); isFocusableInTouchMode = true }
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), 0, dp(6), dp(4))
        }
        start.addView(grid)
        speak = Button(this).apply {
            isAllCaps = false
            text = "Speak to open or search"
            textSize = 17f
            val icon = getDrawable(microphone())?.mutate()?.apply { setTint(0xff112436.toInt()) }
            setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null)
            compoundDrawablePadding = dp(8)
            setPadding(dp(18), 0, dp(18), 0)
            setTextColor(0xff112436.toInt())
            backgroundTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
                intArrayOf(0xff9bf2e0.toInt(), 0xff60bcb7.toInt()))
            contentDescription = "Speak to search offline. Hold to choose language."
            setOnClickListener { startVoice() }
            setOnLongClickListener { voiceSettings(); true }
        }
        grid.addView(speak, -1, dp(58))
        val search = row(grid)
        key(search, "Google", "Search Google") { quickSearch(1) }
        key(search, "DuckDuckGo", "Search DuckDuckGo") { quickSearch(0) }

        var column = 0
        var category = ""
        var currentRow: LinearLayout? = null
        for ((i, site) in sites.withIndex()) {
            if (site[2] != category) {
                category = site[2]
                column = 0
                if (category.isNotEmpty()) grid.addView(TextView(this).apply {
                    text = category
                    setTextColor(0xffa8b7f3.toInt())
                    setPadding(dp(5), dp(8), 0, 0)
                })
            }
            if (column++ % 2 == 0) currentRow = row(grid)
            val button = Button(this).apply {
                isAllCaps = false
                textSize = 15f
                text = if (site[3].isEmpty()) site[0] else "${site[3]} ${site[0]}"
                setTextColor(0xfff3fbff.toInt())
                setPadding(0, 0, 0, 0)
                backgroundTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_focused), intArrayOf()),
                    intArrayOf(0xff368880.toInt(), 0xff347f85.toInt(), if (i < 6) 0xff20515c.toInt() else 0xff203c53.toInt()))
                setOnClickListener { load(site[1]) }
            }
            currentRow?.addView(button, LinearLayout.LayoutParams(0, dp(51), 1f))
        }
    }

    private fun atHome() = web.tag == true

    private fun home() {
        web.tag = true
        updateError()
        start.visibility = View.VISIBLE
        start.bringToFront()
        start.scrollTo(0, 0)
        handsFreeStatus?.bringToFront()
        speak.requestFocus()
        address.clearFocus()
        address.setText("")
        progress.visibility = View.INVISIBLE
    }

    private fun reveal() {
        web.tag = null
        start.visibility = View.GONE
        web.requestFocus()
        updateError()
        refresh()
    }

    private fun back() {
        when {
            atHome() && web.url != null -> reveal()
            web.canGoBack() -> web.goBack()
            !atHome() -> home()
        }
    }

    private fun valid(url: String?): Boolean {
        if (url.isNullOrEmpty() || '\\' in url) return false
        val uri = Uri.parse(url)
        return uri.scheme?.lowercase(Locale.ROOT) in listOf("http", "https") &&
            !uri.host.isNullOrEmpty() && uri.userInfo == null
    }

    private fun quickSearch(engine: Int) {
        val query = address.text.toString().trim()
        if (query.isNotEmpty()) load(SEARCH_URLS[engine] + Uri.encode(query))
        else {
            address.requestFocus()
            keyboard().showSoftInput(address, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun go() {
        val text = address.text.toString().trim()
        if (text.isEmpty()) return
        load(when {
            valid(text) -> text
            android.util.Patterns.WEB_URL.matcher(text).matches() && valid("https://$text") -> "https://$text"
            else -> SEARCH_URLS[prefs.getInt("search", 0).coerceIn(0, SEARCH_URLS.lastIndex)] + Uri.encode(text)
        })
    }

    private fun load(url: String?, autoplay: Boolean = false, matchVideo: String? = null) {
        if (!valid(url)) return
        val request = requireNotNull(url)
        val target = VideoLinks.id(request)?.let { VideoLinks.player(it) } ?: request
        failures.remove(web)
        reveal()
        keyboard().hideSoftInputFromWindow(address.windowToken, 0)
        address.setText(target)
        requestedVideo = matchVideo?.let { VideoRequest(web, it) }
        pendingAutoplay = target.takeIf { autoplay && VideoLinks.isAutoplay(it) }
        web.settings.mediaPlaybackRequiresUserGesture = pendingAutoplay == null
        web.loadUrl(target)
    }

    private fun refresh() {
        if (atHome()) return
        if (!address.hasFocus()) {
            address.setText(failures[web]?.url ?: web.url)
            address.setSelection(0)
        }
        progress.progress = web.progress
        reload.text = if (web.progress < 100) "×" else "↻"
        progress.visibility = if (web.progress < 100) View.VISIBLE else View.INVISIBLE
    }

    private fun attach(tab: WebView) {
        page.removeAllViews()
        web = tab
        page.addView(tab, -1, -1)
        page.addView(start, -1, -1)
        handsFreeStatus?.let { page.addView(it, handsFreeLayout()) }
        if (atHome()) home() else reveal()
        tabCount.text = "▣ ${tabs.size}"
    }

    private fun newTab(url: String?) {
        if (tabs.size >= 8) { toast("Close a tab before opening another."); return }
        val tab = WebView(this)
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
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                if (view === web) {
                    view.settings.mediaPlaybackRequiresUserGesture = pendingAutoplay != url
                    if (pendingAutoplay != url) pendingAutoplay = null
                    if (failures.remove(view) != null) updateError()
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) recordFailure(view, request.url.toString(), describeError(error.errorCode))
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame && response.statusCode >= 500)
                    recordFailure(view, request.url.toString(), "The website reported a server error (${response.statusCode}).")
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val url = request.url.toString()
                val id = VideoLinks.id(url)
                if (id != null && view === web) { load(VideoLinks.player(id)); return true }
                return !valid(url)
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                if (view === web) refresh()
            }
            override fun onPageFinished(view: WebView, url: String) {
                if (view !== web) return
                refresh()
                val request = requestedVideo ?: return
                if (request.tab === view && VideoLinks.searchQuery(url) == request.query) {
                    view.postDelayed({
                        if (requestedVideo === request && view === web &&
                            VideoLinks.searchQuery(view.url) == request.query) {
                            requestedVideo = null
                            playFirstVideo(request.query)
                        }
                    }, 700)
                }
            }
        }
        tab.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (tab !== web || video != null) { callback.onCustomViewHidden(); return }
                beforeVideoFullscreen = fullscreenActive
                video = view
                videoCallback = callback
                page.addView(view, -1, -1)
                handsFreeStatus?.bringToFront()
                setFullscreen(true)
                view.requestFocus()
            }
            override fun onHideCustomView() { if (tab === web) hideVideo() }
            override fun onProgressChanged(view: WebView, progress: Int) { if (view === web) refresh() }
        }
        tab.setDownloadListener { link, _, disposition, mime, _ -> download(link, disposition, mime) }
        tabs.add(tab)
        attach(tab)
        if (url != null) load(url) else home()
    }

    private fun restoreSession() {
        val urls = (prefs.getString("session", "") ?: "").split('\n').take(8)
        urls.forEach { newTab(it.takeIf(::valid)) }
        attach(tabs[prefs.getInt("selectedTab", 0).coerceIn(tabs.indices)])
    }

    private fun updateError() {
        errorPanel?.let(page::removeView)
        errorPanel = null
        val failure = failures[web] ?: return
        if (atHome()) return
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = dp(12)
            setPadding(padding, padding, padding, padding)
            setBackgroundColor(SURFACE)
        }
        panel.addView(TextView(this).apply {
            text = failure.message
            textSize = 16f
            setTextColor(0xfff3fbff.toInt())
        })
        val actions = row(panel)
        val retry = key(actions, "Retry", "Retry page") { load(failure.url) }
        key(actions, "Edit", "Edit address") {
            address.setText(failure.url)
            address.requestFocus()
            address.selectAll()
        }
        key(actions, "Home", "Home", ::home)
        page.addView(panel, -1, -1)
        errorPanel = panel
        retry.requestFocus()
    }

    private fun recordFailure(view: WebView, url: String, message: String) {
        if (!valid(url)) return
        failures[view] = PageFailure(url, message)
        if (view === web && !atHome()) { updateError(); refresh() }
    }

    private fun describeError(code: Int) = when (code) {
        WebViewClient.ERROR_HOST_LOOKUP -> "Could not find this website. Check the address and your network settings."
        WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> "Could not establish a secure connection. Check the device clock and try again."
        WebViewClient.ERROR_CONNECT, WebViewClient.ERROR_IO -> "Could not connect to this website. Check your network connection."
        WebViewClient.ERROR_TIMEOUT -> "The website took too long to respond."
        else -> "This page could not be loaded."
    }

    override fun onResume() { super.onResume(); offlineVoice.resume() }

    override fun onPause() {
        offlineVoice.pause()
        val saved = tabs.joinToString("\n") { tab -> tab.url?.takeIf { tab.tag != true && valid(it) }.orEmpty() }
        prefs.edit().putString("session", saved).putInt("selectedTab", tabs.indexOf(web)).apply()
        reader?.stop()
        hideVideo()
        super.onPause()
    }

    override fun onDestroy() {
        offlineVoice.destroy()
        reader?.shutdown()
        page.removeAllViews()
        tabs.forEach(WebView::destroy)
        super.onDestroy()
    }

    private fun hideVideo() {
        val view = video ?: return
        page.removeView(view)
        video = null
        val callback = videoCallback
        videoCallback = null
        callback?.onCustomViewHidden()
        setFullscreen(beforeVideoFullscreen)
    }

    private fun setFullscreen(enabled: Boolean) {
        fullscreenActive = enabled
        top.visibility = if (enabled) View.GONE else View.VISIBLE
        toolbar.visibility = top.visibility
        if (enabled) web.requestFocus()
    }

    override fun onBackPressed() {
        when {
            video != null -> hideVideo()
            fullscreenActive -> setFullscreen(false)
            address.hasFocus() -> if (atHome()) home() else { web.requestFocus(); refresh() }
            !atHome() -> back()
            tabs.size > 1 -> closeTab()
            else -> super.onBackPressed()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val key = event.keyCode
            if (key == KeyEvent.KEYCODE_SEARCH) { startVoice(); return true }
            if (atHome() && !address.hasFocus() && key in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) {
                sites.getOrNull(key - KeyEvent.KEYCODE_1)?.let { load(it[1]); return true }
            }
            if (event.isCtrlPressed && key == KeyEvent.KEYCODE_L) {
                setFullscreen(false)
                address.requestFocus()
                address.selectAll()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun startVoice() {
        if (offlineVoice.handsFreeActive()) { offlineVoice.stopHandsFree(); return }
        keyboard().hideSoftInputFromWindow(address.windowToken, 0)
        offlineVoice.select(prefs.getInt("offlineLanguage", 0).coerceIn(OfflineVoice.LANGUAGES.indices))
    }

    private fun handsFreeLayout() = FrameLayout.LayoutParams(-2, dp(44), Gravity.TOP or Gravity.END)

    internal fun showHandsFree(status: String?) {
        if (status == null) {
            handsFreeStatus?.let(page::removeView)
            handsFreeStatus = null
            return
        }
        val existing = handsFreeStatus
        if (existing != null) {
            existing.text = status
            existing.bringToFront()
            return
        }
        handsFreeStatus = Button(this).apply {
            isAllCaps = false
            text = status
            textSize = 13f
            contentDescription = "Stop hands-free microphone"
            setTextColor(0xff112436.toInt())
            backgroundTintList = ColorStateList.valueOf(0xff9bf2e0.toInt())
            setOnClickListener { offlineVoice.stopHandsFree() }
            page.addView(this, handsFreeLayout())
        }
    }

    private fun handsFreeSettings() {
        if (offlineVoice.handsFreeActive()) { offlineVoice.stopHandsFree(); return }
        AlertDialog.Builder(this).setTitle("Hands-free session")
            .setMessage("The microphone stays on in FreeWave for up to five minutes. Say “FreeWave” followed by your request. Audio stays on this device. Say “FreeWave stop listening” or tap Stop to end.")
            .setPositiveButton("Start") { _, _ -> offlineVoice.startHandsFree() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun voiceSettings() {
        AlertDialog.Builder(this).setTitle("Offline voice language")
            .setSingleChoiceItems(OfflineVoice.LANGUAGES, prefs.getInt("offlineLanguage", 0)) { dialog, choice ->
                prefs.edit().putInt("offlineLanguage", choice).apply()
                dialog.dismiss()
                toast("Voice language: ${OfflineVoice.LANGUAGES[choice]}")
            }.setNegativeButton("Cancel", null).show()
    }

    internal fun finishVoice(phrase: String, editFirst: Boolean) {
        setFullscreen(false)
        val match = VoiceQuery.shortcut(phrase, sites)
        val query = VoiceQuery.spokenAddress(VoiceQuery.query(phrase))
        if (query.isEmpty()) return
        val videoSearch = VideoLinks.spokenSearch(phrase)
        val videoToPlay = VideoLinks.playQuery(phrase) ?: query.takeIf {
            (VideoLinks.isPlayerPage(web.url) || VideoLinks.isSearchPage(web.url)) && !atHome()
        }
        when {
            editFirst -> {
                val review = match ?: query
                address.requestFocus()
                address.setText(review)
                address.setSelection(review.length)
            }
            match != null -> load(match)
            VideoLinks.isPlayFirst(phrase) -> playFirstVideo()
            videoToPlay != null -> load(VideoLinks.search(videoToPlay), matchVideo = videoToPlay)
            videoSearch != null -> load(VideoLinks.search(videoSearch))
            else -> { address.setText(query); go() }
        }
    }

    private fun playFirstVideo(query: String? = null) {
        val tab = web
        if (atHome() || !VideoLinks.isSearchPage(tab.url)) {
            toast("Search for videos before asking to play a result.")
            return
        }
        val script = """JSON.stringify(Array.from(
            document.querySelectorAll('a[href], [data-url]')
        ).slice(0,300).map(a=>[a.href || a.getAttribute('data-url') || '',
            [a.innerText, a.getAttribute('aria-label'), a.getAttribute('title')].filter(Boolean).join(' ')]))"""
        tab.evaluateJavascript(script) { encoded ->
            if (tab !== web || !hasWindowFocus()) return@evaluateJavascript
            val id = runCatching {
                val entries = JSONArray(JSONArray("[$encoded]").getString(0))
                val links = (0 until entries.length()).map { index ->
                    val entry = entries.getJSONArray(index)
                    entry.getString(0) to entry.getString(1)
                }
                VideoLinks.bestMatch(query, links)
            }.getOrNull()
            if (id == null) toast("No clear playable match. The search results are still open.")
            else load(VideoLinks.player(id, autoplay = true), autoplay = true)
        }
    }

    private fun menu() {
        val url = web.url
        val saved = prefs.getStringSet("saved", emptySet()).orEmpty().toMutableSet()
        val choices = listOf(
            "Check for updates" to { updates.show() },
            (if (offlineVoice.handsFreeActive()) "Stop hands-free session" else "Start hands-free session") to ::handsFreeSettings,
            (if (url in saved) "Remove bookmark" else "Bookmark page") to {
                if (url != null && valid(url)) {
                    if (!saved.remove(url)) saved.add(url)
                    prefs.edit().putStringSet("saved", saved).apply()
                }
            },
            "Bookmarks" to {
                if (saved.isEmpty()) toast("No bookmarks yet")
                else listDialog("Bookmarks", saved.toList()) { load(it) }
            },
            "Tab history" to ::tabHistory,
            "Copy address" to {
                if (valid(url)) getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("URL", url))
            },
            "Zoom in" to { web.zoomIn(); Unit },
            "Zoom out" to { web.zoomOut(); Unit },
            "Find in page" to { web.showFindDialog(null, true); Unit },
            "Offline voice language" to ::voiceSettings,
            "Import shortcuts" to { chooseFile(Intent.ACTION_OPEN_DOCUMENT, "*/*", IMPORT_SHORTCUTS) },
            "Reset shortcuts" to ::resetShortcuts,
            "Full screen (Back to exit)" to { setFullscreen(true) },
            "Search engine" to ::searchSettings,
            "Homepage" to ::homepageSettings,
            "Edit shortcuts" to ::editShortcuts,
            "Export shortcuts" to { chooseFile(Intent.ACTION_CREATE_DOCUMENT, "text/plain", EXPORT_SHORTCUTS) },
            "Read article aloud / Stop" to ::readArticle
        )
        AlertDialog.Builder(this).setItems(choices.map { it.first }.toTypedArray()) { _, choice ->
            choices[choice].second.invoke()
        }.show()
    }

    private fun listDialog(title: String, labels: List<String>, choose: (String) -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setItems(labels.toTypedArray()) { _, index -> choose(labels[index]) }.show()
    }

    private fun tabHistory() {
        val history = web.copyBackForwardList()
        if (history.size == 0) { toast("No history in this tab"); return }
        val labels = Array(history.size) { history.getItemAtIndex(it).url }
        AlertDialog.Builder(this).setTitle("Tab history").setItems(labels) { _, index ->
            web.goBackOrForward(index - history.currentIndex)
        }.show()
    }

    private fun tabMenu() {
        val names = listOf("+ New tab", "Close current tab") +
            tabs.map { (if (it === web) "• " else "") + (it.title ?: "New tab") }
        AlertDialog.Builder(this).setTitle("Tabs").setItems(names.toTypedArray()) { _, choice ->
            when (choice) { 0 -> newTab(null); 1 -> closeTab(); else -> attach(tabs[choice - 2]) }
        }.show()
    }

    private fun closeTab() {
        val old = web
        val index = tabs.indexOf(old)
        tabs.remove(old)
        if (tabs.isEmpty()) newTab(null) else attach(tabs[(index - 1).coerceAtLeast(0)])
        failures.remove(old)
        old.destroy()
    }

    private fun searchSettings() {
        AlertDialog.Builder(this).setTitle("Search engine")
            .setSingleChoiceItems(arrayOf("DuckDuckGo", "Google", "Wikipedia"), prefs.getInt("search", 0)) { dialog, choice ->
                prefs.edit().putInt("search", choice).apply()
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun textDialog(title: String, input: EditText, explanation: String? = null, save: (String) -> Boolean) {
        val dialog = AlertDialog.Builder(this).setTitle(title).setMessage(explanation).setView(input)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (save(input.text.toString())) dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun homepageSettings() {
        val input = EditText(this).apply {
            setSingleLine()
            hint = "Blank uses the shortcut grid"
            setText(prefs.getString("homepage", ""))
        }
        textDialog("Homepage", input) save@{ text ->
            val value = text.trim()
            if (value.isNotEmpty() && !valid(value)) {
                input.error = "Enter a full HTTP or HTTPS URL"
                return@save false
            }
            prefs.edit().putString("homepage", value).apply()
            true
        }
    }

    private fun readSites(source: InputStream): String = source.use { input ->
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            if (bytes.size() + count > 16384) throw IOException("Shortcut file is too long")
            bytes.write(buffer, 0, count)
        }
        bytes.toString("UTF-8")
    }

    private fun setSites(uri: Uri?) {
        try {
            val source = if (uri == null) assets.open("sites.txt") else contentResolver.openInputStream(uri)
            applySites(readSites(source ?: throw IOException("Unreadable file")), uri == null)
        } catch (_: Exception) { toast("Cannot read shortcuts. Use Name=example.org, one per line.") }
    }

    private fun applySites(text: String, reset: Boolean) {
        require(text.toByteArray().size <= 16384)
        sites = Sites.parse(text)
        prefs.edit().putString("sites", text.takeUnless { reset }).apply()
        page.removeView(start)
        createHome()
        page.addView(start, -1, -1)
        handsFreeStatus?.bringToFront()
        home()
    }

    private fun resetShortcuts() {
        AlertDialog.Builder(this).setMessage("Restore the bundled shortcuts?")
            .setPositiveButton("Reset") { _, _ -> setSites(null) }.setNegativeButton("Cancel", null).show()
    }

    private fun shortcutText() = buildString {
        for (site in sites) {
            if (site[2].isNotEmpty() || site[3].isNotEmpty()) append("@${site[2]}|${site[3]}|")
            appendLine("${site[0]}=${site[1]}")
        }
    }

    private fun editShortcuts() {
        val input = EditText(this).apply {
            gravity = Gravity.TOP or Gravity.START
            maxLines = 8
            setText(shortcutText())
        }
        textDialog("Edit shortcuts", input, "One name and address per line. Move lines to reorder.") {
            try { applySites(it, false); true }
            catch (_: IllegalArgumentException) { input.error = "Use Name=domain, one per line"; false }
        }
    }

    private fun chooseFile(action: String, type: String, request: Int) {
        val intent = Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(type)
        if (request == EXPORT_SHORTCUTS) intent.putExtra(Intent.EXTRA_TITLE, "freewave64-sites.txt")
        try { startActivityForResult(intent, request) }
        catch (_: ActivityNotFoundException) { toast("No document picker installed") }
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (request == Updates.INSTALL_PERMISSION) { updates.permissionReturned(); return }
        val uri = data?.data ?: return
        if (result != RESULT_OK) return
        when (request) {
            IMPORT_SHORTCUTS -> setSites(uri)
            EXPORT_SHORTCUTS -> try {
                val output = contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                output.use { it.write(shortcutText().toByteArray()) }
            } catch (_: IOException) { toast("Could not export shortcuts") }
              catch (_: SecurityException) { toast("Could not export shortcuts") }
            OfflineVoice.IMPORT_MODEL -> offlineVoice.importModel(prefs.getInt("offlineLanguage", 0), uri)
        }
    }

    override fun onRequestPermissionsResult(request: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(request, permissions, results)
        if (request == OfflineVoice.PERMISSION)
            offlineVoice.permissionResult(results.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }

    private fun download(url: String, disposition: String?, mime: String?) {
        if (!valid(url)) { toast("This download requires a direct web link"); return }
        val name = URLUtil.guessFileName(url, disposition, mime)
        AlertDialog.Builder(this).setTitle("Download file").setMessage(name)
            .setPositiveButton("Download") { _, _ ->
                try {
                    val request = DownloadManager.Request(Uri.parse(url)).setTitle(name)
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    getSystemService(DownloadManager::class.java).enqueue(request)
                    toast("Download queued")
                } catch (_: RuntimeException) { toast("The system download service is unavailable") }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun readArticle() {
        if (reader?.isSpeaking == true) { reader?.stop(); return }
        if (atHome() || failures.containsKey(web)) return
        if (reader == null) {
            reader = TextToSpeech(this) { status ->
                readerReady = status == TextToSpeech.SUCCESS
                if (readerReady && !isFinishing && !isDestroyed) readArticle()
                else toast("No speech synthesis engine available")
            }
            return
        }
        val engine = reader ?: return
        if (!readerReady) { toast("No speech synthesis engine available"); return }
        val source = web
        source.evaluateJavascript("""(() => [document.documentElement.lang,
            String(window.getSelection()).trim() || (document.querySelector('article,main') || document.body).innerText])()"""
        ) { result ->
            if (source !== web || isFinishing || isDestroyed || !hasWindowFocus()) return@evaluateJavascript
            try {
                val article = JSONArray(result)
                val text = article.getString(1).trim()
                if (text.isEmpty()) return@evaluateJavascript
                val language = article.getString(0).ifEmpty { Locale.getDefault().language }
                val tag = Locale.forLanguageTag(language).language
                val voice = engine.voices?.firstOrNull { !it.isNetworkConnectionRequired && it.locale.language == tag }
                if (voice == null || engine.setVoice(voice) != TextToSpeech.SUCCESS) {
                    toast("No offline voice for this page language")
                    return@evaluateJavascript
                }
                val limit = TextToSpeech.getMaxSpeechInputLength()
                var offset = 0
                while (offset < text.length) {
                    var end = minOf(offset + limit, text.length)
                    if (end < text.length) {
                        val space = text.lastIndexOf(' ', end)
                        if (space > offset) end = space
                        else if (text[end - 1].isHighSurrogate()) end--
                    }
                    val queue = if (offset == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                    if (engine.speak(text.substring(offset, end), queue, null, "article-$offset") != TextToSpeech.SUCCESS) break
                    offset = end
                }
            } catch (_: org.json.JSONException) { toast("No readable article found") }
        }
    }

    companion object {
        private val SURFACE = 0xff102436.toInt()
        private val SEARCH_URLS = arrayOf(
            "https://duckduckgo.com/?q=", "https://www.google.com/search?q=", "https://en.wikipedia.org/w/index.php?search="
        )
        private const val IMPORT_SHORTCUTS = 43
        private const val EXPORT_SHORTCUTS = 44
    }
}
