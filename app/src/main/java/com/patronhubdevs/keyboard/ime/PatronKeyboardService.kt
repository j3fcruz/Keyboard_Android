package com.patronhubdevs.keyboard.ime

import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.patronhubdevs.keyboard.KeyboardApp
import com.patronhubdevs.keyboard.clipboard.ClipboardPanel
import com.patronhubdevs.keyboard.emoji.EmojiPanel
import com.patronhubdevs.keyboard.keyboard.Key
import com.patronhubdevs.keyboard.keyboard.KeyType
import com.patronhubdevs.keyboard.keyboard.KeyboardMode
import com.patronhubdevs.keyboard.keyboard.KeyboardView
import com.patronhubdevs.keyboard.keyboard.LayoutFactory
import com.patronhubdevs.keyboard.keyboard.PreviewOverlay
import com.patronhubdevs.keyboard.settings.KeyboardSettings
import com.patronhubdevs.keyboard.settings.ThemeMode
import com.patronhubdevs.keyboard.suggestions.SuggestionResult
import com.patronhubdevs.keyboard.theme.KeyboardPalette
import com.patronhubdevs.keyboard.ui.SettingsActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The keyboard. Owns the views and wires them to [InputLogic], which does all text work.
 * Nothing typed here leaves the device: there is no network code in this app.
 */
class PatronKeyboardService : InputMethodService(), InputLogic.Listener {

    private lateinit var app: KeyboardApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var bridge: InputConnectionBridge
    private lateinit var logic: InputLogic
    private lateinit var feedback: Feedback

    private var settings = KeyboardSettings()
    private var profile = EditorProfile()

    private var root: FrameLayout? = null
    private var topBar: TopBarView? = null
    private var keyboardView: KeyboardView? = null
    private var panelHost: FrameLayout? = null
    private var emojiPanel: EmojiPanel? = null
    private var clipboardPanel: ClipboardPanel? = null
    private var overlay: PreviewOverlay? = null

    private enum class Panel { KEYS, EMOJI, CLIPBOARD }
    private var panel = Panel.KEYS
    private var lastResult: SuggestionResult? = null
    private var slotValues: List<String?> = emptyList()

    override fun onCreate() {
        super.onCreate()
        app = KeyboardApp.from(application)
        app.ensureLoaded()
        bridge = InputConnectionBridge(this)
        logic = InputLogic(bridge, app.vocabulary, this)
        feedback = Feedback(getSystemService(AudioManager::class.java))
        scope.launch { app.settingsStore.settings.collect { applySettings(it) } }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    // ---- views -----------------------------------------------------------------------

    override fun onCreateInputView(): View {
        val ctx = this
        val kv = KeyboardView(ctx)
        val tb = TopBarView(ctx)
        val host = FrameLayout(ctx)
        val ov = PreviewOverlay(ctx)
        val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        column.addView(tb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        host.addView(kv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        column.addView(host, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val r = FrameLayout(ctx)
        r.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        r.addView(ov, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        r.setOnApplyWindowInsetsListener { v, insets ->
            val bottom = if (Build.VERSION.SDK_INT >= 30) {
                insets.getInsets(WindowInsets.Type.navigationBars()).bottom
            } else {
                @Suppress("DEPRECATION") insets.systemWindowInsetBottom
            }
            v.setPadding(0, 0, 0, bottom)
            insets
        }

        kv.listener = keyListener
        kv.topHeadroomPx = TopBarView.HEIGHT_DP * resources.displayMetrics.density
        tb.listener = topBarListener
        root = r; topBar = tb; keyboardView = kv; panelHost = host; overlay = ov
        emojiPanel = null; clipboardPanel = null
        panel = Panel.KEYS
        refreshAll()
        return r
    }

    private val keyListener = object : KeyboardView.Listener {
        override fun onKeyDown(key: Key) { keyboardView?.let { feedback.onKeyDown(it, key) } }

        override fun onKey(key: Key) {
            when (key.type) {
                KeyType.EMOJI -> showPanel(Panel.EMOJI)
                KeyType.LANGUAGE -> switchLanguage()
                else -> logic.onKey(key)
            }
        }

        override fun onAlternate(text: String) = logic.onChar(text)
        override fun onBackspaceRepeat(word: Boolean) = logic.onBackspace(wholeWord = word)

        override fun onSpaceLongPress() {
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        }

        override fun onCursorDrag(steps: Int) {
            logic.finishComposingAsTyped()
            val code = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            repeat(kotlin.math.abs(steps)) { sendDownUpKeyEvents(code) }
            bridge.tracker.invalidate()
        }

        override fun onPreview(state: KeyboardView.KeyPreview?) {
            val kv = keyboardView ?: return
            overlay?.show(state, kv)
        }
    }

    private val topBarListener = object : TopBarView.Listener {
        override fun onSuggestionPicked(index: Int) {
            slotValues.getOrNull(index)?.let { logic.pickSuggestion(it) }
        }

        override fun onSuggestionLongPressed(index: Int) {
            val word = slotValues.getOrNull(index) ?: return
            val result = lastResult
            if (result != null && word == result.typed && !result.typedIsValid) {
                // Long-press the literal word to keep it: add to the personal dictionary.
                KeyboardSettings.cleanWord(word)?.let { w ->
                    scope.launch { app.settingsStore.update { it.copy(personalDictionary = com.patronhubdevs.keyboard.settings.WordList.add(it.personalDictionary, w)) } }
                }
            }
            logic.pickSuggestion(word)
        }

        override fun onTool(tool: TopBarView.Tool) {
            when (tool) {
                TopBarView.Tool.EMOJI -> showPanel(if (panel == Panel.EMOJI) Panel.KEYS else Panel.EMOJI)
                TopBarView.Tool.CLIPBOARD -> showPanel(if (panel == Panel.CLIPBOARD) Panel.KEYS else Panel.CLIPBOARD)
                TopBarView.Tool.NUMBER_ROW -> scope.launch { app.settingsStore.update { it.copy(numberRow = !it.numberRow) } }
                TopBarView.Tool.SETTINGS -> openSettings()
                TopBarView.Tool.HIDE -> requestHideSelf(0)
            }
        }
    }

    private fun openSettings() {
        val i = Intent(this, SettingsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        requestHideSelf(0)
        startActivity(i)
    }

    private fun switchLanguage() {
        val next = settings.languageMode.next()
        logic.finishComposingAsTyped()
        scope.launch { app.settingsStore.update { it.copy(languageMode = next) } }
    }

    private fun showPanel(p: Panel) {
        val host = panelHost ?: return
        val kv = keyboardView ?: return
        if (p != Panel.KEYS) logic.finishComposingAsTyped()
        panel = p
        kv.cancelAll()
        val height = kv.height.takeIf { it > 0 } ?: kv.measuredHeight
        for (i in host.childCount - 1 downTo 1) host.removeViewAt(i)
        kv.visibility = if (p == Panel.KEYS) View.VISIBLE else View.INVISIBLE
        val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height)
        when (p) {
            Panel.KEYS -> topBar?.showToolbar(null, settings.numberRow)
            Panel.EMOJI -> {
                val ep = emojiPanel ?: EmojiPanel(
                    this,
                    recents = { app.recentEmoji.list() },
                    onEmoji = { e -> logic.onText(e); app.recentEmoji.use(e) },
                    onBackspace = { logic.onBackspace() },
                    onClose = { showPanel(Panel.KEYS) },
                ).also { emojiPanel = it }
                ep.setPalette(palette())
                ep.refresh()
                host.addView(ep, lp)
                topBar?.showToolbar(TopBarView.Tool.EMOJI, settings.numberRow)
            }
            Panel.CLIPBOARD -> {
                val cp = clipboardPanel ?: ClipboardPanel(
                    this, app.clipboardHistory,
                    onPaste = { text -> logic.onText(text) },
                    onClose = { showPanel(Panel.KEYS) },
                ).also { clipboardPanel = it }
                cp.setPalette(palette())
                cp.refresh()
                host.addView(cp, lp)
                topBar?.showToolbar(TopBarView.Tool.CLIPBOARD, settings.numberRow)
            }
        }
    }

    // ---- lifecycle -------------------------------------------------------------------

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        profile = EditorProfile.from(attribute.inputType, attribute.imeOptions)
        bridge.reset(attribute.initialSelStart, attribute.initialSelEnd)
        logic.config = effectiveConfig()
        logic.startInput(profile)
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (panel != Panel.KEYS) showPanel(Panel.KEYS)
        refreshAll()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        currentInputConnection?.finishComposingText()
        logic.finishInput()
        keyboardView?.cancelAll()
        if (panel != Panel.KEYS) showPanel(Panel.KEYS)
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        logic.finishInput()
        super.onFinishInput()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        bridge.selStart = newSelStart
        bridge.selEnd = newSelEnd
        if (bridge.tracker.isBelated(newSelStart, newSelEnd, candidatesEnd)) {
            logic.updateAutoShift()
            return
        }
        bridge.tracker.reset(newSelStart, newSelEnd)
        logic.onCursorMovedExternally()
        logic.onSelectionChanged(newSelStart, newSelEnd, if (logic.composingText.isEmpty()) newSelStart else candidatesEnd)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshAll()
    }

    /** Never go full-screen in landscape; the app's own field stays visible. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    // ---- InputLogic.Listener ---------------------------------------------------------

    override fun onSuggestions(result: SuggestionResult?) {
        lastResult = result
        val tb = topBar ?: return
        if (result == null || panel != Panel.KEYS) {
            slotValues = emptyList()
            tb.showToolbar(null, settings.numberRow)
            return
        }
        val autoOn = settings.autoCorrect && profile.allowAutoCorrect
        val values = result.slots(autoOn)
        slotValues = values
        val pending = autoOn && result.autoCorrect != null
        val display = values.mapIndexed { i, w -> if (w != null && pending && i == 0) "“$w”" else w }
        tb.showSuggestions(display, centreIsCommit = pending || result.typedIsValid)
    }

    override fun onShiftChanged(state: ShiftState) { keyboardView?.setShiftState(state) }

    override fun onModeChanged(mode: KeyboardMode) { rebuildLayout() }

    // ---- settings and appearance -----------------------------------------------------

    private fun effectiveConfig() = settings.toLogicConfig()

    private suspend fun applySettings(s: KeyboardSettings) {
        settings = s
        val vocabulary = app.vocabulary
        vocabulary.mode = s.languageMode
        vocabulary.personal.setWords(s.personalDictionary)
        vocabulary.personal.shortcuts = s.shortcuts
        feedback.haptic = s.haptic
        feedback.sound = s.sound
        logic.config = effectiveConfig()
        logic.invalidateSuggestions()
        refreshAll()
    }

    private fun isNight(): Boolean = when (settings.theme) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    private fun palette() = if (isNight()) KeyboardPalette.DARK else KeyboardPalette.LIGHT

    private fun refreshAll() {
        val kv = keyboardView ?: return
        val p = palette()
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val baseDp = if (landscape) 40f else 54f
        val scale = settings.heightScale.coerceIn(KeyboardSettings.MIN_HEIGHT_SCALE, KeyboardSettings.MAX_HEIGHT_SCALE)
        kv.rowHeightPx = (baseDp * scale * resources.displayMetrics.density).toInt()
        kv.setAppearance(p, settings.keyBorders, settings.keyShape.radiusDp, settings.keyPopup, settings.keyHints)
        kv.setEnterAction(if (profile.isMultiline && profile.action == EnterAction.NONE) EnterAction.NONE else profile.action)
        kv.setShiftState(logic.shift)
        topBar?.setPalette(p)
        overlay?.setPalette(p)
        root?.setBackgroundColor(p.background)
        emojiPanel?.setPalette(p)
        clipboardPanel?.setPalette(p)
        rebuildLayout()
        if (panel == Panel.KEYS && lastResult == null) topBar?.showToolbar(null, settings.numberRow)
    }

    private fun rebuildLayout() {
        val kv = keyboardView ?: return
        val options = LayoutFactory.Options(
            mode = logic.mode,
            variant = profile.variant,
            numberRow = settings.numberRow && logic.mode == KeyboardMode.LETTERS,
            languageKey = settings.languageKey,
            spaceLabel = settings.languageMode.label,
        )
        kv.setKeyboard(LayoutFactory.build(options))
        kv.setShiftState(logic.shift)
    }
}
