package uk.gleissner.webstarter.ui

import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.widget.EditText
import uk.gleissner.webstarter.browser.WebAddress
import uk.gleissner.webstarter.voice.SpeechModel

internal class SettingsDialogs(private val context: Context, private val prefs: SharedPreferences) {
    fun searchEngine() {
        AlertDialog.Builder(context).setTitle("Search engine")
            .setSingleChoiceItems(WebAddress.SEARCH_ENGINES, prefs.getInt("search", 0)) { dialog, choice ->
                prefs.edit().putInt("search", choice).apply()
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    fun textSize(changed: () -> Unit) {
        AlertDialog.Builder(context).setTitle("Text size")
            .setSingleChoiceItems(TextScale.LABELS, prefs.getInt("textSize", TextScale.DEFAULT)) { dialog, choice ->
                prefs.edit().putInt("textSize", choice).apply()
                TextScale.select(choice)
                dialog.dismiss()
                changed()
            }.setNegativeButton("Cancel", null).show()
    }

    fun homepage() {
        val input = EditText(context).apply {
            setSingleLine()
            hint = "Blank uses the shortcut grid"
            setText(prefs.getString("homepage", ""))
        }
        textDialog(context, "Homepage", input) save@{ text ->
            val value = text.trim()
            if (value.isNotEmpty() && !WebAddress.isValid(value)) {
                input.error = "Enter a full HTTP or HTTPS URL"
                return@save false
            }
            prefs.edit().putString("homepage", value).apply()
            true
        }
    }

    fun voiceLanguage() {
        AlertDialog.Builder(context).setTitle("Offline voice language")
            .setSingleChoiceItems(SpeechModel.LABELS, prefs.getInt("offlineLanguage", 0)) { dialog, choice ->
                prefs.edit().putInt("offlineLanguage", choice).apply()
                dialog.dismiss()
                context.toast("Voice language: ${SpeechModel.LABELS[choice]}")
            }.setNegativeButton("Cancel", null).show()
    }

    fun handsFreeConsent(start: () -> Unit) {
        AlertDialog.Builder(context).setTitle("Hands-free session")
            .setMessage("The microphone stays on in FreeWave for up to five minutes. Say “FreeWave” followed by your request. Audio stays on this device. Say “FreeWave stop listening” or tap Stop to end.")
            .setPositiveButton("Start") { _, _ -> start() }
            .setNegativeButton("Cancel", null).show()
    }
}
