package uk.gleissner.webstarter.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.Button

/**
 * One colour per theme, assigned in the order the themes appear. The order matches the
 * bundled list: retro (violet), watch (pink), art (tangerine), nature (green), news (red),
 * ideas (amber), developer (cyan), reference (blue), travel (lime), culture (purple),
 * mail (slate) and shopping (mint). Lists with more themes reuse the colours from the start.
 */
internal val THEME_COLORS = intArrayOf(
    0xff9a95ff.toInt(), 0xffff6fae.toInt(), 0xffff9f4a.toInt(), 0xff62d68a.toInt(),
    0xffff6262.toInt(), 0xffffd166.toInt(), 0xff45d9e6.toInt(), 0xff6aa9ff.toInt(),
    0xffc8df5a.toInt(), 0xffc98bff.toInt(), 0xffa9bdd1.toInt(), 0xff4fe3b8.toInt()
)

private fun mix(color: Int, share: Float): Int {
    fun channel(a: Int, b: Int) = (a * share + b * (1 - share)).toInt()
    return Color.rgb(
        channel(Color.red(color), Color.red(Palette.SURFACE)),
        channel(Color.green(color), Color.green(Palette.SURFACE)),
        channel(Color.blue(color), Color.blue(Palette.SURFACE))
    )
}

private fun rounded(context: Context, color: Int) = GradientDrawable().apply {
    cornerRadius = context.dp(9).toFloat()
    setColor(color)
}

/** Theme colour for the [index]th theme of the list. */
internal fun themeColor(index: Int) = THEME_COLORS[index % THEME_COLORS.size]

/** A tile tinted with [color] and a stripe along the top. Focused or pressed, it fills with [color]. */
private fun tileFace(context: Context, color: Int): RippleDrawable {
    fun resting() = LayerDrawable(arrayOf(rounded(context, color), rounded(context, mix(color, 0.22f)))).apply {
        setLayerInset(1, 0, context.dp(3), 0, 0)
    }
    fun active() = rounded(context, color).apply { setStroke(context.dp(2), Palette.TEXT) }
    val states = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), active())
        addState(intArrayOf(android.R.attr.state_focused), active())
        addState(intArrayOf(), resting())
    }
    return RippleDrawable(ColorStateList.valueOf(mix(color, 0.6f)), states, null)
}

/** Replaces the platform button look with a flat rounded tile in the colour of its theme. */
internal fun Button.styleAsTile(color: Int) {
    background = tileFace(context, color)
    stateListAnimator = null
    isAllCaps = false
    minWidth = 0
    minimumWidth = 0
    minHeight = 0
    minimumHeight = 0
    includeFontPadding = false
    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    setTextColor(ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_focused), intArrayOf()),
        intArrayOf(Palette.ON_ACCENT, Palette.ON_ACCENT, Palette.TEXT)))
    setPadding(context.dp(5), context.dp(4), context.dp(5), context.dp(1))
}
