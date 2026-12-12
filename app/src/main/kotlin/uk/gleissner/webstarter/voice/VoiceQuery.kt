package uk.gleissner.webstarter.voice

import java.text.Normalizer
import java.util.Locale

internal object VoiceQuery {
    private val menu = Regex(
        "^(?:(?:show me|find|search for) (?:the )?)?menu (?:for|at|of) (.+)$",
        RegexOption.IGNORE_CASE
    )
    private val command = Regex(
        "^(?:please )?(?:open|go to|take me to|visit|search for|look up|find) +",
        RegexOption.IGNORE_CASE
    )
    private val wake = Regex("""^free\s*wave(?:\s+(?:sixty four|64))?[\s,]+(.+)$""", RegexOption.IGNORE_CASE)
    fun wakeCommand(text: String): String? = wake.matchEntire(text.trim())?.groupValues?.get(1)?.trim()
    private val spokenDot = Regex("""\s+(dot|punkt|punto|point|kropka|ponto)\s+""", RegexOption.IGNORE_CASE)
    private val accents = Regex("""\p{M}""")
    private val separators = Regex("""[^\p{L}\p{N}]""")

    private fun key(text: String) =
        Normalizer.normalize(text, Normalizer.Form.NFD).lowercase(Locale.ROOT)
            .replace(accents, "").replace(separators, "")

    fun keyForCommand(text: String) = key(text)

    @JvmStatic fun shortcut(words: String, sites: Array<Array<String>>): String? {
        val spoken = when (val label = key(command.replaceFirst(words, ""))) {
            "lemonsixtyfour", "lemonsixfour" -> "lemon64"
            else -> label
        }
        return sites.firstOrNull { key(it[0]) == spoken }?.get(1)
    }

    @JvmStatic fun query(words: String): String {
        val text = words.trim()
        return menu.matchEntire(text)?.groupValues?.get(1)?.let { "$it restaurant menu" }
            ?: command.replaceFirst(text, "").trim()
    }

    @JvmStatic fun spokenAddress(text: String) = text.replace(spokenDot, ".")
}
