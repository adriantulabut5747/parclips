package com.parclips.keyboard

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/**
 * The app you open from the launcher: turns the keyboard on, signs in (optional), and holds settings.
 * Everything is drawn in code with the same cream and orange as the website.
 */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var root: LinearLayout
    private lateinit var stepEnable: LinearLayout
    private lateinit var stepSwitch: LinearLayout
    private lateinit var account: LinearLayout
    private lateinit var countLine: TextView
    private val onSync: () -> Unit = { renderAccount(); renderCount() }
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        @Suppress("DEPRECATION")
        window.statusBarColor = Pal.BG
        @Suppress("DEPRECATION")
        window.navigationBarColor = Pal.BG
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(40))
        }
        val scroll = ScrollView(this).apply { setBackgroundColor(Pal.BG); isFillViewport = true; addView(root) }
        setContentView(scroll)
        // Android 15 draws apps edge to edge, so keep content clear of the status bar, nav bar and keyboard.
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val top: Int; val bottom: Int
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                val ime = insets.getInsets(android.view.WindowInsets.Type.ime())
                top = bars.top; bottom = maxOf(bars.bottom, ime.bottom)
            } else {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            v.setPadding(0, top, 0, bottom)
            insets
        }

        // Header
        val brand = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val mark = ImageView(this).apply {
            setImageDrawable(Icon(Icon.Kind.CLIPBOARD, 0xFFFFFFFF.toInt()))
            background = rounded(Pal.ORANGE, dp(10).toFloat())
            setPadding(dp(7), dp(7), dp(7), dp(7))
        }
        brand.addView(mark, lp(dp(36), dp(36)))
        brand.addView(text("PARCLIPS", 20f, Pal.INK, Type.heavy), lp(ViewGroup.LayoutParams.WRAP_CONTENT).margins(l = dp(10)))
        root.addView(brand, lp())
        root.addView(text("Every copy, on every screen.", 28f, Pal.INK, Type.heavy).apply { setLineSpacing(0f, 1.05f) },
            lp().margins(t = dp(26)))
        root.addView(text("Two quick steps and your phone's copies show up on your computer too.", 16f, Pal.MUTED),
            lp().margins(t = dp(8), b = dp(18)))

        // Setup steps
        stepEnable = step(1, "Turn on the parclips keyboard", "Android will warn that keyboards can read what you type. parclips never stores your typing, only what you copy.", "Open settings") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        stepSwitch = step(2, "Make it your keyboard", "Only the keyboard you're using can see the clipboard, so pick parclips.", "Choose keyboard") {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        root.addView(stepEnable, lp().margins(b = dp(10)))
        root.addView(stepSwitch, lp().margins(b = dp(10)))

        val tryField = EditText(this).apply {
            hint = "Try it: type here, then copy something"
            setHintTextColor(Pal.MUTED)
            setTextColor(Pal.INK)
            textSize = 16f
            background = rounded(0xFFFFFFFF.toInt(), dp(14).toFloat(), dp(1.5f), Pal.BORDER)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            imeOptions = EditorInfo.IME_ACTION_DONE
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        root.addView(tryField, lp().margins(t = dp(6), b = dp(28)))

        // Account
        root.addView(sectionTitle("Account"), lp().margins(b = dp(10)))
        account = card()
        root.addView(account, lp().margins(b = dp(28)))

        // Settings
        root.addView(sectionTitle("Settings"), lp().margins(b = dp(10)))
        val settings = card()
        settings.addView(toggle("Save my copies", "Turn off to pause saving. Private copies, like passwords, are never saved.", prefs.saveCopies) { prefs.saveCopies = it })
        settings.addView(divider())
        settings.addView(toggle("Vibrate on key press", null, prefs.haptics) { prefs.haptics = it })
        settings.addView(divider())
        countLine = text("", 14f, Pal.MUTED)
        settings.addView(countLine, lp().margins(t = dp(14)))
        settings.addView(button("Delete all clips", "danger").apply { setOnClickListener { confirmDeleteAll() } },
            lp(ViewGroup.LayoutParams.WRAP_CONTENT).margins(t = dp(10), b = dp(4)))
        root.addView(settings, lp().margins(b = dp(24)))

        val web = BuildConfig.WEB_APP_URL
        if (web.startsWith("https://")) {
            root.addView(button("Open parclips on the web", "line").apply {
                setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web))) }
            }, lp())
        }
        root.addView(text("parclips ${BuildConfig.VERSION_NAME}", 12f, Pal.MUTED).apply { gravity = Gravity.CENTER },
            lp().margins(t = dp(24)))

        renderAccount()
        renderCount()
    }

    override fun onResume() {
        super.onResume()
        Sync.addListener(onSync)
        renderSteps()
        renderCount()
        Sync.kick(this)
    }

    override fun onPause() {
        Sync.removeListener(onSync)
        super.onPause()
    }

    // The keyboard picker is a dialog over this screen, so the window regains focus when it closes.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) renderSteps()
    }

    // ---------- setup steps ----------

    private fun imeId(): String = "$packageName/${ParclipsIme::class.java.name}"

    private fun enabled(): Boolean {
        val list = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_INPUT_METHODS) ?: return false
        val short = "$packageName/.${ParclipsIme::class.java.simpleName}"
        return list.split(':').any { it == imeId() || it == short }
    }

    private fun current(): Boolean {
        val cur = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: return false
        return cur == imeId() || cur == "$packageName/.${ParclipsIme::class.java.simpleName}"
    }

    private fun renderSteps() {
        val on = enabled()
        val cur = on && current()
        markStep(stepEnable, on, active = !on)
        markStep(stepSwitch, cur, active = on && !cur)
    }

    private fun step(n: Int, title: String, body: String, action: String, onTap: () -> Unit): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val num = text(n.toString(), 15f, Pal.TINT_TEXT, Type.bold).apply { gravity = Gravity.CENTER; tag = "num"; contentDescription = "Step $n" }
        box.addView(num, lp(dp(32), dp(32)).margins(r = dp(14)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(title, 17f, Pal.INK, Type.bold))
        col.addView(text(body, 14f, Pal.MUTED).apply { tag = "body" }, lp().margins(t = dp(4)))
        col.addView(button(action).apply { tag = "btn"; setOnClickListener { onTap() } },
            lp(ViewGroup.LayoutParams.WRAP_CONTENT).margins(t = dp(12)))
        col.addView(text("Done", 14f, Pal.GREEN, Type.bold).apply { tag = "done"; visibility = View.GONE }, lp().margins(t = dp(6)))
        box.addView(col, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return box
    }

    private fun markStep(box: LinearLayout, done: Boolean, active: Boolean) {
        val r = dp(18).toFloat()
        box.background = when {
            active -> rounded(0xFFFFFFFF.toInt(), r, dp(2), Pal.ORANGE)
            else -> rounded(Pal.PANEL, r)
        }
        val num = box.findViewWithTag<TextView>("num")
        if (done) {
            num.text = "\u2713"
            num.setTextColor(0xFFFFFFFF.toInt())
            num.background = rounded(Pal.GREEN, dp(16).toFloat())
        } else {
            num.text = num.contentDescription.toString().removePrefix("Step ")
            num.setTextColor(if (active) Pal.TINT_TEXT else Pal.MUTED)
            num.background = rounded(if (active) Pal.TINT else Pal.PANEL, dp(16).toFloat(), dp(1.5f), if (active) Pal.TINT else Pal.BORDER)
        }
        box.findViewWithTag<View>("btn").visibility = if (active) View.VISIBLE else View.GONE
        box.findViewWithTag<View>("body").visibility = if (done) View.GONE else View.VISIBLE
        box.findViewWithTag<View>("done").visibility = if (done) View.VISIBLE else View.GONE
        box.alpha = if (!done && !active) 0.6f else 1f
    }

    // ---------- account ----------

    private fun renderAccount() {
        account.removeAllViews()
        val api = Sync.api()
        val session = prefs.session
        when {
            !api.enabled -> {
                account.addView(text("Clips stay on this phone", 17f, Pal.INK, Type.bold))
                account.addView(text("Accounts aren't switched on in this build yet. Everything you copy is still saved here, and it moves to your account once you sign in.", 14f, Pal.MUTED),
                    lp().margins(t = dp(6)))
            }
            session != null -> {
                account.addView(text("Signed in", 13f, Pal.GREEN, Type.bold).apply {
                    background = rounded(Pal.GREEN_TINT, dp(12).toFloat()); setPadding(dp(10), dp(3), dp(10), dp(3))
                }, lp(ViewGroup.LayoutParams.WRAP_CONTENT))
                account.addView(text(session.email.ifBlank { "Your account" }, 17f, Pal.INK, Type.bold), lp().margins(t = dp(10)))
                val err = prefs.syncError
                val status = when {
                    err != null -> err
                    prefs.lastSync > 0 -> "Synced " + DateUtils.getRelativeTimeSpanString(prefs.lastSync, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
                    else -> "Syncing your clips…"
                }
                account.addView(text(status, 14f, if (err != null) Pal.RED else Pal.MUTED), lp().margins(t = dp(4)))
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(button("Sync now", "line").apply { setOnClickListener { Sync.kick(this@MainActivity); Toast.makeText(this@MainActivity, "Syncing", Toast.LENGTH_SHORT).show() } },
                    lp(ViewGroup.LayoutParams.WRAP_CONTENT).margins(r = dp(10)))
                row.addView(button("Sign out", "line").apply { setOnClickListener { confirmSignOut() } }, lp(ViewGroup.LayoutParams.WRAP_CONTENT))
                account.addView(row, lp().margins(t = dp(14)))
            }
            prefs.pendingEmail != null -> codeForm(prefs.pendingEmail!!)
            else -> emailForm()
        }
    }

    private fun field(hint: String, type: Int): EditText = EditText(this).apply {
        this.hint = hint
        setHintTextColor(Pal.MUTED)
        setTextColor(Pal.INK)
        textSize = 16f
        inputType = type
        background = rounded(0xFFFFFFFF.toInt(), dp(12).toFloat(), dp(1.5f), Pal.BORDER)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        setSingleLine()
    }

    private fun emailForm() {
        account.addView(text("Sign in to see clips on your computer", 17f, Pal.INK, Type.bold))
        account.addView(text("Optional. Without an account, clips stay on this phone. We'll email you a 6-digit code.", 14f, Pal.MUTED),
            lp().margins(t = dp(4), b = dp(14)))
        val email = field("you@example.com", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val error = text("", 14f, Pal.RED).apply { visibility = View.GONE }
        val send = button("Email me a code")
        fun go() {
            val e = email.text.toString().trim()
            if (!e.contains('@') || e.length < 5) { show(error, "Enter the email you want to use."); return }
            run(send, "Sending…") {
                Sync.background({ Sync.api().sendCode(e) }) { r ->
                    done(send, "Email me a code")
                    r.onSuccess { prefs.pendingEmail = e; renderAccount() }
                        .onFailure { show(error, it.message ?: "That didn't go through. Try again.") }
                }
            }
        }
        email.imeOptions = EditorInfo.IME_ACTION_SEND
        email.setOnEditorActionListener { _, _, _ -> go(); true }
        send.setOnClickListener { go() }
        account.addView(email, lp())
        account.addView(error, lp().margins(t = dp(8)))
        account.addView(send, lp().margins(t = dp(12)))
    }

    private fun codeForm(emailAddr: String) {
        account.addView(text("Check your email", 17f, Pal.INK, Type.bold))
        account.addView(text("We sent a 6-digit code to $emailAddr.", 14f, Pal.MUTED), lp().margins(t = dp(4), b = dp(14)))
        val code = field("123456", InputType.TYPE_CLASS_NUMBER).apply {
            textSize = 22f
            letterSpacing = 0.3f
            gravity = Gravity.CENTER
            filters = arrayOf(android.text.InputFilter.LengthFilter(6))
        }
        val error = text("", 14f, Pal.RED).apply { visibility = View.GONE }
        val verify = button("Sign in")
        fun go() {
            val c = code.text.toString().trim()
            if (c.length != 6) { show(error, "The code has 6 digits."); return }
            run(verify, "Checking…") {
                Sync.background({ Sync.api().verify(emailAddr, c) }) { r ->
                    done(verify, "Sign in")
                    r.onSuccess {
                        prefs.session = it
                        prefs.pendingEmail = null
                        prefs.syncError = null
                        renderAccount()
                        Sync.kick(this)
                    }.onFailure { show(error, it.message ?: "That code didn't work. Try again.") }
                }
            }
        }
        code.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { if (s?.length == 6 && !busy) go() }
        })
        verify.setOnClickListener { go() }
        account.addView(code, lp())
        account.addView(error, lp().margins(t = dp(8)))
        account.addView(verify, lp().margins(t = dp(12)))
        account.addView(text("Use a different email", 14f, Pal.TINT_TEXT, Type.bold).apply {
            setPadding(0, dp(12), 0, dp(4))
            setOnClickListener { prefs.pendingEmail = null; renderAccount() }
        }, lp(ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun run(b: TextView, label: String, block: () -> Unit) {
        if (busy) return
        busy = true
        b.text = label
        b.isEnabled = false
        b.alpha = 0.7f
        block()
    }

    private fun done(b: TextView, label: String) {
        busy = false
        b.text = label
        b.isEnabled = true
        b.alpha = 1f
    }

    private fun show(t: TextView, msg: String) { t.text = msg; t.visibility = View.VISIBLE }

    private fun confirmSignOut() {
        AlertDialog.Builder(this)
            .setTitle("Sign out?")
            .setMessage("Your clips stay in your account. This phone keeps only copies that haven't synced yet.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Sign out") { _, _ ->
                val s = prefs.session
                prefs.session = null
                prefs.syncError = null
                prefs.lastSync = 0
                Sync.background({
                    ClipStore.get(this).forgetAccount()
                    if (s != null) runCatching { Sync.api().signOut(s) }
                }) { renderAccount(); renderCount() }
            }
            .show()
    }

    // ---------- settings ----------

    private fun renderCount() {
        if (!::countLine.isInitialized) return
        Sync.background({ ClipStore.get(this).list(1000).size }) { r ->
            val n = r.getOrDefault(0)
            countLine.text = when (n) { 0 -> "No clips saved yet."; 1 -> "1 clip saved on this phone."; else -> "$n clips saved on this phone." }
        }
    }

    private fun confirmDeleteAll() {
        val signedIn = prefs.session != null
        AlertDialog.Builder(this)
            .setTitle("Delete all clips?")
            .setMessage(if (signedIn) "This deletes every clip on this phone and in your account. It can't be undone." else "This deletes every clip on this phone. It can't be undone.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete all") { _, _ ->
                prefs.lastSaved = null
                Sync.background({ ClipStore.get(this).deleteAll() }) {
                    renderCount()
                    Sync.kick(this, pull = false)
                    Toast.makeText(this, "All clips deleted", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun sectionTitle(s: String) = text(s.uppercase(), 13f, Pal.MUTED, Type.bold).apply { letterSpacing = 0.08f }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(0xFFFFFFFF.toInt(), dp(18).toFloat(), dp(1), Pal.LINE)
        setPadding(dp(18), dp(18), dp(18), dp(18))
    }

    private fun divider() = View(this).apply { setBackgroundColor(Pal.LINE) }.also {
        it.layoutParams = lp(h = dp(1)).margins(t = dp(4), b = dp(4))
    }

    private fun toggle(title: String, sub: String?, value: Boolean, onChange: (Boolean) -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(title, 16f, Pal.INK, Type.bold))
        if (sub != null) col.addView(text(sub, 13f, Pal.MUTED), lp().margins(t = dp(2)))
        row.addView(col, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).margins(r = dp(12)))
        @Suppress("DEPRECATION")
        val sw = Switch(this).apply {
            isChecked = value
            thumbTintList = android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Pal.BUTTON, 0xFFFFFFFF.toInt()))
            trackTintList = android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Pal.ORANGE, Pal.BORDER))
            setOnCheckedChangeListener { _, b -> onChange(b) }
            contentDescription = title
        }
        row.addView(sw, lp(ViewGroup.LayoutParams.WRAP_CONTENT))
        row.setOnClickListener { sw.toggle() }
        return row
    }
}
