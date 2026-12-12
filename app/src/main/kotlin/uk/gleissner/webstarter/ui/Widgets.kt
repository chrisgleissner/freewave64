package uk.gleissner.webstarter.ui

import android.content.Context
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.math.roundToInt

internal object Palette {
    val SURFACE = 0xff102436.toInt()
    val TEXT = 0xfff3fbff.toInt()
    val TOOLBAR_TEXT = 0xff93f5ea.toInt()
    val ACCENT = 0xff9bf2e0.toInt()
    val ACCENT_IDLE = 0xff60bcb7.toInt()
    val ON_ACCENT = 0xff112436.toInt()
}

internal fun Context.dp(n: Int) = (resources.displayMetrics.density * n).roundToInt()

internal fun Context.toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

internal fun Context.microphoneIcon() = resources.getIdentifier("microphone", "drawable", packageName)

/** Appends a full-width horizontal row to [parent]. */
internal fun row(parent: LinearLayout) = LinearLayout(parent.context).apply {
    isBaselineAligned = false
    parent.addView(this, -1, -2)
}

/** Appends an equal-width borderless button to [row]. */
internal fun key(row: LinearLayout, title: String, label: String, action: () -> Unit) =
    Button(row.context, null, android.R.attr.borderlessButtonStyle).apply {
        text = title
        textSize = 18f
        contentDescription = label
        setTextColor(Palette.TOOLBAR_TEXT)
        setPadding(0, 0, 0, 0)
        setOnClickListener { action() }
        row.addView(this, LinearLayout.LayoutParams(0, context.dp(44), 1f))
    }
