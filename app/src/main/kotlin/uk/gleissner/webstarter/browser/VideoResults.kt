package uk.gleissner.webstarter.browser

import android.webkit.WebView
import org.json.JSONArray
import uk.gleissner.webstarter.video.VideoLinks

/** Collects the links on a search results page and reports the video that best matches [query]. */
internal fun findVideo(tab: WebView, query: String?, stillWanted: () -> Boolean, found: (String?) -> Unit) {
    val script = """JSON.stringify(Array.from(
        document.querySelectorAll('a[href], [data-url]')
    ).slice(0,300).map(a=>[a.href || a.getAttribute('data-url') || '',
        [a.innerText, a.getAttribute('aria-label'), a.getAttribute('title')].filter(Boolean).join(' ')]))"""
    tab.evaluateJavascript(script) { encoded ->
        if (!stillWanted()) return@evaluateJavascript
        found(runCatching {
            val entries = JSONArray(JSONArray("[$encoded]").getString(0))
            val links = (0 until entries.length()).map { index ->
                val entry = entries.getJSONArray(index)
                entry.getString(0) to entry.getString(1)
            }
            VideoLinks.bestMatch(query, links)
        }.getOrNull())
    }
}
