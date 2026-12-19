package com.parclips.keyboard

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.parclips.core.Session
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Moves clips between this phone and the account. Runs on one background thread, so pushes never race.
 * Copies made offline stay queued in the phone's database and go up on the next run.
 */
object Sync {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "parclips-sync").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val queued = AtomicBoolean(false)
    private val wantPull = AtomicBoolean(false)
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    fun api() = Supabase(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY)

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    private fun changed() = main.post { listeners.forEach { it() } }

    /** Asks for a sync soon. Many calls in a row collapse into one run. */
    fun kick(context: Context, pull: Boolean = true) {
        val app = context.applicationContext
        // A pull asked for while a push-only run is waiting must not get lost when the calls collapse.
        if (pull) wantPull.set(true)
        if (!queued.compareAndSet(false, true)) return
        worker.execute {
            queued.set(false)
            run(app, wantPull.getAndSet(false))
        }
    }

    /** Runs [block] on the sync thread and reports back on the main thread. */
    fun <T> background(block: () -> T, done: (Result<T>) -> Unit) {
        worker.execute {
            val r = runCatching(block)
            main.post { done(r) }
        }
    }

    private fun run(context: Context, pull: Boolean) {
        val prefs = Prefs(context)
        val api = api()
        var session = prefs.session ?: return
        if (!api.enabled) return
        val store = ClipStore.get(context)
        try {
            session = fresh(api, prefs, session) ?: return
            for (c in store.pending()) {
                try {
                    when (c.state) {
                        ClipStore.NEW -> store.markSynced(c.id, api.insert(session, c))
                        ClipStore.CHANGED -> { api.updatePinned(session, c); store.markSynced(c.id) }
                        ClipStore.DELETED -> { c.remoteId?.let { api.delete(session, it) }; store.removeRow(c.id) }
                    }
                } catch (e: ApiException) {
                    // A clip the server refuses for good (too long, bad data) must not block the rest of the queue.
                    if (e.code in 400..499 && e.code != 401 && e.code != 408 && e.code != 429) {
                        if (c.state == ClipStore.DELETED) store.removeRow(c.id) else store.keepLocal(c.id)
                    } else throw e
                }
            }
            if (pull) store.merge(api.recent(session), prefs.deviceName)
            prefs.lastSync = System.currentTimeMillis()
            prefs.syncError = null
        } catch (e: ApiException) {
            if (e.code == 401) {
                // The token was revoked (signed out elsewhere or deleted account): fall back to phone-only.
                prefs.session = null
                prefs.syncError = "You were signed out. Sign in again to keep syncing."
            } else {
                prefs.syncError = e.message
            }
        } finally {
            changed()
        }
    }

    private fun fresh(api: Supabase, prefs: Prefs, s: Session): Session? {
        if (!s.expiresSoon(System.currentTimeMillis() / 1000)) return s
        return try {
            api.refresh(s.refreshToken).also { prefs.session = it }
        } catch (e: ApiException) {
            if (e.code in 400..499) {
                prefs.session = null
                prefs.syncError = "You were signed out. Sign in again to keep syncing."
                null
            } else throw e
        }
    }
}
