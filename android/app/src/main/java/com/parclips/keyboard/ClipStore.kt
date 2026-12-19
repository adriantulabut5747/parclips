package com.parclips.keyboard

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.parclips.core.ClipRules
import com.parclips.core.RemoteClip

data class Clip(
    val id: Long,
    val remoteId: String?,
    val content: String,
    val kind: String,
    val pinned: Boolean,
    val device: String,
    val createdAt: Long,
    val state: Int,
    val fromWeb: Boolean,
    val seen: Boolean,
)

/** Clips on this phone. Works with no account; sync state rides along for when there is one. */
class ClipStore private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "clips.db", null, 1) {

    companion object {
        const val SYNCED = 0
        const val NEW = 1
        const val CHANGED = 2
        const val DELETED = 3
        private const val KEEP_UNPINNED = 500

        @Volatile private var instance: ClipStore? = null
        fun get(context: Context): ClipStore =
            instance ?: synchronized(this) { instance ?: ClipStore(context).also { instance = it } }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE clips (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                remote_id TEXT UNIQUE,
                content TEXT NOT NULL,
                kind TEXT NOT NULL,
                pinned INTEGER NOT NULL DEFAULT 0,
                device TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                state INTEGER NOT NULL DEFAULT 1,
                from_web INTEGER NOT NULL DEFAULT 0,
                seen INTEGER NOT NULL DEFAULT 1
            )"""
        )
        db.execSQL("CREATE INDEX clips_time ON clips(created_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    private fun row(c: android.database.Cursor) = Clip(
        id = c.getLong(0), remoteId = c.getString(1), content = c.getString(2), kind = c.getString(3),
        pinned = c.getInt(4) == 1, device = c.getString(5), createdAt = c.getLong(6), state = c.getInt(7),
        fromWeb = c.getInt(8) == 1, seen = c.getInt(9) == 1,
    )

    private val cols = arrayOf("_id", "remote_id", "content", "kind", "pinned", "device", "created_at", "state", "from_web", "seen")

    /** What the clipboard panel shows: pinned first, then newest. */
    fun list(limit: Int = 200): List<Clip> = readableDatabase.query(
        "clips", cols, "state != $DELETED", null, null, null, "pinned DESC, created_at DESC", limit.toString()
    ).use { c -> buildList { while (c.moveToNext()) add(row(c)) } }

    fun newest(): Clip? = readableDatabase.query(
        "clips", cols, "state != $DELETED", null, null, null, "created_at DESC", "1"
    ).use { c -> if (c.moveToNext()) row(c) else null }

    fun unseenCount(): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM clips WHERE seen = 0 AND state != $DELETED", null
    ).use { c -> if (c.moveToNext()) c.getInt(0) else 0 }

    fun markAllSeen() {
        writableDatabase.execSQL("UPDATE clips SET seen = 1 WHERE seen = 0")
    }

    fun add(content: String, device: String): Long {
        val db = writableDatabase
        val v = ContentValues().apply {
            put("content", content); put("kind", ClipRules.kindOf(content)); put("device", device)
            put("created_at", System.currentTimeMillis()); put("state", NEW)
        }
        val id = db.insert("clips", null, v)
        trim(db)
        return id
    }

    fun setPinned(id: Long, pinned: Boolean) {
        writableDatabase.execSQL(
            "UPDATE clips SET pinned = ?, state = CASE WHEN remote_id IS NULL THEN $NEW ELSE $CHANGED END WHERE _id = ?",
            arrayOf<Any>(if (pinned) 1 else 0, id)
        )
    }

    fun delete(id: Long) {
        val db = writableDatabase
        db.delete("clips", "_id = ? AND remote_id IS NULL", arrayOf(id.toString()))
        db.execSQL("UPDATE clips SET state = $DELETED WHERE _id = ?", arrayOf<Any>(id))
    }

    /** Deletes every clip here. Synced ones are queued so they go from the account too. */
    fun deleteAll() {
        val db = writableDatabase
        db.delete("clips", "remote_id IS NULL", null)
        db.execSQL("UPDATE clips SET state = $DELETED")
    }

    /** After signing out: the account keeps synced clips; the phone keeps only what never synced. */
    fun forgetAccount() {
        writableDatabase.delete("clips", "remote_id IS NOT NULL", null)
    }

    fun pending(): List<Clip> = readableDatabase.query(
        "clips", cols, "state != $SYNCED", null, null, null, "created_at ASC", "200"
    ).use { c -> buildList { while (c.moveToNext()) add(row(c)) } }

    fun markSynced(id: Long, remoteId: String) {
        writableDatabase.execSQL("UPDATE clips SET state = $SYNCED, remote_id = ? WHERE _id = ?", arrayOf<Any>(remoteId, id))
    }

    fun markSynced(id: Long) {
        writableDatabase.execSQL("UPDATE clips SET state = $SYNCED WHERE _id = ? AND state = $CHANGED", arrayOf<Any>(id))
    }

    /** Stops trying to upload a clip the server refused; it stays on this phone. */
    fun keepLocal(id: Long) {
        writableDatabase.execSQL("UPDATE clips SET state = $SYNCED WHERE _id = ?", arrayOf<Any>(id))
    }

    fun removeRow(id: Long) {
        writableDatabase.delete("clips", "_id = ?", arrayOf(id.toString()))
    }

    /**
     * Brings in the newest clips from the account. [recent] is the server's newest page, so local
     * synced clips inside that time window that the server no longer has were deleted elsewhere.
     */
    fun merge(recent: List<RemoteClip>, thisDevice: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val ids = HashSet<String>()
            for (r in recent) {
                ids.add(r.id)
                val existing = db.query("clips", arrayOf("_id", "state"), "remote_id = ?", arrayOf(r.id), null, null, null).use { c ->
                    if (c.moveToNext()) c.getLong(0) to c.getInt(1) else null
                }
                if (existing == null) {
                    val fromWeb = r.device != thisDevice
                    db.insert("clips", null, ContentValues().apply {
                        put("remote_id", r.id); put("content", r.content); put("kind", r.kind)
                        put("pinned", if (r.pinned) 1 else 0); put("device", r.device); put("created_at", r.createdAt)
                        put("state", SYNCED); put("from_web", if (fromWeb) 1 else 0); put("seen", if (fromWeb) 0 else 1)
                    })
                } else if (existing.second == SYNCED) {
                    db.update("clips", ContentValues().apply { put("pinned", if (r.pinned) 1 else 0); put("content", r.content) },
                        "_id = ?", arrayOf(existing.first.toString()))
                }
            }
            if (recent.isNotEmpty()) {
                val oldest = recent.minOf { it.createdAt }
                db.query("clips", arrayOf("_id", "remote_id"), "state = $SYNCED AND remote_id IS NOT NULL AND created_at >= ?",
                    arrayOf(oldest.toString()), null, null, null).use { c ->
                    while (c.moveToNext()) if (c.getString(1) !in ids) db.delete("clips", "_id = ?", arrayOf(c.getLong(0).toString()))
                }
            }
            trim(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun trim(db: SQLiteDatabase) {
        db.execSQL(
            "DELETE FROM clips WHERE pinned = 0 AND state = $SYNCED AND _id NOT IN " +
                "(SELECT _id FROM clips WHERE pinned = 0 ORDER BY created_at DESC LIMIT $KEEP_UNPINNED)"
        )
    }
}
