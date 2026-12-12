package uk.gleissner.webstarter.ui

import android.content.Context
import android.content.res.ColorStateList
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** The start page: voice button, search engine buttons and the shortcut grid. */
internal class HomeScreen(
    private val context: Context,
    sites: Array<Array<String>>,
    private val actions: Actions
) {
    interface Actions {
        fun speak()
        fun chooseVoiceLanguage()
        fun search(engine: Int)
        fun open(url: String)
    }

    private lateinit var speak: Button

    val view = ScrollView(context).apply {
        setBackgroundColor(Palette.SURFACE)
        isFocusableInTouchMode = true
    }

    init {
        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(6), 0, context.dp(6), context.dp(4))
        }
        view.addView(grid)
        addSpeakButton(grid)
        val search = row(grid)
        key(search, "Google", "Search Google") { actions.search(1) }
        key(search, "DuckDuckGo", "Search DuckDuckGo") { actions.search(0) }
        addShortcuts(grid, sites)
    }

    fun focus() {
        view.scrollTo(0, 0)
        speak.requestFocus()
    }

    private fun addSpeakButton(grid: LinearLayout) {
        speak = Button(context).apply {
            isAllCaps = false
            text = "Speak to open or search"
            textSize = 17f
            val icon = context.getDrawable(context.microphoneIcon())?.mutate()?.apply { setTint(Palette.ON_ACCENT) }
            setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null)
            compoundDrawablePadding = context.dp(8)
            setPadding(context.dp(18), 0, context.dp(18), 0)
            setTextColor(Palette.ON_ACCENT)
            backgroundTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
                intArrayOf(Palette.ACCENT, Palette.ACCENT_IDLE))
            contentDescription = "Speak to search offline. Hold to choose language."
            setOnClickListener { actions.speak() }
            setOnLongClickListener { actions.chooseVoiceLanguage(); true }
        }
        grid.addView(speak, -1, context.dp(58))
    }

    private fun addShortcuts(grid: LinearLayout, sites: Array<Array<String>>) {
        var column = 0
        var category = ""
        var currentRow: LinearLayout? = null
        for ((i, site) in sites.withIndex()) {
            if (site[2] != category) {
                category = site[2]
                column = 0
                if (category.isNotEmpty()) grid.addView(TextView(context).apply {
                    text = category
                    setTextColor(0xffa8b7f3.toInt())
                    setPadding(context.dp(5), context.dp(8), 0, 0)
                })
            }
            if (column++ % 2 == 0) currentRow = row(grid)
            val button = Button(context).apply {
                isAllCaps = false
                textSize = 15f
                text = if (site[3].isEmpty()) site[0] else "${site[3]} ${site[0]}"
                setTextColor(Palette.TEXT)
                setPadding(0, 0, 0, 0)
                backgroundTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_focused), intArrayOf()),
                    intArrayOf(0xff368880.toInt(), 0xff347f85.toInt(), if (i < 6) 0xff20515c.toInt() else 0xff203c53.toInt()))
                setOnClickListener { actions.open(site[1]) }
            }
            currentRow?.addView(button, LinearLayout.LayoutParams(0, context.dp(51), 1f))
        }
    }
}
