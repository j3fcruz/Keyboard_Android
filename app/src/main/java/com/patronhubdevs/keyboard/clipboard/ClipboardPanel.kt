package com.patronhubdevs.keyboard.clipboard

import android.annotation.SuppressLint
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.patronhubdevs.keyboard.keyboard.PanelKit
import com.patronhubdevs.keyboard.theme.KeyboardPalette

/**
 * Clipboard panel. The system clipboard is read only while this panel is open, i.e. only
 * after the user taps the clipboard button. Clips are added to the history only when the
 * user taps "Keep". The history lives in memory and is never written to storage.
 */
@SuppressLint("ViewConstructor")
class ClipboardPanel(
    context: Context,
    private val history: ClipboardHistory,
    private val onPaste: (String) -> Unit,
    private val onClose: () -> Unit,
) : LinearLayout(context) {

    private var palette = KeyboardPalette.LIGHT
    private val content = LinearLayout(context).apply { orientation = VERTICAL }
    private val bottom = LinearLayout(context)

    init {
        orientation = VERTICAL
        val scroll = ScrollView(context).apply { addView(content) }
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        bottom.orientation = HORIZONTAL
        bottom.gravity = Gravity.CENTER_VERTICAL
        val pad = PanelKit.dp(context, 6f)
        bottom.setPadding(pad, pad, pad, pad)
        addView(bottom, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun setPalette(p: KeyboardPalette) { palette = p; setBackgroundColor(p.background) }

    private data class Current(val text: String, val sensitive: Boolean)

    private fun readSystemClip(): Current? {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return null
        val clip = try { cm.primaryClip } catch (e: SecurityException) { null } ?: return null
        if (clip.itemCount == 0) return null
        val text = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
        if (text.isEmpty()) return null
        return Current(text, isSensitive(clip.description))
    }

    private fun isSensitive(d: ClipDescription?): Boolean {
        val extras: PersistableBundle = d?.extras ?: return false
        val key = if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE"
        return extras.getBoolean(key, false)
    }

    /** Rebuilds the panel. Call when it is shown. */
    fun refresh() {
        content.removeAllViews()
        val pad = PanelKit.dp(context, 10f)
        content.setPadding(pad, pad, pad, pad)

        content.addView(label("Current clipboard", palette.hint, 13f))
        val current = readSystemClip()
        if (current == null) {
            content.addView(label("The clipboard is empty.", palette.text, 15f))
        } else {
            val shown = if (current.sensitive) "•••••• (sensitive content hidden)" else current.text
            content.addView(card(shown) { onPaste(current.text) })
            val actions = LinearLayout(context).apply { orientation = HORIZONTAL }
            actions.addView(PanelKit.chip(context, "Paste", palette, filled = true).apply { setOnClickListener { onPaste(current.text) } })
            if (!current.sensitive) {
                val kept = history.contains(current.text)
                actions.addView(space())
                actions.addView(PanelKit.chip(context, if (kept) "Kept" else "Keep", palette).apply {
                    isEnabled = !kept
                    setOnClickListener { history.add(current.text); refresh() }
                })
            }
            content.addView(actions)
        }

        val items = history.snapshot()
        content.addView(label("Kept clips (memory only, cleared when the keyboard restarts)", palette.hint, 13f).apply {
            setPadding(0, PanelKit.dp(context, 14f), 0, PanelKit.dp(context, 4f))
        })
        if (items.isEmpty()) content.addView(label("Nothing kept yet. Tap Keep to save the current clip here.", palette.text, 14f))
        for (item in items) {
            val row = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(card(item) { onPaste(item) }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            row.addView(PanelKit.chip(context, "✕", palette).apply {
                contentDescription = "Remove"
                setOnClickListener { history.remove(item); refresh() }
            })
            content.addView(row)
        }

        bottom.removeAllViews()
        bottom.addView(PanelKit.chip(context, "ABC", palette).apply { setOnClickListener { onClose() } })
        bottom.addView(View(context), LayoutParams(0, 1, 1f))
        if (items.isNotEmpty()) {
            bottom.addView(PanelKit.chip(context, "Clear kept", palette).apply { setOnClickListener { history.clear(); refresh() } })
        }
    }

    private fun space() = View(context).apply { layoutParams = LayoutParams(PanelKit.dp(context, 8f), 1) }

    private fun label(s: String, color: Int, sp: Float) = TextView(context).apply {
        text = s; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setPadding(0, PanelKit.dp(context, 2f), 0, PanelKit.dp(context, 6f))
    }

    private fun card(s: String, onClick: () -> Unit) = TextView(context).apply {
        // Only a preview is laid out; paste still inserts the full text (KB-12).
        text = if (s.length > PREVIEW_CHARS) s.substring(0, PREVIEW_CHARS) + "…" else s
        maxLines = 3
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(palette.text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        val p = PanelKit.dp(context, 12f)
        setPadding(p, p, p, p)
        background = PanelKit.rounded(palette.key, PanelKit.dp(context, 10f).toFloat())
        val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = PanelKit.dp(context, 6f)
        layoutParams = lp
        setOnClickListener { onClick() }
    }

    companion object {
        private const val PREVIEW_CHARS = 2_000
    }
}
