package com.parclips.keyboard

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.text.TextUtils
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import com.parclips.core.ClipRules

/**
 * The parclips keyboard. While it is the default keyboard, Android lets it see clipboard changes,
 * so every copy (except ones marked private, like passwords) is saved on the phone and synced when signed in.
 */
class ParclipsIme : InputMethodService(), KeyActions {

    private lateinit var prefs: Prefs
    private lateinit var store: ClipStore
    private var view: KeyboardView? = null
    private var clipboard: ClipboardManager? = null
    private var lastSpaceAt = 0L

    private val onClip = ClipboardManager.OnPrimaryClipChangedListener { saveCurrentClip() }
    private val onSync: () -> Unit = { refresh() }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        store = ClipStore.get(this)
        clipboard = (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.also {
            it.addPrimaryClipChangedListener(onClip)
        }
        Sync.addListener(onSync)
    }

    override fun onDestroy() {
        clipboard?.removePrimaryClipChangedListener(onClip)
        Sync.removeListener(onSync)
        view = null
        super.onDestroy()
    }

    override fun onCreateInputView(): View = KeyboardView(this, this).also { view = it; refresh() }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val v = view ?: return
        if (!restarting) v.resetLayout()
        v.setEnterLabel(enterLabel(info))
        updateShift()
        refresh()
        Sync.kick(this)
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updateShift()
    }

    // ---------- clipboard ----------

    private fun saveCurrentClip() {
        val cm = clipboard ?: return
        val clip = try { cm.primaryClip } catch (e: SecurityException) { null } ?: return
        if (clip.itemCount == 0) return
        val sensitive = isSensitive(clip.description)
        val raw = try { clip.getItemAt(0).coerceToText(this) } catch (e: Exception) { null }
        val text = ClipRules.prepare(raw, sensitive, prefs.saveCopies, prefs.lastSaved) ?: return
        store.add(text, prefs.deviceName)
        prefs.lastSaved = text
        refresh()
        Sync.kick(this, pull = false)
    }

    private fun isSensitive(d: ClipDescription?): Boolean {
        val extras = d?.extras ?: return false
        if (Build.VERSION.SDK_INT >= 33 && extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false)) return true
        // Password managers set this key on older Android versions too.
        return extras.getBoolean("android.content.extra.IS_SENSITIVE", false)
    }

    private fun refresh() {
        val v = view ?: return
        val clips = store.list()
        v.setClips(clips, store.unseenCount())
        v.setAccount(Sync.api().enabled, prefs.session != null)
        val newest = clips.maxByOrNull { it.createdAt }
        val fresh = newest?.takeIf { System.currentTimeMillis() - it.createdAt < 3 * 60_000 }
        v.setSuggestion(fresh, fresh?.fromWeb == true)
    }

    // ---------- KeyActions ----------

    override fun type(text: String) {
        val ic = currentInputConnection ?: return
        if (text == " ") {
            val now = System.currentTimeMillis()
            val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
            if (now - lastSpaceAt < 400 && before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
                lastSpaceAt = 0
                updateShift()
                return
            }
            lastSpaceAt = now
        } else lastSpaceAt = 0
        ic.commitText(text, 1)
        updateShift()
    }

    override fun backspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!TextUtils.isEmpty(selected)) ic.commitText("", 1)
        else {
            // Delete a whole emoji or surrogate pair, not half of one.
            val before = ic.getTextBeforeCursor(2, 0)
            val n = if (before != null && before.length == 2 && Character.isSurrogatePair(before[0], before[1])) 2 else 1
            ic.deleteSurroundingText(n, 0)
        }
        updateShift()
    }

    override fun enter() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val noEnterAction = info != null && (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val multiLine = info != null && (info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        if (!noEnterAction && !multiLine && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
        }
        updateShift()
    }

    override fun nextKeyboard() {
        if (Build.VERSION.SDK_INT >= 28) switchToNextInputMethod(false)
        else pickKeyboard()
    }

    override fun pickKeyboard() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.showInputMethodPicker()
    }

    override val offerSwitchKey: Boolean
        get() = Build.VERSION.SDK_INT >= 28 && shouldOfferSwitchingToNextInputMethod()

    override fun openApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    override fun paste(clip: Clip) {
        val ic = currentInputConnection ?: return
        // Pasting from the panel shouldn't count as a new copy, so remember it as the last saved text.
        prefs.lastSaved = clip.content
        ic.commitText(clip.content, 1)
        updateShift()
    }

    override fun pin(clip: Clip) {
        store.setPinned(clip.id, !clip.pinned)
        refresh()
        Sync.kick(this, pull = false)
    }

    override fun delete(clip: Clip) {
        store.delete(clip.id)
        if (prefs.lastSaved == clip.content) prefs.lastSaved = null
        refresh()
        Sync.kick(this, pull = false)
        Toast.makeText(this, "Clip deleted", Toast.LENGTH_SHORT).show()
    }

    override fun clipboardOpened() {
        store.markAllSeen()
        Sync.kick(this)
    }

    // ---------- helpers ----------

    private fun updateShift() {
        val v = view ?: return
        val ic = currentInputConnection
        val info = currentInputEditorInfo
        if (ic == null || info == null || info.inputType == InputType.TYPE_NULL) { v.setAutoShift(false); return }
        // No automatic capitals in passwords, emails or web addresses.
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        val noCaps = variation in setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_URI)
        if (noCaps) { v.setAutoShift(false); return }
        val caps = ic.getCursorCapsMode(info.inputType)
        v.setAutoShift(caps != 0)
    }

    private fun enterLabel(info: EditorInfo): String? {
        if ((info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return null
        if ((info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) return null
        info.actionLabel?.let { if (it.isNotBlank() && it.length <= 6) return it.toString() }
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> null
        }
    }
}
