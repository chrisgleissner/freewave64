package uk.gleissner.webstarter.shortcuts

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** The user's shortcut list: the bundled defaults, or a saved, imported or edited copy. */
internal class ShortcutStore(private val context: Context, private val prefs: SharedPreferences) {
    lateinit var sites: Array<Array<String>>
        private set

    fun load() {
        val bundled = read(context.assets.open(BUNDLED))
        sites = runCatching { Sites.parse(prefs.getString("sites", null) ?: bundled) }
            .getOrElse { Sites.parse(bundled) }
    }

    /** Replaces the list with [text]. A [reset] list is not saved, so it follows the bundled defaults. */
    fun replace(text: String, reset: Boolean = false) {
        require(text.toByteArray().size <= MAX_BYTES)
        sites = Sites.parse(text)
        prefs.edit().putString("sites", text.takeUnless { reset }).apply()
    }

    fun reset() = replace(read(context.assets.open(BUNDLED)), reset = true)

    fun import(uri: Uri) =
        replace(read(context.contentResolver.openInputStream(uri) ?: throw IOException("Unreadable file")))

    fun export(uri: Uri) {
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
        output.use { it.write(text().toByteArray()) }
    }

    fun text() = buildString {
        for (site in sites) {
            if (site[2].isNotEmpty() || site[3].isNotEmpty()) append("@${site[2]}|${site[3]}|")
            appendLine("${site[0]}=${site[1]}")
        }
    }

    private fun read(source: InputStream): String = source.use { input ->
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            if (bytes.size() + count > MAX_BYTES) throw IOException("Shortcut file is too long")
            bytes.write(buffer, 0, count)
        }
        bytes.toString("UTF-8")
    }

    private companion object {
        const val BUNDLED = "sites.txt"
        const val MAX_BYTES = 16384
    }
}
