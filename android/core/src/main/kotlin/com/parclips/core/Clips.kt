package com.parclips.core

import java.time.Instant

/** Rules for what gets saved, shared by the keyboard and its tests. */
object ClipRules {
    const val MAX_LENGTH = 20_000
    private val LINK = Regex("^(https?://|www\\.)\\S+$", RegexOption.IGNORE_CASE)

    fun kindOf(text: String): String = if (LINK.matches(text.trim())) "link" else "text"

    /** Cleans a copy for saving, or returns null when it shouldn't be saved at all. */
    fun prepare(raw: CharSequence?, sensitive: Boolean, saveEnabled: Boolean, lastSaved: String?): String? {
        if (!saveEnabled || sensitive || raw == null) return null
        val text = raw.toString().replace("\r\n", "\n")
        if (text.isBlank()) return null
        val cut = if (text.length > MAX_LENGTH) text.substring(0, MAX_LENGTH) else text
        if (cut == lastSaved) return null // the same copy reported twice
        return cut
    }

    /** Short one-line preview for the clipboard panel. */
    fun preview(text: String, max: Int = 120): String {
        val one = text.trim().replace(Regex("\\s+"), " ")
        return if (one.length <= max) one else one.substring(0, max - 1).trimEnd() + "…"
    }
}

/** A clip as the server sends it. */
data class RemoteClip(
    val id: String,
    val content: String,
    val kind: String,
    val pinned: Boolean,
    val device: String,
    val createdAt: Long,
)

/** A signed-in session from Supabase Auth. */
data class Session(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long, // seconds since epoch
    val userId: String,
    val email: String,
) {
    fun expiresSoon(nowSeconds: Long): Boolean = nowSeconds >= expiresAt - 60
}

object Wire {
    fun parseSession(json: String, nowSeconds: Long): Session {
        val m = Json.parse(json) as? Map<*, *> ?: throw IllegalArgumentException("Not an object")
        val user = m["user"] as? Map<*, *> ?: throw IllegalArgumentException("No user")
        val expiresAt = (m["expires_at"] as? Number)?.toLong()
            ?: (nowSeconds + ((m["expires_in"] as? Number)?.toLong() ?: 3600))
        return Session(
            accessToken = m["access_token"] as? String ?: throw IllegalArgumentException("No access token"),
            refreshToken = m["refresh_token"] as? String ?: throw IllegalArgumentException("No refresh token"),
            expiresAt = expiresAt,
            userId = user["id"] as? String ?: "",
            email = user["email"] as? String ?: "",
        )
    }

    fun parseClips(json: String): List<RemoteClip> {
        val arr = Json.parse(json) as? List<*> ?: return emptyList()
        return arr.mapNotNull { it as? Map<*, *> }.mapNotNull { m ->
            val id = m["id"] as? String ?: return@mapNotNull null
            val content = m["content"] as? String ?: return@mapNotNull null
            RemoteClip(
                id = id,
                content = content,
                kind = m["kind"] as? String ?: ClipRules.kindOf(content),
                pinned = m["pinned"] as? Boolean ?: false,
                device = m["device"] as? String ?: "",
                createdAt = parseTime(m["created_at"] as? String),
            )
        }
    }

    /** Postgres timestamptz, like 2026-12-19T05:06:07.123456+00:00, to epoch millis. */
    fun parseTime(s: String?): Long {
        if (s.isNullOrBlank()) return 0
        return try {
            val fixed = s.replace(' ', 'T').let { if (Regex("[+-]\\d\\d$").containsMatchIn(it)) "$it:00" else it }
            java.time.OffsetDateTime.parse(fixed).toInstant().toEpochMilli()
        } catch (e: Exception) {
            try { Instant.parse(s).toEpochMilli() } catch (e2: Exception) { 0 }
        }
    }

    fun formatTime(millis: Long): String = Instant.ofEpochMilli(millis).toString()

    /** Supabase error bodies look like {"msg": "..."} or {"message": "..."} or {"error_description": "..."}. */
    fun errorMessage(body: String?, code: Int): String {
        val fromBody = try {
            val m = Json.parse(body ?: "") as? Map<*, *>
            (m?.get("msg") ?: m?.get("message") ?: m?.get("error_description") ?: m?.get("error")) as? String
        } catch (e: Exception) { null }
        val raw = fromBody ?: "Server error $code"
        return when {
            code == 429 || raw.contains("rate limit", true) -> "Too many tries. Wait a minute and try again."
            raw.contains("expired", true) || raw.contains("invalid", true) && raw.contains("token", true) -> "That code didn't work. Check it, or ask for a new one."
            else -> raw
        }
    }
}
