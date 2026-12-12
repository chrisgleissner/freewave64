package uk.gleissner.webstarter.browser

import android.net.Uri
import android.util.Patterns
import java.util.Locale

/** Address validation and search URL construction. */
internal object WebAddress {
    val SEARCH_ENGINES = arrayOf("DuckDuckGo", "Google", "Wikipedia")
    private val searchUrls = arrayOf(
        "https://duckduckgo.com/?q=", "https://www.google.com/search?q=", "https://en.wikipedia.org/w/index.php?search="
    )

    fun isValid(url: String?): Boolean {
        if (url.isNullOrEmpty() || '\\' in url) return false
        val uri = Uri.parse(url)
        return uri.scheme?.lowercase(Locale.ROOT) in listOf("http", "https") &&
            !uri.host.isNullOrEmpty() && uri.userInfo == null
    }

    fun searchUrl(engine: Int, query: String) =
        searchUrls[engine.coerceIn(0, searchUrls.lastIndex)] + Uri.encode(query)

    /** Turns address bar input into a URL: a full URL, a bare domain, or a search. */
    fun resolve(text: String, engine: Int) = when {
        isValid(text) -> text
        Patterns.WEB_URL.matcher(text).matches() && isValid("https://$text") -> "https://$text"
        else -> searchUrl(engine, text)
    }
}
