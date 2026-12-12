package uk.gleissner.webstarter.ui

import android.app.AlertDialog
import android.content.Context
import android.widget.EditText

internal fun listDialog(context: Context, title: String, labels: List<String>, choose: (String) -> Unit) {
    AlertDialog.Builder(context).setTitle(title)
        .setItems(labels.toTypedArray()) { _, index -> choose(labels[index]) }.show()
}

/** A dialog with a text field. It stays open until [save] accepts the input. */
internal fun textDialog(
    context: Context,
    title: String,
    input: EditText,
    explanation: String? = null,
    save: (String) -> Boolean
) {
    val dialog = AlertDialog.Builder(context).setTitle(title).setMessage(explanation).setView(input)
        .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create()
    dialog.setOnShowListener {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (save(input.text.toString())) dialog.dismiss()
        }
    }
    dialog.show()
}
