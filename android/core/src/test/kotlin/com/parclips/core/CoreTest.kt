package com.parclips.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class JsonTest {
    @Test fun roundTrip() {
        val m = mapOf("a" to "he said \"hi\"\n", "n" to 3, "ok" to true, "z" to null, "l" to listOf(1, "x"))
        val back = Json.parse(Json.write(m)) as Map<*, *>
        assertEquals("he said \"hi\"\n", back["a"])
        assertEquals(3L, back["n"])
        assertEquals(true, back["ok"])
        assertTrue(back.containsKey("z") && back["z"] == null)
        assertEquals(listOf(1L, "x"), back["l"])
    }
    @Test fun unicodeEscapes() { assertEquals("é😀", Json.parse("\"\\u00e9\\ud83d\\ude00\"")) }
    @Test fun controlCharsAreEscaped() { assertEquals("\"\\u0001\"", Json.quote("\u0001")) }
    @Test fun rejectsGarbage() { assertFailsWith<IllegalArgumentException> { Json.parse("{\"a\":1} x") } }
    @Test fun numbers() { assertEquals(1.5, Json.parse("1.5")); assertEquals(-2L, Json.parse("-2")) }
}

class RulesTest {
    @Test fun links() {
        assertEquals("link", ClipRules.kindOf("https://parclips.app/x?y=1"))
        assertEquals("link", ClipRules.kindOf("  www.example.com  "))
        assertEquals("text", ClipRules.kindOf("see https://example.com later"))
        assertEquals("text", ClipRules.kindOf("hello"))
    }
    @Test fun skipsPrivateBlankDisabledAndRepeats() {
        assertNull(ClipRules.prepare("secret", sensitive = true, saveEnabled = true, lastSaved = null))
        assertNull(ClipRules.prepare("   ", sensitive = false, saveEnabled = true, lastSaved = null))
        assertNull(ClipRules.prepare("x", sensitive = false, saveEnabled = false, lastSaved = null))
        assertNull(ClipRules.prepare("same", sensitive = false, saveEnabled = true, lastSaved = "same"))
        assertEquals("a\nb", ClipRules.prepare("a\r\nb", sensitive = false, saveEnabled = true, lastSaved = null))
    }
    @Test fun capsLength() {
        val big = "x".repeat(ClipRules.MAX_LENGTH + 50)
        assertEquals(ClipRules.MAX_LENGTH, ClipRules.prepare(big, false, true, null)!!.length)
    }
    @Test fun preview() {
        assertEquals("a b c", ClipRules.preview("a\n\n b\tc"))
        assertEquals(10, ClipRules.preview("y".repeat(50), 10).length)
    }
}

class WireTest {
    @Test fun session() {
        val s = Wire.parseSession("""{"access_token":"A","refresh_token":"R","expires_in":3600,"expires_at":1800000000,"user":{"id":"u1","email":"me@x.com"}}""", 0)
        assertEquals(Session("A", "R", 1800000000, "u1", "me@x.com"), s)
        assertTrue(s.expiresSoon(1800000000 - 30))
    }
    @Test fun clips() {
        val l = Wire.parseClips("""[{"id":"c1","content":"hi","kind":"text","pinned":true,"device":"Pixel","created_at":"2026-12-19T05:06:07.123456+00:00"},{"bad":1}]""")
        assertEquals(1, l.size)
        assertEquals(true, l[0].pinned)
        assertEquals(java.time.Instant.parse("2026-12-19T05:06:07.123Z").toEpochMilli(), l[0].createdAt)
    }
    @Test fun shortOffsetTimes() { assertTrue(Wire.parseTime("2026-12-19 05:06:07+00") > 0) }
    @Test fun errors() {
        assertEquals("Too many tries. Wait a minute and try again.", Wire.errorMessage("{\"msg\":\"x\"}", 429))
        assertEquals("That code didn't work. Check it, or ask for a new one.", Wire.errorMessage("{\"msg\":\"Token has expired or is invalid\"}", 403))
        assertEquals("Server error 500", Wire.errorMessage("not json", 500))
    }
}
