package uk.gleissner.webstarter.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.util.TypedValue
import android.text.TextUtils
import android.util.TypedValue.COMPLEX_UNIT_SP
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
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

/** The text size chosen in the app. Every size in the UI is multiplied by [factor]. */
internal object TextScale {
    val LABELS = arrayOf("Small", "Medium (default)", "Large", "Extra large")
    /** Shortcut tile text size per level, in sp. Medium is the reference size. */
    private val TILE_SP = floatArrayOf(14f, 16f, 19f, 22f)
    const val DEFAULT = 1
    var factor = 1f
        private set
    val webZoom get() = (100 * factor).roundToInt()

    fun select(level: Int) { factor = TILE_SP[level.coerceIn(TILE_SP.indices)] / TILE_SP[DEFAULT] }
}

internal fun Context.dp(n: Int) = (resources.displayMetrics.density * n).roundToInt()

internal fun Context.sp(n: Float) =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, n, resources.displayMetrics).roundToInt()

/**
 * Sets [sp] as the text size and lets the text shrink to fit its fixed-size box in at most
 * [lines] lines, so it is never clipped. An ellipsis is the last resort.
 */
internal fun TextView.fitText(sp: Float, lines: Int = 1) {
    maxLines = lines
    ellipsize = TextUtils.TruncateAt.END
    textSize = sp
    setAutoSizeTextTypeUniformWithConfiguration(minOf(10, sp.toInt() - 1), sp.toInt(), 1, COMPLEX_UNIT_SP)
}

/** Text size of toolbar keys, and the row height that fits it. */
internal fun keyTextSize() = 18f * TextScale.factor
internal fun Context.keyHeight() = sp(keyTextSize()) + dp(26)

internal fun Context.toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

internal fun Context.microphoneIcon() = resources.getIdentifier("microphone", "drawable", packageName)

/** Appends a full-width horizontal row to [parent]. */
internal fun row(parent: LinearLayout) = LinearLayout(parent.context).apply {
    isBaselineAligned = false
    parent.addView(this, -1, -2)
}

/** Draws a clear frame around a borderless button while the keys have it selected. */
private fun View.focusable(resting: Drawable) = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply {
        cornerRadius = context.dp(8).toFloat()
        setColor(0x3393f5ea)
        setStroke(context.dp(2), Palette.ACCENT)
    })
    addState(intArrayOf(), resting)
}

/** Appends an equal-width borderless button to [row]. */
internal fun key(row: LinearLayout, title: String, label: String, action: () -> Unit) =
    Button(row.context, null, android.R.attr.borderlessButtonStyle).apply {
        text = title
        fitText(keyTextSize())
        contentDescription = label
        setTextColor(Palette.TOOLBAR_TEXT)
        background = focusable(background)
        setPadding(0, 0, 0, 0)
        setOnClickListener { action() }
        row.addView(this, LinearLayout.LayoutParams(0, context.keyHeight(), 1f))
    }
