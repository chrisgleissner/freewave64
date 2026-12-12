package uk.gleissner.webstarter

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

internal object VideoLinks {
    private val validId = Regex("[A-Za-z0-9_-]{11}")
    private val words = Regex(
        """^(?:(?:find|search for|show me|play)\s+(?:(?:a|some)\s+)?)?(?:youtube\s+)?videos?\s+(?:(?:about|on|for|of)\s+)?(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val first = Regex("""^play\s+(?:the\s+)?first\s+(?:video|result)$""", RegexOption.IGNORE_CASE)
    private val youtube = setOf("youtube.com", "www.youtube.com", "m.youtube.com")
    private val google = setOf("www.google.com", "google.com", "www.google.co.uk", "google.co.uk")

    fun id(url: String): String? {
        val outer = parse(url) ?: return null
        val uri = if (outer.host?.lowercase(Locale.ROOT) in google && outer.path == "/url")
            parse(parameter(outer, "url") ?: parameter(outer, "q") ?: return null) ?: return null
        else outer
        val path = uri.path.orEmpty().split('/').filter(String::isNotEmpty)
        val candidate = when (uri.host?.lowercase(Locale.ROOT)) {
            "youtu.be" -> path.singleOrNull()
            in youtube -> when (path.firstOrNull()) {
                "watch" -> parameter(uri, "v")
                "shorts", "live", "embed" -> path.getOrNull(1)
                else -> null
            }
            else -> null
        }
        return candidate?.takeIf(validId::matches)
    }

    fun player(id: String, autoplay: Boolean = false): String {
        require(validId.matches(id))
        return "https://chrisgleissner.github.io/freewave64/watch.html?v=$id" + if (autoplay) "&play=1" else ""
    }

    fun search(query: String) = "https://www.google.com/search?q=" +
        URLEncoder.encode("site:youtube.com/watch $query", "UTF-8")

    fun spokenSearch(phrase: String) = words.matchEntire(phrase.trim())?.groupValues?.get(1)
    fun isPlayFirst(phrase: String) = first.matches(phrase.trim())
    fun isAutoplay(url: String): Boolean {
        val uri = parse(url) ?: return false
        return uri.scheme == "https" && uri.host == "chrisgleissner.github.io" &&
            uri.path == "/freewave64/watch.html" && parameter(uri, "play") == "1" &&
            parameter(uri, "v")?.let(validId::matches) == true
    }

    fun isSearchPage(url: String?): Boolean {
        val uri = parse(url ?: return false) ?: return false
        return uri.host?.lowercase(Locale.ROOT) in google && uri.path == "/search"
    }

    private fun parse(input: String) = runCatching { URI(input) }.getOrNull()
        ?.takeIf { it.scheme in setOf("http", "https") && it.userInfo == null }

    private fun parameter(uri: URI, name: String): String? = uri.rawQuery?.split('&')
        ?.firstOrNull { it.substringBefore('=') == name }
        ?.substringAfter('=', "")?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
}
