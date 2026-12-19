package com.parclips.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.parclips.core.ClipRules

/** What the keyboard view asks of the input method. */
interface KeyActions {
    fun type(text: String)
    fun backspace()
    fun enter()
    fun nextKeyboard()
    fun pickKeyboard()
    fun openApp()
    fun paste(clip: Clip)
    fun pin(clip: Clip)
    fun delete(clip: Clip)
    fun clipboardOpened()
    val offerSwitchKey: Boolean
}

/**
 * The keyboard: a plain QWERTY layout like Gboard's, a small toolbar, and the clipboard panel.
 * Built in code so it stays light and has no layout files.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class KeyboardView(context: Context, private val actions: KeyActions) : LinearLayout(context) {

    private enum class Shift { OFF, ONCE, LOCK }
    private sealed class Key(val weight: Float) {
        class Char(val c: String, val alt: String? = null) : Key(1f)
        object ShiftKey : Key(1.45f)
        object Back : Key(1.45f)
        object Symbols : Key(1.45f)
        object Letters : Key(1.45f)
        object Space : Key(4.6f)
        object Enter : Key(1.45f)
        object Globe : Key(1f)
    }

    private val rowsLetters = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val rowsSymbols = listOf("1234567890", "@#\$_&-+()/", "*\"':;!?")

    private var symbols = false
    private var shift = Shift.OFF
    private var lastShiftTap = 0L
    private var enterLabel: String? = null
    private var panelOpen = false
    private var clips: List<Clip> = emptyList()
    private var signedIn = false
    private var accountsOn = false

    private val keyH = dp(50)
    private val rowGap = dp(9)
    private val bodyH = keyH * 4 + rowGap * 3 + dp(10)

    private val toolbar = LinearLayout(context)
    private val clipBtn = FrameLayout(context)
    private val clipIcon = Icon(Icon.Kind.CLIPBOARD, Pal.BODY)
    private val badge = context.text("", 11f, Pal.INK, Type.bold)
    private val hint = context.text("parclips", 13f, Pal.MUTED, Type.medium)
    private val body = FrameLayout(context)
    private val keys = LinearLayout(context)
    private val panel = LinearLayout(context)
    private val panelList = LinearLayout(context)


    // ---------- toolbar ----------

    private fun iconButton(icon: Icon, desc: String, onTap: () -> Unit): ImageView = ImageView(context).apply {
        setImageDrawable(icon)
        contentDescription = desc
        val pad = dp(10)
        setPadding(pad, pad, pad, pad)
        background = pressable(0x00000000, dp(12).toFloat())
        setOnClickListener { haptic(this); onTap() }
    }

    private fun buildToolbar() {
        toolbar.orientation = HORIZONTAL
        toolbar.gravity = Gravity.CENTER_VERTICAL
        val ib = iconButton(clipIcon, "Clipboard") { togglePanel() }
        clipBtn.addView(ib, FrameLayout.LayoutParams(dp(48), dp(42)))
        badge.background = rounded(Pal.ORANGE, dp(9).toFloat())
        badge.gravity = Gravity.CENTER
        badge.minWidth = dp(18)
        badge.setPadding(dp(5), 0, dp(5), 0)
        badge.visibility = GONE
        clipBtn.addView(badge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(18)).apply {
            gravity = Gravity.TOP or Gravity.END; topMargin = dp(2); rightMargin = dp(4)
        })
        toolbar.addView(clipBtn, lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)))

        hint.gravity = Gravity.CENTER
        hint.maxLines = 1
        hint.ellipsize = TextUtils.TruncateAt.END
        hint.setPadding(dp(12), 0, dp(12), 0)
        toolbar.addView(hint, lp(0, dp(34), 1f).margins(l = dp(6), r = dp(6)))

        toolbar.addView(iconButton(Icon(Icon.Kind.GEAR, Pal.BODY), "parclips settings") { actions.openApp() }, lp(dp(48), dp(42)))
        addView(toolbar, lp(h = dp(44)).margins(b = dp(2)))
    }

    /** Shows the newest clip as a one-tap paste, the way Gboard suggests a fresh copy. */
    fun setSuggestion(clip: Clip?, fromComputer: Boolean) {
        if (panelOpen) {
            hint.text = "Tap a clip to paste it"
            hint.background = null
            hint.setTextColor(Pal.MUTED)
            hint.setOnClickListener(null)
            hint.isClickable = false
            return
        }
        if (clip == null) {
            hint.text = if (signedIn) "parclips · synced" else "parclips"
            hint.background = null
            hint.setTextColor(Pal.MUTED)
            hint.setOnClickListener(null)
            hint.isClickable = false
            return
        }
        val label = (if (fromComputer) "From computer: " else "Paste: ") + ClipRules.preview(clip.content, 60)
        hint.text = label
        hint.setTextColor(Pal.TINT_TEXT)
        hint.background = pressable(Pal.TINT, dp(17).toFloat())
        hint.contentDescription = "Paste " + ClipRules.preview(clip.content, 60)
        hint.setOnClickListener { haptic(it); actions.paste(clip) }
    }

    // ---------- keys ----------

    fun setEnterLabel(label: String?) { enterLabel = label; if (!panelOpen) drawKeys() }

    fun setAutoShift(on: Boolean) {
        if (symbols || shift == Shift.LOCK) return
        val want = if (on) Shift.ONCE else Shift.OFF
        if (want != shift) { shift = want; drawKeys() }
    }

    fun resetLayout() { hidePreview(); resetLayoutInner() }
    private fun resetLayoutInner() { symbols = false; if (shift != Shift.LOCK) shift = Shift.OFF; showPanel(false) }

    private fun keyBg(dark: Boolean, accent: Boolean = false): LayerDrawable {
        val r = dp(8).toFloat()
        val face = when { accent -> Pal.BUTTON; dark -> Pal.KEY_DARK; else -> Pal.KEY }
        val shadow = rounded(Pal.KEY_SHADOW, r)
        val top = pressable(face, r, ripple = if (accent) 0x33FFFFFF else 0x22000000)
        return LayerDrawable(arrayOf(shadow, top)).apply { setLayerInset(1, 0, 0, 0, dp(1.5f)) }
    }

    private fun drawKeys() {
        keys.removeAllViews()
        val rows = if (symbols) rowsSymbols else rowsLetters
        rows.forEachIndexed { i, r ->
            val row = mutableListOf<Key>()
            if (i == 2) row.add(if (symbols) Key.Letters else Key.ShiftKey)
            r.forEachIndexed { j, ch ->
                // Like Gboard: hold a top-row letter for its number.
                val alt = if (!symbols && i == 0) "1234567890"[j].toString() else null
                row.add(Key.Char(ch.toString(), alt))
            }
            if (i == 2) row.add(Key.Back)
            addRow(row, inset = i == 1 && !symbols)
        }
        val last = mutableListOf<Key>(if (symbols) Key.Letters else Key.Symbols)
        if (actions.offerSwitchKey) last.add(Key.Globe)
        last.add(Key.Char(","))
        last.add(Key.Space)
        last.add(Key.Char("."))
        last.add(Key.Enter)
        addRow(last, inset = false)
    }

    private fun addRow(row: List<Key>, inset: Boolean) {
        val line = LinearLayout(context)
        line.orientation = HORIZONTAL
        line.clipChildren = false
        line.gravity = Gravity.CENTER_HORIZONTAL
        if (inset) line.setPadding(dp(16), 0, dp(16), 0)
        row.forEach { k -> line.addView(keyView(k), lp(0, keyH, k.weight).margins(l = dp(2.5f), r = dp(2.5f))) }
        keys.addView(line, lp(h = keyH).margins(b = rowGap))
    }

    private fun keyView(k: Key): View {
        val v: View = when (k) {
            is Key.Char -> KeyText(context, k.alt).apply {
                text = if (shift != Shift.OFF && !symbols) k.c.uppercase() else k.c
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 21f); setTextColor(Pal.INK); typeface = Type.regular
                gravity = Gravity.CENTER; background = keyBg(false)
                contentDescription = k.c
            }
            Key.ShiftKey -> ImageView(context).apply {
                setImageDrawable(Icon(if (shift == Shift.LOCK) Icon.Kind.SHIFT_LOCK else Icon.Kind.SHIFT, if (shift == Shift.OFF) Pal.INK else Pal.BG, filled = shift != Shift.OFF))
                background = if (shift == Shift.OFF) keyBg(true) else rounded(Pal.INK, dp(8).toFloat())
                contentDescription = when (shift) { Shift.OFF -> "Shift"; Shift.ONCE -> "Shift on"; Shift.LOCK -> "Caps lock on" }
                pad(this, 13)
            }
            Key.Back -> ImageView(context).apply { setImageDrawable(Icon(Icon.Kind.BACKSPACE, Pal.INK)); background = keyBg(true); contentDescription = "Delete"; pad(this, 12) }
            Key.Symbols, Key.Letters -> context.text(if (k == Key.Symbols) "?123" else "ABC", 15f, Pal.INK, Type.bold).apply {
                gravity = Gravity.CENTER; background = keyBg(true)
                contentDescription = if (k == Key.Symbols) "Numbers and symbols" else "Letters"
            }
            Key.Globe -> ImageView(context).apply { setImageDrawable(Icon(Icon.Kind.GLOBE, Pal.INK)); background = keyBg(true); contentDescription = "Next keyboard"; pad(this, 13) }
            Key.Space -> context.text("parclips", 13f, Pal.MUTED, Type.medium).apply { gravity = Gravity.CENTER; background = keyBg(false); contentDescription = "Space" }
            Key.Enter -> {
                val label = enterLabel
                if (label == null || label == "Search") ImageView(context).apply {
                    setImageDrawable(Icon(if (label == null) Icon.Kind.ENTER else Icon.Kind.SEARCH, 0xFFFFFFFF.toInt()))
                    background = keyBg(false, true); contentDescription = label ?: "Enter"; pad(this, 12)
                }
                else context.text(label, 15f, 0xFFFFFFFF.toInt(), Type.bold).apply { gravity = Gravity.CENTER; background = keyBg(false, true); contentDescription = label }
            }
        }
        v.isClickable = true
        v.isFocusable = false
        attachTouch(v, k)
        return v
    }

    private fun label(k: Key.Char) = if (shift != Shift.OFF && !symbols) k.c.uppercase() else k.c

    /** The bubble that pops up over a pressed key, so you can see the letter under your thumb. */
    private val preview: TextView = context.text("", 28f, Pal.INK, Type.regular).apply {
        gravity = Gravity.CENTER or Gravity.TOP
        setPadding(0, dp(8), 0, 0)
        background = rounded(0xFFFFFFFF.toInt(), dp(12).toFloat(), dp(1), Pal.LINE)
        elevation = dp(6).toFloat()
        visibility = GONE
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val loc = IntArray(2)
    private val bodyLoc = IntArray(2)

    private fun showPreview(key: View, text: String) {
        if (preview.parent == null) body.addView(preview, FrameLayout.LayoutParams(0, 0))
        val w = key.width + dp(14)
        val h = key.height + dp(30)
        key.getLocationInWindow(loc); body.getLocationInWindow(bodyLoc)
        val lpv = preview.layoutParams
        if (lpv.width != w || lpv.height != h) { lpv.width = w; lpv.height = h; preview.layoutParams = lpv }
        preview.translationX = (loc[0] - bodyLoc[0] - dp(7)).toFloat()
        preview.translationY = (loc[1] - bodyLoc[1] - dp(36)).toFloat()
        preview.text = text
        preview.visibility = VISIBLE
        preview.bringToFront()
    }

    private fun hidePreview() { preview.visibility = GONE }

    private fun pad(v: ImageView, d: Int) { v.setPadding(dp(d), dp(d), dp(d), dp(d)) }

    private fun attachTouch(v: View, k: Key) {
        var repeating: Runnable? = null
        var longPress: Runnable? = null
        var longFired = false
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.isPressed = true
                    haptic(view)
                    longFired = false
                    if (k == Key.Back) {
                        actions.backspace()
                        repeating = object : Runnable {
                            override fun run() { actions.backspace(); view.postDelayed(this, 55) }
                        }.also { view.postDelayed(it, 420) }
                    }
                    if (k == Key.Space) {
                        longPress = Runnable { longFired = true; haptic(view); actions.pickKeyboard() }.also { view.postDelayed(it, 550) }
                    }
                    if (k is Key.Char) {
                        showPreview(view, label(k))
                        val alt = k.alt
                        if (alt != null) longPress = Runnable {
                            longFired = true; haptic(view); showPreview(view, alt); actions.type(alt)
                        }.also { view.postDelayed(it, 380) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.isPressed = false
                    repeating?.let { view.removeCallbacks(it) }; repeating = null
                    longPress?.let { view.removeCallbacks(it) }; longPress = null
                    hidePreview()
                    if (k != Key.Back && !longFired) tap(k)
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    hidePreview()
                    view.isPressed = false
                    repeating?.let { view.removeCallbacks(it) }; repeating = null
                    longPress?.let { view.removeCallbacks(it) }; longPress = null
                    true
                }
                else -> true
            }
        }
        // Screen readers activate keys with a click instead of touch events.
        v.setOnClickListener { if (k == Key.Back) actions.backspace() else tap(k) }
    }

    private fun tap(k: Key) {
        when (k) {
            is Key.Char -> {
                val s = if (shift != Shift.OFF && !symbols) k.c.uppercase() else k.c
                actions.type(s)
                if (shift == Shift.ONCE) { shift = Shift.OFF; drawKeys() }
            }
            Key.ShiftKey -> {
                val now = System.currentTimeMillis()
                shift = when {
                    shift == Shift.LOCK -> Shift.OFF
                    shift == Shift.ONCE && now - lastShiftTap < 350 -> Shift.LOCK
                    shift == Shift.ONCE -> Shift.OFF
                    else -> Shift.ONCE
                }
                lastShiftTap = now
                drawKeys()
            }
            Key.Symbols -> { symbols = true; drawKeys() }
            Key.Letters -> { symbols = false; drawKeys() }
            Key.Space -> actions.type(" ")
            Key.Enter -> actions.enter()
            Key.Globe -> actions.nextKeyboard()
            Key.Back -> actions.backspace()
        }
    }

    private val prefs = Prefs(context)

    private fun haptic(v: View) {
        if (prefs.haptics) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    // ---------- clipboard panel ----------

    private val panelStatus = context.text("", 13f, Pal.TINT_TEXT, Type.bold)
    private val panelAction = context.text("Sign in", 13f, 0xFFFFFFFF.toInt(), Type.bold)

    private fun buildPanelShell() {
        val head = LinearLayout(context)
        head.orientation = HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(12), 0, dp(6), 0)
        head.addView(panelStatus, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        panelAction.gravity = Gravity.CENTER
        panelAction.setPadding(dp(14), 0, dp(14), 0)
        panelAction.background = pressable(Pal.BUTTON, dp(16).toFloat(), ripple = 0x33FFFFFF)
        panelAction.setOnClickListener { actions.openApp() }
        head.addView(panelAction, lp(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)))
        panel.addView(head, lp(h = dp(42)).margins(l = dp(4), r = dp(4), b = dp(6)))

        val scroll = ScrollView(context)
        scroll.isVerticalScrollBarEnabled = false
        panelList.orientation = VERTICAL
        panelList.setPadding(dp(4), 0, dp(4), dp(4))
        scroll.addView(panelList)
        panel.addView(scroll, lp(h = 0, weight = 1f))
    }

    fun setAccount(accountsOn: Boolean, signedIn: Boolean) {
        this.accountsOn = accountsOn
        this.signedIn = signedIn
        if (panelOpen) renderPanel()
    }

    fun setClips(list: List<Clip>, unseen: Int) {
        clips = list
        badge.text = if (unseen > 9) "9+" else unseen.toString()
        badge.visibility = if (unseen > 0 && !panelOpen) VISIBLE else GONE
        if (panelOpen) renderPanel()
    }

    private fun togglePanel() = showPanel(!panelOpen)

    private fun showPanel(open: Boolean) {
        panelOpen = open
        keys.visibility = if (open) GONE else VISIBLE
        panel.visibility = if (open) VISIBLE else GONE
        clipBtn.background = if (open) rounded(0xFFFFFFFF.toInt(), dp(12).toFloat()) else null
        clipIcon.setColor(if (open) Pal.INK else Pal.BODY)
        if (open) { badge.visibility = GONE; actions.clipboardOpened(); renderPanel() }
        setSuggestion(null, false)
        if (!open) drawKeys()
    }

    private fun renderPanel() {
        when {
            signedIn -> {
                panelStatus.text = "Synced to your account"
                panelStatus.setTextColor(Pal.GREEN)
                panelAction.visibility = GONE
            }
            accountsOn -> {
                panelStatus.text = "Saved on this phone only"
                panelStatus.setTextColor(Pal.TINT_TEXT)
                panelAction.visibility = VISIBLE
            }
            else -> {
                panelStatus.text = "Saved on this phone"
                panelStatus.setTextColor(Pal.MUTED)
                panelAction.visibility = GONE
            }
        }
        panelList.removeAllViews()
        if (clips.isEmpty()) {
            val empty = context.text("Nothing copied yet.\nCopy something in any app and it shows up here.", 14f, Pal.MUTED, Type.regular)
            empty.gravity = Gravity.CENTER
            empty.setPadding(dp(16), dp(28), dp(16), dp(16))
            panelList.addView(empty, lp())
            return
        }
        clips.forEach { c -> panelList.addView(clipRow(c), lp(h = ViewGroup.LayoutParams.WRAP_CONTENT).margins(b = dp(7))) }
    }

    private fun clipRow(c: Clip): View {
        val row = LinearLayout(context)
        row.orientation = HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(48)
        val bg = LayerDrawable(arrayOf(rounded(Pal.KEY_SHADOW, dp(12).toFloat()), rounded(Pal.KEY, dp(12).toFloat())))
        bg.setLayerInset(1, 0, 0, 0, dp(1))
        row.background = bg

        val textCol = LinearLayout(context)
        textCol.orientation = VERTICAL
        textCol.setPadding(dp(14), dp(8), dp(4), dp(8))
        textCol.background = pressable(0x00000000, dp(12).toFloat())
        textCol.isClickable = true
        textCol.contentDescription = "Paste " + ClipRules.preview(c.content, 80)
        textCol.setOnClickListener { haptic(it); actions.paste(c) }
        val t = context.text(ClipRules.preview(c.content), 15f, Pal.INK, Type.regular)
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        textCol.addView(t)
        if (c.fromWeb) {
            val tag = context.text("From your computer", 11f, Pal.TINT_TEXT, Type.bold)
            textCol.addView(tag, lp(ViewGroup.LayoutParams.WRAP_CONTENT).margins(t = dp(2)))
        }
        row.addView(textCol, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val pin = iconButton(Icon(Icon.Kind.PIN, if (c.pinned) Pal.BUTTON else Pal.MUTED, filled = c.pinned), if (c.pinned) "Unpin" else "Pin") { actions.pin(c) }
        row.addView(pin, lp(dp(42), dp(44)))
        val del = iconButton(Icon(Icon.Kind.TRASH, Pal.MUTED), "Delete") { actions.delete(c) }
        row.addView(del, lp(dp(42), dp(44)).margins(r = dp(2)))
        return row
    }

    // Runs after every property above is set up, so the builders can use them.
    init {
        orientation = VERTICAL
        setBackgroundColor(Pal.KB)
        setPadding(dp(4), dp(6), dp(4), dp(8))
        buildToolbar()
        keys.orientation = VERTICAL
        keys.setPadding(dp(2), dp(4), dp(2), 0)
        panel.orientation = VERTICAL
        panel.visibility = GONE
        buildPanelShell()
        body.addView(keys, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        body.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Let the key preview bubble draw above the top row.
        clipChildren = false; body.clipChildren = false; keys.clipChildren = false
        addView(body, lp(h = bodyH))
        drawKeys()
        // Keep the bottom row above the gesture bar when the system draws the keyboard edge to edge.
        setOnApplyWindowInsetsListener { v, insets ->
            val nav = if (android.os.Build.VERSION.SDK_INT >= 30)
                insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
            else @Suppress("DEPRECATION") insets.systemWindowInsetBottom
            v.setPadding(dp(4), dp(6), dp(4), dp(8) + nav)
            insets
        }
    }

    val isPanelOpen get() = panelOpen
}

/** A letter key that can show a small second character, like the number on Gboard's top row. */
@SuppressLint("ViewConstructor")
private class KeyText(context: Context, private val hint: String?) : TextView(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Pal.MUTED
        textSize = 10f * context.resources.displayMetrics.scaledDensity
        textAlign = android.graphics.Paint.Align.RIGHT
        typeface = Type.medium
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val h = hint ?: return
        canvas.drawText(h, width - context.dp(6).toFloat(), context.dp(13).toFloat(), paint)
    }
}
