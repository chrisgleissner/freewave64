package uk.gleissner.webstarter.ui

import android.content.Context
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Overlay shown when a page fails to load. */
internal class ErrorPanel(
    context: Context,
    message: String,
    onRetry: () -> Unit,
    onEdit: () -> Unit,
    onHome: () -> Unit
) {
    private val retry: Button

    val view = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val padding = context.dp(12)
        setPadding(padding, padding, padding, padding)
        setBackgroundColor(Palette.SURFACE)
    }

    init {
        view.addView(TextView(context).apply {
            text = message
            textSize = 16f * TextScale.factor
            setTextColor(Palette.TEXT)
        })
        val actions = row(view)
        retry = key(actions, "Retry", "Retry page", onRetry)
        key(actions, "Edit", "Edit address", onEdit)
        key(actions, "Home", "Home", onHome)
    }

    fun focus() { retry.requestFocus() }
}
