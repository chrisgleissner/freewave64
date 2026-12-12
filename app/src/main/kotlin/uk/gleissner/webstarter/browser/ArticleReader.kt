package uk.gleissner.webstarter.browser

import android.app.Activity
import android.speech.tts.TextToSpeech
import android.webkit.WebView
import java.util.Locale
import org.json.JSONArray
import org.json.JSONException
import uk.gleissner.webstarter.ui.toast

/** Reads the selected text or the article on a page with an offline system voice. */
internal class ArticleReader(
    private val activity: Activity,
    private val currentTab: () -> WebView,
    private val canRead: () -> Boolean
) {
    private var engine: TextToSpeech? = null
    private var ready = false

    fun toggle() {
        if (engine?.isSpeaking == true) { engine?.stop(); return }
        if (!canRead()) return
        if (engine == null) {
            engine = TextToSpeech(activity) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready && !activity.isFinishing && !activity.isDestroyed) toggle()
                else activity.toast("No speech synthesis engine available")
            }
            return
        }
        val speech = engine ?: return
        if (!ready) { activity.toast("No speech synthesis engine available"); return }
        val source = currentTab()
        source.evaluateJavascript("""(() => [document.documentElement.lang,
            String(window.getSelection()).trim() || (document.querySelector('article,main') || document.body).innerText])()"""
        ) { result ->
            if (source !== currentTab() || activity.isFinishing || activity.isDestroyed || !activity.hasWindowFocus())
                return@evaluateJavascript
            speak(speech, result)
        }
    }

    private fun speak(speech: TextToSpeech, result: String) {
        try {
            val article = JSONArray(result)
            val text = article.getString(1).trim()
            if (text.isEmpty()) return
            val language = article.getString(0).ifEmpty { Locale.getDefault().language }
            val tag = Locale.forLanguageTag(language).language
            val voice = speech.voices?.firstOrNull { !it.isNetworkConnectionRequired && it.locale.language == tag }
            if (voice == null || speech.setVoice(voice) != TextToSpeech.SUCCESS) {
                activity.toast("No offline voice for this page language")
                return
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
                if (speech.speak(text.substring(offset, end), queue, null, "article-$offset") != TextToSpeech.SUCCESS) break
                offset = end
            }
        } catch (_: JSONException) { activity.toast("No readable article found") }
    }

    fun stop() { engine?.stop() }

    fun shutdown() { engine?.shutdown() }
}
