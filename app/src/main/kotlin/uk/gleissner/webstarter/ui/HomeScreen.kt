package uk.gleissner.webstarter.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * The start page: voice button, search engine buttons, the text size button and the
 * shortcut grid. Each theme has its own colour. All sizes follow [TextScale].
 */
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
        fun chooseTextSize()
    }

    private lateinit var speak: Button
    private val tiles = mutableListOf<View>()
    /**
     * Where focus goes on the first key press after a touch: the first button still on screen.
     * Without a default, Android picks the address bar and the key is typed into it.
     */
    private var defaultFocus: View? = null
    /** Each theme's heading and its first tile, for jumping between themes. */
    private val sections = mutableListOf<Pair<View, View>>()
    private val tileSize = 16f * TextScale.factor

    val view = ScrollView(context).apply {
        setBackgroundColor(Palette.SURFACE)
        isFocusableInTouchMode = true
    }

    init {
        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(5), context.dp(2), context.dp(5), context.dp(8))
        }
        view.addView(grid)
        addSpeakButton(grid)
        addSearchButtons(grid)
        val index = LinearLayout(context)
        grid.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            // The fade shows that the strip scrolls; a chip cut at the edge is not an overflow.
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(context.dp(40))
            addView(index)
        })
        addShortcuts(grid, sites)
        addThemeIndex(index, sites)
        follow(0)
        view.setOnScrollChangeListener { _, _, y, _, _ -> follow(y) }
    }

    private fun follow(scrollY: Int) {
        val target = if (scrollY == 0) speak
            else tiles.firstOrNull { (it.parent as View).top >= scrollY } ?: tiles.lastOrNull() ?: speak
        if (target === defaultFocus) return
        defaultFocus?.isFocusedByDefault = false
        target.isFocusedByDefault = true
        defaultFocus = target
    }

    /**
     * Moves to the theme [delta] themes after the one at the top of the screen and focuses
     * its first tile. Keys * and # call this.
     */
    fun jump(delta: Int) {
        if (sections.isEmpty()) return
        val current = sections.indexOfLast { it.first.top <= view.scrollY + 1 }
        show(sections[(current + delta).coerceIn(sections.indices)])
    }

    private fun show(section: Pair<View, View>) {
        section.second.requestFocus()
        view.post { view.smoothScrollTo(0, section.first.top) }
    }

    /** A strip of chips in the theme colours that jump to each theme. */
    private fun addThemeIndex(index: LinearLayout, sites: Array<Array<String>>) {
        val names = sites.map { it[2] }.distinct()
        if (sections.size < 2 || names.size != sections.size) return
        val size = 13f * TextScale.factor
        for ((theme, name) in names.withIndex()) index.addView(Button(context).apply {
            styleAsTile(themeColor(theme))
            textSize = size
            maxLines = 1
            text = name
            contentDescription = "Jump to $name"
            setPadding(context.dp(10), context.dp(4), context.dp(10), context.dp(1))
            setOnClickListener { show(sections[theme]) }
        }, LinearLayout.LayoutParams(-2, context.sp(size) + context.dp(22)).apply {
            setMargins(context.dp(3), context.dp(4), context.dp(3), context.dp(2))
        })
    }

    fun focus() {
        view.scrollTo(0, 0)
        // Buttons refuse focus after a touch. The page then takes it, not the address bar,
        // so that keypad keys keep working as shortcuts.
        // Posted, so it also wins over the focus Android gives the address bar on first layout.
        view.post { if (!speak.requestFocus()) view.requestFocus() }
    }

    private fun addSpeakButton(grid: LinearLayout) {
        val size = 17f * TextScale.factor
        speak = Button(context).apply {
            isAllCaps = false
            text = "Speak to open or search"
            fitText(size)
            val icon = context.getDrawable(context.microphoneIcon())?.mutate()?.apply { setTint(Palette.ON_ACCENT) }
            setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null)
            compoundDrawablePadding = context.dp(8)
            setPadding(context.dp(18), 0, context.dp(18), 0)
            setTextColor(Palette.ON_ACCENT)
            stateListAnimator = null
            background = speakFace()
            contentDescription = "Speak to search offline. Hold to choose language."
            setOnClickListener { actions.speak() }
            setOnLongClickListener { actions.chooseVoiceLanguage(); true }
        }
        grid.addView(speak, LinearLayout.LayoutParams(-1, context.sp(size) + context.dp(32)).apply {
            val margin = context.dp(3)
            setMargins(margin, margin, margin, 0)
        })
    }

    private fun speakFace() = StateListDrawable().apply {
        fun face(color: Int) = GradientDrawable().apply {
            cornerRadius = context.dp(12).toFloat()
            setColor(color)
        }
        val active = face(Palette.ACCENT).apply { setStroke(context.dp(3), Palette.TEXT) }
        addState(intArrayOf(android.R.attr.state_pressed), active)
        addState(intArrayOf(android.R.attr.state_focused), active)
        addState(intArrayOf(), face(Palette.ACCENT_IDLE))
    }

    private fun addSearchButtons(grid: LinearLayout) {
        val search = row(grid)
        val size = 15f * TextScale.factor
        fun add(title: String, label: String, weight: Float, action: () -> Unit) = Button(context).apply {
            styleAsTile(Palette.TOOLBAR_TEXT)
            fitText(size)
            text = title
            contentDescription = label
            tooltipText = label
            setOnClickListener { action() }
            search.addView(this, LinearLayout.LayoutParams(0, context.sp(size) + context.dp(24), weight).apply {
                val margin = context.dp(3)
                setMargins(margin, context.dp(6), margin, 0)
            })
        }
        add("Google", "Search Google", 1f) { actions.search(1) }
        add("DuckDuckGo", "Search DuckDuckGo", 1.3f) { actions.search(0) }
        add("Aa", "Text size", 0.6f) { actions.chooseTextSize() }
    }

    private fun addShortcuts(grid: LinearLayout, sites: Array<Array<String>>) {
        // Columns follow the text size, so a name always fits on two lines.
        val usable = context.resources.displayMetrics.widthPixels - context.dp(10)
        val columns = (usable / (context.sp(tileSize) * 6.2f)).toInt().coerceAtLeast(2)
        val tileHeight = (context.sp(tileSize) * 2.45f).toInt() + context.dp(12)
        var theme = -1
        var category: String? = null
        var column = 0
        var currentRow: LinearLayout? = null
        var pendingHeader: View? = null
        val tileWidth = usable / columns - context.dp(16)
        for ((i, site) in sites.withIndex()) {
            if (site[2] != category) {
                category = site[2]
                theme++
                column = 0
                pendingHeader = if (category.isNotEmpty()) header(category, themeColor(theme)).also(grid::addView) else null
            }
            // A fixed weight sum keeps a short last row aligned with the rows above it.
            if (column++ % columns == 0) currentRow = row(grid).apply { weightSum = columns.toFloat() }
            val tile = Button(context).apply {
                styleAsTile(themeColor(theme))
                // A word wider than the tile would be broken in the middle, so shrink to fit it.
                textSize = tileSize
                val longest = site[0].split(' ').maxOf { paint.measureText(it) }
                fitText(tileSize * (tileWidth / longest).coerceAtMost(1f), 2)
                gravity = Gravity.CENTER
                text = label(site, i)
                contentDescription = if (i < KEYPAD_SHORTCUTS) "${site[0]}, key ${i + 1}" else site[0]
                setOnClickListener { actions.open(site[1]) }
            }
            tiles.add(tile)
            pendingHeader?.let { sections.add(it to tile) }
            pendingHeader = null
            val margin = context.dp(3)
            currentRow?.addView(tile, LinearLayout.LayoutParams(0, tileHeight, 1f).apply {
                setMargins(margin, margin, margin, margin)
            })
        }
    }

    /** A theme heading: a short bar and the name, both in the theme colour. */
    private fun header(name: String, color: Int) = TextView(context).apply {
        val size = 13f * TextScale.factor
        text = name.uppercase()
        textSize = size
        maxLines = 2
        letterSpacing = 0.08f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(color)
        val bar = GradientDrawable().apply {
            cornerRadius = context.dp(2).toFloat()
            setColor(color)
            setSize(context.dp(4), context.sp(size))
        }
        setCompoundDrawablesWithIntrinsicBounds(bar, null, null, null)
        compoundDrawablePadding = context.dp(7)
        setPadding(context.dp(4), context.dp(14), 0, context.dp(3))
    }

    /** The tile text: optional icon, name and, for the first nine, the keypad digit that opens it. */
    private fun label(site: Array<String>, index: Int): CharSequence {
        val name = if (site[3].isEmpty()) site[0] else "${site[3]} ${site[0]}"
        if (index >= KEYPAD_SHORTCUTS) return name
        return SpannableString("${index + 1}  $name").apply {
            setSpan(StyleSpan(Typeface.BOLD), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(RelativeSizeSpan(0.8f), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private companion object {
        /** Keys 1-9 open the first nine shortcuts, which show their digit. */
        const val KEYPAD_SHORTCUTS = 9
    }
}
