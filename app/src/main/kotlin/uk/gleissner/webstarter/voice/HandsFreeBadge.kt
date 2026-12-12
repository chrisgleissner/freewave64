package uk.gleissner.webstarter.voice

import android.content.res.ColorStateList
import android.text.TextUtils
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import uk.gleissner.webstarter.ui.Palette
import uk.gleissner.webstarter.ui.TextScale
import uk.gleissner.webstarter.ui.dp
import uk.gleissner.webstarter.ui.sp

/** The on-page status button of a hands-free session. Tapping it ends the session. */
internal class HandsFreeBadge(private val page: FrameLayout, private val onStop: () -> Unit) {
    private var button: Button? = null

    fun show(status: String?) {
        if (status == null) {
            button?.let(page::removeView)
            button = null
            return
        }
        val existing = button
        if (existing != null) {
            existing.text = status
            existing.bringToFront()
            return
        }
        button = Button(page.context).apply {
            isAllCaps = false
            text = status
            // The badge is as wide as its text, so it ellipsizes instead of shrinking.
            textSize = 13f * TextScale.factor
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            contentDescription = "Stop hands-free microphone"
            setTextColor(Palette.ON_ACCENT)
            backgroundTintList = ColorStateList.valueOf(Palette.ACCENT)
            setOnClickListener { onStop() }
            page.addView(this, layout())
        }
    }

    /** Adds the badge again after the page's views were removed. */
    fun reattach() { button?.let { page.addView(it, layout()) } }

    fun bringToFront() { button?.bringToFront() }

    private fun layout() = FrameLayout.LayoutParams(-2, page.context.sp(13f * TextScale.factor) + page.context.dp(31), Gravity.TOP or Gravity.END)
}
