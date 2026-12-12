package uk.gleissner.webstarter.shortcuts

import java.net.URI

internal object Sites {
    const val MAX = 128

    @JvmStatic fun parse(text: String): Array<Array<String>> {
        val rows = text.lineSequence().map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map(::parseLine).take(MAX + 1).toList()
        require(rows.size in 1..MAX)
        return rows.toTypedArray()
    }

    private fun parseLine(line: String): Array<String> {
        val parts = line.split('=', limit = 2)
        require(parts.size == 2 && parts[0].isNotBlank())
        val address = parts[1].trim()
        val url = if (address.contains("://")) address else "https://$address"
        val uri = URI.create(url)
        require(uri.host != null && uri.userInfo == null && uri.scheme in listOf("http", "https"))
        val label = parts[0].trim()
        if (!label.startsWith("@") || label.count { it == '|' } != 2)
            return arrayOf(label, url, "", "")
        val (category, icon, name) = label.drop(1).split('|').map(String::trim)
        require(name.isNotEmpty())
        return arrayOf(name, url, category, icon)
    }
}
