package uk.gleissner.webstarter.video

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
    // Speech recognition may write the site name as one word or two.
    private val siteFirst = Regex(
        """^(?:search\s+(?:on\s+)?you\s?tube|you\s?tube(?:\s+search)?)\s+(?:for\s+)?(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val siteLast = Regex("""\s+on\s+you\s?tube$""", RegexOption.IGNORE_CASE)
    private val verb = Regex("""^(?:find|search for|look up|show me|play)\s+""", RegexOption.IGNORE_CASE)
    private val play = Regex("""^play\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val termSeparator = Regex("""[^\p{L}\p{N}]+""")
    private const val scope = "site:youtube.com/watch "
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
        URLEncoder.encode(scope + query, "UTF-8")

    /** The search terms if [phrase] asks for a video or names YouTube, otherwise null. */
    fun spokenSearch(phrase: String): String? {
        val text = phrase.trim()
        val bare = text.replace(siteLast, "")
        val match = words.matchEntire(bare) ?: siteFirst.matchEntire(bare)
        if (match != null) return match.groupValues[1]
        return if (bare == text) null else bare.replaceFirst(verb, "")
    }
    fun isPlayFirst(phrase: String) = first.matches(phrase.trim())
    fun isAutoplay(url: String): Boolean {
        val uri = parse(url) ?: return false
        return uri.scheme == "https" && uri.host == "chrisgleissner.github.io" &&
            uri.path == "/freewave64/watch.html" && parameter(uri, "play") == "1" &&
            parameter(uri, "v")?.let(validId::matches) == true
    }

    fun playQuery(phrase: String): String? = play.matchEntire(phrase.trim())?.groupValues?.get(1)
        ?.let { spokenSearch(phrase) ?: it }

    fun isPlayerPage(url: String?): Boolean {
        val uri = parse(url ?: return false) ?: return false
        return uri.host == "chrisgleissner.github.io" && uri.scheme == "https" && uri.path == "/freewave64/watch.html"
    }

    fun searchQuery(url: String?): String? {
        val uri = parse(url ?: return null) ?: return null
        if (uri.host?.lowercase(Locale.ROOT) !in google || uri.path != "/search") return null
        return parameter(uri, "q")?.takeIf { it.startsWith(scope) }?.removePrefix(scope)
    }

    fun isSearchPage(url: String?) = searchQuery(url) != null

    fun bestMatch(query: String?, links: List<Pair<String, String>>): String? {
        val candidates = links.mapNotNull { (url, title) -> id(url)?.let { it to title } }
        if (query == null) return candidates.firstOrNull()?.first
        val requested = terms(query)
        if (requested.isEmpty()) return null
        var best: String? = null
        var score = 0
        for ((id, title) in candidates) {
            val overlap = terms(title).count { it in requested }
            if (overlap <= score || overlap * 3 < requested.size * 2) continue
            best = id
            score = overlap
        }
        return best
    }

    private fun terms(text: String) = termSeparator.split(text.lowercase(Locale.ROOT))
        .filter { it.length >= 2 }.toSet()

    private fun parse(input: String) = runCatching { URI(input) }.getOrNull()
        ?.takeIf { it.scheme in setOf("http", "https") && it.userInfo == null }

    private fun parameter(uri: URI, name: String): String? = uri.rawQuery?.split('&')
        ?.firstOrNull { it.substringBefore('=') == name }
        ?.substringAfter('=', "")?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
}
