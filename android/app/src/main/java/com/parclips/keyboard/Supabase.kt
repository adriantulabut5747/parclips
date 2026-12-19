package com.parclips.keyboard

import com.parclips.core.Json
import com.parclips.core.RemoteClip
import com.parclips.core.Session
import com.parclips.core.Wire
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class ApiException(message: String, val code: Int) : IOException(message)

/** Talks to Supabase over plain HTTPS. Only the public anon key is used; row level security does the rest. */
class Supabase(baseUrl: String, private val anonKey: String) {
    private val base = baseUrl.trimEnd('/')
    val enabled = base.startsWith("https://") && anonKey.isNotBlank()

    private fun now() = System.currentTimeMillis() / 1000

    /** Emails a 6-digit code (and a sign-in link) to [email]. */
    fun sendCode(email: String) {
        call("POST", "/auth/v1/otp", Json.write(mapOf("email" to email, "create_user" to true)))
    }

    fun verify(email: String, code: String): Session {
        val body = call("POST", "/auth/v1/verify", Json.write(mapOf("type" to "email", "email" to email, "token" to code)))
        return Wire.parseSession(body, now())
    }

    fun refresh(refreshToken: String): Session {
        val body = call("POST", "/auth/v1/token?grant_type=refresh_token", Json.write(mapOf("refresh_token" to refreshToken)))
        return Wire.parseSession(body, now())
    }

    fun signOut(s: Session) {
        try { call("POST", "/auth/v1/logout", "{}", s.accessToken) } catch (e: IOException) { /* local sign-out still happens */ }
    }

    fun insert(s: Session, c: Clip): String {
        val body = call(
            "POST", "/rest/v1/clips?select=id",
            Json.write(mapOf("content" to c.content, "kind" to c.kind, "pinned" to c.pinned, "device" to c.device, "created_at" to Wire.formatTime(c.createdAt))),
            s.accessToken, prefer = "return=representation",
        )
        val arr = Json.parse(body) as? List<*>
        return ((arr?.firstOrNull() as? Map<*, *>)?.get("id") as? String) ?: throw ApiException("No id returned", 500)
    }

    /** PostgREST wants PATCH, which HttpURLConnection can't send, so pins go up as an upsert of the whole row. */
    fun updatePinned(s: Session, c: Clip) {
        val id = c.remoteId ?: return
        call(
            "POST", "/rest/v1/clips?on_conflict=id",
            Json.write(mapOf("id" to id, "content" to c.content, "kind" to c.kind, "pinned" to c.pinned, "device" to c.device, "created_at" to Wire.formatTime(c.createdAt))),
            s.accessToken, prefer = "resolution=merge-duplicates,return=minimal",
        )
    }

    fun delete(s: Session, remoteId: String) {
        call("DELETE", "/rest/v1/clips?id=eq." + enc(remoteId), null, s.accessToken, prefer = "return=minimal")
    }

    fun recent(s: Session, limit: Int = 200): List<RemoteClip> =
        Wire.parseClips(call("GET", "/rest/v1/clips?select=id,content,kind,pinned,device,created_at&order=created_at.desc&limit=$limit", null, s.accessToken))

    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8")

    private fun call(method: String, path: String, body: String?, token: String? = null, prefer: String? = null): String {
        if (!enabled) throw ApiException("Accounts aren't set up in this build.", 0)
        val conn = URL(base + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("apikey", anonKey)
            conn.setRequestProperty("Authorization", "Bearer " + (token ?: anonKey))
            conn.setRequestProperty("Accept", "application/json")
            if (prefer != null) conn.setRequestProperty("Prefer", prefer)
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            if (code !in 200..299) throw ApiException(Wire.errorMessage(text, code), code)
            return text
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            throw ApiException("Can't reach parclips right now. Check your connection.", -1)
        } finally {
            conn.disconnect()
        }
    }
}
