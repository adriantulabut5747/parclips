package com.parclips.keyboard

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.parclips.core.Session

/** Small settings and the signed-in session. Excluded from backups (see data_rules.xml). */
class Prefs(context: Context) {
    private val app = context.applicationContext
    private val p = app.getSharedPreferences("parclips", Context.MODE_PRIVATE)

    var saveCopies: Boolean
        get() = p.getBoolean("save", true)
        set(v) { p.edit().putBoolean("save", v).apply() }

    var haptics: Boolean
        get() = p.getBoolean("haptics", true)
        set(v) { p.edit().putBoolean("haptics", v).apply() }

    var lastSaved: String?
        get() = p.getString("last_saved", null)
        set(v) { p.edit().putString("last_saved", v).apply() }

    var lastSync: Long
        get() = p.getLong("last_sync", 0)
        set(v) { p.edit().putLong("last_sync", v).apply() }

    var syncError: String?
        get() = p.getString("sync_error", null)
        set(v) { p.edit().putString("sync_error", v).apply() }

    var pendingEmail: String?
        get() = p.getString("pending_email", null)
        set(v) { p.edit().putString("pending_email", v).apply() }

    var session: Session?
        get() {
            val a = p.getString("s_access", null) ?: return null
            return Session(
                accessToken = a,
                refreshToken = p.getString("s_refresh", "") ?: "",
                expiresAt = p.getLong("s_exp", 0),
                userId = p.getString("s_uid", "") ?: "",
                email = p.getString("s_email", "") ?: "",
            )
        }
        set(s) {
            val e = p.edit()
            if (s == null) {
                e.remove("s_access").remove("s_refresh").remove("s_exp").remove("s_uid").remove("s_email")
            } else {
                e.putString("s_access", s.accessToken).putString("s_refresh", s.refreshToken)
                    .putLong("s_exp", s.expiresAt).putString("s_uid", s.userId).putString("s_email", s.email)
            }
            e.apply()
        }

    /** The phone's own name, like "Mika's Galaxy", falling back to its model. */
    val deviceName: String
        get() {
            val named = try { Settings.Global.getString(app.contentResolver, "device_name") } catch (e: Exception) { null }
            val name = named?.takeIf { it.isNotBlank() } ?: (Build.MODEL ?: "Android phone")
            return name.take(80)
        }
}
