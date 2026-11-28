package com.patronhubdevs.keyboard.emoji

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.patronhubdevs.keyboard.keyboard.PanelKit
import com.patronhubdevs.keyboard.theme.KeyboardPalette

/** Emoji picker shown in place of the keys. */
@SuppressLint("ViewConstructor")
class EmojiPanel(
    context: Context,
    private val recents: () -> List<String>,
    private val onEmoji: (String) -> Unit,
    private val onBackspace: () -> Unit,
    private val onClose: () -> Unit,
) : LinearLayout(context) {

    private var palette = KeyboardPalette.LIGHT
    private val tabs = LinearLayout(context)
    private val grid = GridView(context)
    private val bottom = LinearLayout(context)
    private var current: List<String> = emptyList()
    private var selected = 0
    private val glyphPaint = Paint()

    /** Emoji the installed font can draw (checked once; older Android lacks newer emoji). */
    private val supported: List<EmojiData.Category> by lazy {
        EmojiData.categories.map { c -> EmojiData.Category(c.title, c.icon, c.emoji.filter { glyphPaint.hasGlyph(it) }) }
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = current.size
        override fun getItem(position: Int) = current[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val tv = (convertView as? TextView) ?: TextView(context).apply {
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                minHeight = PanelKit.dp(context, 46f)
            }
            tv.text = current[position]
            tv.setTextColor(palette.text)
            return tv
        }
    }

    init {
        orientation = VERTICAL
        val tabScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(tabs) }
        addView(tabScroll, LayoutParams(LayoutParams.MATCH_PARENT, PanelKit.dp(context, 42f)))
        grid.numColumns = GridView.AUTO_FIT
        grid.columnWidth = PanelKit.dp(context, 46f)
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.adapter = adapter
        grid.setOnItemClickListener { _, _, pos, _ -> onEmoji(current[pos]) }
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        bottom.orientation = HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        val pad = PanelKit.dp(context, 6f)
        bottom.setPadding(pad, pad, pad, pad)
        addView(bottom, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun setPalette(p: KeyboardPalette) {
        palette = p
        setBackgroundColor(p.background)
        rebuildChrome()
    }

    /** Called each time the panel is shown so "Recent" is up to date. */
    fun refresh() {
        rebuildChrome()
        val hasRecents = recents().isNotEmpty()
        select(if (hasRecents) 0 else 1)
    }

    private fun categoryList(): List<Pair<String, List<String>>> =
        listOf("🕘" to recents()) + supported.map { it.icon to it.emoji }

    private fun select(i: Int) {
        val cats = categoryList()
        selected = i.coerceIn(0, cats.size - 1)
        current = cats[selected].second
        adapter.notifyDataSetChanged()
        grid.setSelection(0)
        for (t in 0 until tabs.childCount) {
            tabs.getChildAt(t).background = if (t == selected) PanelKit.rounded(palette.functionalKey, PanelKit.dp(context, 16f).toFloat()) else null
        }
    }

    private fun rebuildChrome() {
        tabs.removeAllViews()
        for ((i, cat) in categoryList().withIndex()) {
            val tv = TextView(context).apply {
                text = cat.first
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                val h = PanelKit.dp(context, 10f)
                setPadding(h, 0, h, 0)
                contentDescription = if (i == 0) "Recent" else supported[i - 1].title
                setOnClickListener { select(i) }
            }
            tabs.addView(tv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        }
        bottom.removeAllViews()
        bottom.addView(PanelKit.chip(context, "ABC", palette).apply { setOnClickListener { onClose() } })
        bottom.addView(View(context), LayoutParams(0, 1, 1f))
        bottom.addView(PanelKit.chip(context, "⌫", palette).apply {
            contentDescription = "Delete"
            setOnClickListener { onBackspace() }
        })
    }
}
