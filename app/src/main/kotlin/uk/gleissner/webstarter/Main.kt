package uk.gleissner.webstarter

import android.app.Activity
import android.app.AlertDialog
import android.content.*
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.*
import java.io.IOException
import java.util.IdentityHashMap
import uk.gleissner.webstarter.browser.ArticleReader
import uk.gleissner.webstarter.browser.TabHost
import uk.gleissner.webstarter.browser.WebAddress
import uk.gleissner.webstarter.browser.confirmDownload
import uk.gleissner.webstarter.browser.createTabWebView
import uk.gleissner.webstarter.browser.findVideo
import uk.gleissner.webstarter.shortcuts.ShortcutStore
import uk.gleissner.webstarter.ui.*
import uk.gleissner.webstarter.update.Updates
import uk.gleissner.webstarter.video.VideoLinks
import uk.gleissner.webstarter.voice.HandsFreeBadge
import uk.gleissner.webstarter.voice.OfflineVoice
import uk.gleissner.webstarter.voice.SpeechModel
import uk.gleissner.webstarter.voice.VoiceQuery

/** The single activity: screen layout, tabs, navigation and the menu. */
class Main : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var offlineVoice: OfflineVoice
    private lateinit var updates: Updates
    private lateinit var shortcuts: ShortcutStore
    private lateinit var settings: SettingsDialogs
    private lateinit var address: EditText
    private lateinit var toolbar: LinearLayout
    private lateinit var top: LinearLayout
    private lateinit var page: FrameLayout
    private lateinit var progress: ProgressBar
    private lateinit var reload: Button
    private lateinit var tabCount: Button
    private lateinit var start: HomeScreen
    private lateinit var handsFree: HandsFreeBadge
    private lateinit var web: WebView
    private val tabs = mutableListOf<WebView>()
    private val failures = IdentityHashMap<WebView, PageFailure>()
    private var errorPanel: View? = null
    private var fullscreenActive = false
    private var video: View? = null
    private var videoCallback: WebChromeClient.CustomViewCallback? = null
    private var beforeVideoFullscreen = false
    private var pendingAutoplay: String? = null
    private var requestedVideo: VideoRequest? = null
    private val reader = ArticleReader(this, { web }, { !atHome() && !failures.containsKey(web) })

    private data class VideoRequest(val tab: WebView, val query: String)
    private data class PageFailure(val url: String, val message: String)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        prefs = getPreferences(0)
        offlineVoice = OfflineVoice(this)
        updates = Updates(this)
        settings = SettingsDialogs(this, prefs)
        TextScale.select(prefs.getInt("textSize", TextScale.DEFAULT))
        createLayout()
        shortcuts = ShortcutStore(this, prefs)
        shortcuts.load()
        createHome()
        restoreSession()
    }

    // Layout

    private fun createLayout() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Palette.SURFACE)
            setOnApplyWindowInsetsListener { view, insets ->
                @Suppress("DEPRECATION")
                view.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
                insets
            }
        }
        createAddressBar(root)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        root.addView(progress, -1, dp(3))
        page = FrameLayout(this)
        root.addView(page, LinearLayout.LayoutParams(-1, 0, 1f))
        handsFree = HandsFreeBadge(page) { offlineVoice.stopHandsFree() }
        createToolbar(root)
        setContentView(root)
    }

    private fun createAddressBar(root: LinearLayout) {
        top = row(root)
        address = EditText(this).apply {
            textSize = 16f * TextScale.factor
            setSingleLine()
            setSelectAllOnFocus(true)
            hint = "Search or enter address"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnClickListener { selectAll() }
            setOnEditorActionListener { _, action, event ->
                val go = action == EditorInfo.IME_ACTION_GO || event?.keyCode == KeyEvent.KEYCODE_ENTER ||
                    event?.keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                if (go && (event == null || event.action == KeyEvent.ACTION_DOWN)) go()
                go
            }
        }
        top.addView(address, LinearLayout.LayoutParams(0, keyHeight(), 6f))
        key(top, "Go", "Navigate", ::go)
        key(top, "", "Offline voice search", ::startVoice).apply {
            setCompoundDrawablesWithIntrinsicBounds(0, microphoneIcon(), 0, 0)
            setPadding(0, dp(9), 0, 0)
            tooltipText = "Offline voice"
        }
    }

    private fun createToolbar(root: LinearLayout) {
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
            if (WebAddress.isValid(url)) load(url) else home()
        }.setOnLongClickListener { home(); true }
        tabCount = key(toolbar, "1", "Tabs", ::tabMenu)
        key(toolbar, "⋮", "Menu") { menu() }
    }

    private fun createHome() {
        start = HomeScreen(this, shortcuts.sites, object : HomeScreen.Actions {
            override fun speak() = startVoice()
            override fun chooseVoiceLanguage() = settings.voiceLanguage()
            override fun search(engine: Int) = quickSearch(engine)
            override fun open(url: String) = load(url)
            override fun chooseTextSize() = settings.textSize(::textSizeChanged)
        })
    }

    /** Applies a new text size to the bars, the start page and the current tab, keeping all tabs. */
    private fun textSizeChanged() {
        address.textSize = 16f * TextScale.factor
        for (bar in listOf(top, toolbar)) for (i in 0 until bar.childCount) {
            val child = bar.getChildAt(i)
            child.layoutParams.height = keyHeight()
            if (child is Button) child.fitText(keyTextSize())
            child.requestLayout()
        }
        web.settings.textZoom = TextScale.webZoom
        rebuildHome()
    }

    private fun rebuildHome() {
        page.removeView(start.view)
        createHome()
        page.addView(start.view, -1, -1)
        handsFree.bringToFront()
        if (atHome()) home() else start.view.visibility = View.GONE
    }

    // Navigation

    private fun atHome() = web.tag == true

    private fun home() {
        web.tag = true
        updateError()
        start.view.visibility = View.VISIBLE
        start.view.bringToFront()
        handsFree.bringToFront()
        address.clearFocus()
        address.setText("")
        start.focus()
        progress.visibility = View.INVISIBLE
    }

    private fun reveal() {
        web.tag = null
        start.view.visibility = View.GONE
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

    private fun quickSearch(engine: Int) {
        val query = address.text.toString().trim()
        if (query.isNotEmpty()) load(WebAddress.searchUrl(engine, query))
        else {
            address.requestFocus()
            keyboard().showSoftInput(address, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun go() {
        val text = address.text.toString().trim()
        if (text.isEmpty()) return
        load(WebAddress.resolve(text, prefs.getInt("search", 0)))
    }

    private fun load(url: String?, autoplay: Boolean = false, matchVideo: String? = null) {
        if (!WebAddress.isValid(url)) return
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

    private fun keyboard() = getSystemService(InputMethodManager::class.java)

    // Tabs

    private val tabHost = object : TabHost {
        override fun pageStarted(tab: WebView, url: String) {
            if (tab !== web) return
            tab.settings.mediaPlaybackRequiresUserGesture = pendingAutoplay != url
            if (pendingAutoplay != url) pendingAutoplay = null
            if (failures.remove(tab) != null) updateError()
        }

        override fun pageFailed(tab: WebView, url: String, message: String) = recordFailure(tab, url, message)

        override fun linkRequested(tab: WebView, url: String): Boolean {
            val id = VideoLinks.id(url)
            if (id != null && tab === web) { load(VideoLinks.player(id)); return true }
            return !WebAddress.isValid(url)
        }

        override fun pageChanged(tab: WebView) { if (tab === web) refresh() }

        override fun pageFinished(tab: WebView, url: String) {
            if (tab !== web) return
            refresh()
            playRequestedVideo(tab, url)
        }

        override fun videoShown(tab: WebView, view: View, callback: WebChromeClient.CustomViewCallback) {
            if (tab !== web || video != null) { callback.onCustomViewHidden(); return }
            showVideo(view, callback)
        }

        override fun videoHidden(tab: WebView) { if (tab === web) hideVideo() }

        override fun downloadRequested(url: String, disposition: String?, mime: String?) =
            confirmDownload(this@Main, url, disposition, mime)
    }

    private fun attach(tab: WebView) {
        page.removeAllViews()
        web = tab
        tab.settings.textZoom = TextScale.webZoom
        page.addView(tab, -1, -1)
        page.addView(start.view, -1, -1)
        handsFree.reattach()
        if (atHome()) home() else reveal()
        tabCount.text = "▣ ${tabs.size}"
    }

    private fun newTab(url: String?) {
        if (tabs.size >= MAX_TABS) { toast("Close a tab before opening another."); return }
        val tab = createTabWebView(this, tabHost)
        tabs.add(tab)
        attach(tab)
        if (url != null) load(url) else home()
    }

    private fun closeTab() {
        val old = web
        val index = tabs.indexOf(old)
        tabs.remove(old)
        if (tabs.isEmpty()) newTab(null) else attach(tabs[(index - 1).coerceAtLeast(0)])
        failures.remove(old)
        old.destroy()
    }

    private fun tabMenu() {
        val names = listOf("+ New tab", "Close current tab") +
            tabs.map { (if (it === web) "• " else "") + (it.title ?: "New tab") }
        AlertDialog.Builder(this).setTitle("Tabs").setItems(names.toTypedArray()) { _, choice ->
            when (choice) { 0 -> newTab(null); 1 -> closeTab(); else -> attach(tabs[choice - 2]) }
        }.show()
    }

    private fun tabHistory() {
        val history = web.copyBackForwardList()
        if (history.size == 0) { toast("No history in this tab"); return }
        val labels = Array(history.size) { history.getItemAtIndex(it).url }
        AlertDialog.Builder(this).setTitle("Tab history").setItems(labels) { _, index ->
            web.goBackOrForward(index - history.currentIndex)
        }.show()
    }

    private fun restoreSession() {
        val urls = (prefs.getString("session", "") ?: "").split('\n').take(MAX_TABS)
        urls.forEach { newTab(it.takeIf(WebAddress::isValid)) }
        attach(tabs[prefs.getInt("selectedTab", 0).coerceIn(tabs.indices)])
    }

    private fun saveSession() {
        val saved = tabs.joinToString("\n") { tab ->
            tab.url?.takeIf { tab.tag != true && WebAddress.isValid(it) }.orEmpty()
        }
        prefs.edit().putString("session", saved).putInt("selectedTab", tabs.indexOf(web)).apply()
    }

    // Page errors

    private fun updateError() {
        errorPanel?.let(page::removeView)
        errorPanel = null
        val failure = failures[web] ?: return
        if (atHome()) return
        val panel = ErrorPanel(
            this, failure.message,
            onRetry = { load(failure.url) },
            onEdit = {
                address.setText(failure.url)
                address.requestFocus()
                address.selectAll()
            },
            onHome = ::home
        )
        page.addView(panel.view, -1, -1)
        errorPanel = panel.view
        panel.focus()
    }

    private fun recordFailure(view: WebView, url: String, message: String) {
        if (!WebAddress.isValid(url)) return
        failures[view] = PageFailure(url, message)
        if (view === web && !atHome()) { updateError(); refresh() }
    }

    // Video

    private fun showVideo(view: View, callback: WebChromeClient.CustomViewCallback) {
        beforeVideoFullscreen = fullscreenActive
        video = view
        videoCallback = callback
        page.addView(view, -1, -1)
        handsFree.bringToFront()
        setFullscreen(true)
        view.requestFocus()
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

    /** Starts the best match once the search page for a spoken video request has loaded. */
    private fun playRequestedVideo(tab: WebView, url: String) {
        val request = requestedVideo ?: return
        if (request.tab !== tab || VideoLinks.searchQuery(url) != request.query) return
        tab.postDelayed({
            if (requestedVideo === request && tab === web && VideoLinks.searchQuery(tab.url) == request.query) {
                requestedVideo = null
                playFirstVideo(request.query)
            }
        }, 700)
    }

    private fun playFirstVideo(query: String? = null) {
        val tab = web
        if (atHome() || !VideoLinks.isSearchPage(tab.url)) {
            toast("Search for videos before asking to play a result.")
            return
        }
        findVideo(tab, query, stillWanted = { tab === web && hasWindowFocus() }) { id ->
            if (id == null) toast("No clear playable match. The search results are still open.")
            else load(VideoLinks.player(id, autoplay = true), autoplay = true)
        }
    }

    // Lifecycle and keys

    override fun onResume() { super.onResume(); offlineVoice.resume() }

    override fun onPause() {
        offlineVoice.pause()
        saveSession()
        reader.stop()
        hideVideo()
        super.onPause()
    }

    override fun onDestroy() {
        offlineVoice.destroy()
        reader.shutdown()
        page.removeAllViews()
        tabs.forEach(WebView::destroy)
        super.onDestroy()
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
        val left = Keypad.isLeftSoftKey(event)
        if (left || Keypad.isRightSoftKey(event)) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                if (left) onBackPressed() else menu(fromKeys = true)
            }
            return true
        }
        if (event.keyCode == KeyEvent.KEYCODE_CALL) {
            return super.dispatchKeyEvent(KeyEvent(event.action, KeyEvent.KEYCODE_DPAD_CENTER))
        }
        if (onPage() && tabThroughPage(event)) return true
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && shortcutKey(event)) return true
        return super.dispatchKeyEvent(event)
    }

    /** Whether a web page has the keys and no text field on it is being typed into. */
    private fun onPage() = !atHome() && video == null && web.hasFocus() && !web.onCheckIsTextEditor()

    /** Left and right step through the links and controls of a web page; up and down still scroll. */
    private fun tabThroughPage(event: KeyEvent): Boolean {
        val back = event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
        if (!back && event.keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return false
        val shift = if (back) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
        web.dispatchKeyEvent(KeyEvent(event.downTime, event.eventTime, event.action, KeyEvent.KEYCODE_TAB, 0, shift))
        return true
    }

    private fun shortcutKey(event: KeyEvent): Boolean {
        val key = event.keyCode
        if (key == KeyEvent.KEYCODE_SEARCH) { startVoice(); return true }
        if (event.isCtrlPressed && key == KeyEvent.KEYCODE_L) { editAddress(); return true }
        val digit = if (key in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) key - KeyEvent.KEYCODE_0 else -1
        val typed = event.unicodeChar.toChar()
        // * and # never start an address, so they work even in an empty address bar.
        val step = when {
            key == KeyEvent.KEYCODE_POUND || typed == '#' -> 1
            key == KeyEvent.KEYCODE_STAR || typed == '*' -> -1
            else -> 0
        }
        if (atHome()) {
            if (step != 0 && address.text.isEmpty()) { start.jump(step); return true }
            if (address.hasFocus() || digit < 0) return false
            if (digit == 0) start.focus()
            else shortcuts.sites.getOrNull(digit - 1)?.let { load(it[1]) }
            return true
        }
        if (!onPage()) return false
        when {
            step > 0 -> web.pageDown(false)
            step < 0 -> web.pageUp(false)
            digit == 0 -> home()
            digit in 1..6 -> tabs.getOrNull(digit - 1)?.let(::attach)
            digit == 7 -> editAddress()
            else -> return false
        }
        return true
    }

    private fun editAddress() {
        setFullscreen(false)
        address.requestFocus()
        address.selectAll()
        keyboard().showSoftInput(address, 0)
    }

    // Voice

    private fun startVoice() {
        if (offlineVoice.handsFreeActive()) { offlineVoice.stopHandsFree(); return }
        keyboard().hideSoftInputFromWindow(address.windowToken, 0)
        offlineVoice.select(prefs.getInt("offlineLanguage", 0).coerceIn(SpeechModel.ALL.indices))
    }

    internal fun showHandsFree(status: String?) = handsFree.show(status)

    private fun toggleHandsFree() {
        if (offlineVoice.handsFreeActive()) offlineVoice.stopHandsFree()
        else settings.handsFreeConsent { offlineVoice.startHandsFree() }
    }

    internal fun finishVoice(phrase: String, editFirst: Boolean) {
        setFullscreen(false)
        val match = VoiceQuery.shortcut(phrase, shortcuts.sites)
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

    // Menu

    /** The menu. Opened from the keys, it starts with what the bars offer to touch. */
    private fun menu(fromKeys: Boolean = false) {
        val url = web.url
        val saved = prefs.getStringSet("saved", emptySet()).orEmpty().toMutableSet()
        val navigation: List<Pair<String, () -> Unit>> = if (!fromKeys) emptyList() else listOf(
            "Back" to ::back,
            "Home" to ::home,
            "Search or enter address" to ::editAddress,
            "Voice search" to ::startVoice,
            "Tabs" to ::tabMenu,
            "Reload" to { if (!atHome()) web.reload() },
            "Forward" to { if (atHome() && web.url != null) reveal() else if (web.canGoForward()) web.goForward() }
        )
        val choices = navigation + listOf(
            "Check for updates" to { updates.show() },
            (if (offlineVoice.handsFreeActive()) "Stop hands-free session" else "Start hands-free session") to ::toggleHandsFree,
            (if (url in saved) "Remove bookmark" else "Bookmark page") to {
                if (url != null && WebAddress.isValid(url)) {
                    if (!saved.remove(url)) saved.add(url)
                    prefs.edit().putStringSet("saved", saved).apply()
                }
            },
            "Bookmarks" to {
                if (saved.isEmpty()) toast("No bookmarks yet")
                else listDialog(this, "Bookmarks", saved.toList()) { load(it) }
            },
            "Tab history" to ::tabHistory,
            "Copy address" to {
                if (WebAddress.isValid(url)) getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("URL", url))
            },
            "Text size" to { settings.textSize(::textSizeChanged) },
            "Zoom in" to { web.zoomIn(); Unit },
            "Zoom out" to { web.zoomOut(); Unit },
            "Find in page" to { web.showFindDialog(null, true); Unit },
            "Offline voice language" to settings::voiceLanguage,
            "Import shortcuts" to { chooseFile(Intent.ACTION_OPEN_DOCUMENT, "*/*", IMPORT_SHORTCUTS) },
            "Reset shortcuts" to ::resetShortcuts,
            "Full screen (Back to exit)" to { setFullscreen(true) },
            "Search engine" to settings::searchEngine,
            "Homepage" to settings::homepage,
            "Edit shortcuts" to ::editShortcuts,
            "Export shortcuts" to { chooseFile(Intent.ACTION_CREATE_DOCUMENT, "text/plain", EXPORT_SHORTCUTS) },
            "Read article aloud / Stop" to reader::toggle
        )
        AlertDialog.Builder(this).setItems(choices.map { it.first }.toTypedArray()) { _, choice ->
            choices[choice].second.invoke()
        }.show()
    }

    // Shortcuts and files

    private fun shortcutsChanged() {
        web.tag = true
        rebuildHome()
    }

    private fun loadShortcuts(change: () -> Unit) {
        try {
            change()
            shortcutsChanged()
        } catch (_: Exception) { toast("Cannot read shortcuts. Use Name=example.org, one per line.") }
    }

    private fun resetShortcuts() {
        AlertDialog.Builder(this).setMessage("Restore the bundled shortcuts?")
            .setPositiveButton("Reset") { _, _ -> loadShortcuts { shortcuts.reset() } }
            .setNegativeButton("Cancel", null).show()
    }

    private fun editShortcuts() {
        val input = EditText(this).apply {
            gravity = Gravity.TOP or Gravity.START
            maxLines = 8
            setText(shortcuts.text())
        }
        textDialog(this, "Edit shortcuts", input, "One name and address per line. Move lines to reorder.") {
            try {
                shortcuts.replace(it)
                shortcutsChanged()
                true
            } catch (_: IllegalArgumentException) { input.error = "Use Name=domain, one per line"; false }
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
        val uri: Uri = data?.data ?: return
        if (result != RESULT_OK) return
        when (request) {
            IMPORT_SHORTCUTS -> loadShortcuts { shortcuts.import(uri) }
            EXPORT_SHORTCUTS -> try {
                shortcuts.export(uri)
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

    private companion object {
        const val MAX_TABS = 8
        const val IMPORT_SHORTCUTS = 43
        const val EXPORT_SHORTCUTS = 44
    }
}
