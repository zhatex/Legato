package app.myspoti.ytmusic

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class YtmCookiesTest {
    @Test
    fun `parses a request cookie header with the session cookies`() {
        val header = "Cookie: PREF=f6=40000000; SAPISID=abc/def+123; __Secure-3PAPISID=xyz; SID=sid; HSID=hs; LOGIN_INFO=login"
        val parsed = YtmCookies.parse(header)
        assertNotNull(parsed)
        assertEquals("abc/def+123", parsed!!["SAPISID"])
        assertEquals("xyz", parsed["__Secure-3PAPISID"])
        assertEquals("sid", parsed["SID"])
        assertEquals("login", parsed["LOGIN_INFO"])
    }

    @Test
    fun `requires a non-blank SAPISID or 3PAPISID`() {
        assertNull(YtmCookies.parse("PREF=f6=40000000; VISITOR_INFO1_LIVE=abc"))
        assertNull(YtmCookies.parse("SAPISID=; SID=sid"))
        assertNull(YtmCookies.parse("not a cookie header"))
        assertNull(YtmCookies.parse(""))
        assertNull(YtmCookies.parse(null))
        assertNotNull(YtmCookies.parse("__Secure-3PAPISID=xyz"))
    }

    @Test
    fun `ignores set-cookie attributes and fixes known cookie spelling`() {
        val parsed = YtmCookies.parse("sapisid=abc; Domain=.youtube.com; Path=/; Secure; HttpOnly; SameSite=None")
        assertNotNull(parsed)
        assertEquals(setOf("SAPISID"), parsed!!.keys)
        assertEquals("abc", parsed["SAPISID"])
    }

    @Test
    fun `drops malformed and unsafe values`() {
        val parsed = YtmCookies.parse("SAPISID=abc; =empty; bad name=x; bad\nname=x; empty=; quoted=\"quoted value\"")
        assertNotNull(parsed)
        assertEquals("abc", parsed!!["SAPISID"])
        assertEquals("quoted value", parsed["quoted"])
        assertFalse(parsed.containsKey("bad name"))
        assertFalse(parsed.containsKey("empty"))
    }

    @Test
    fun `pairs parse back from the visible cookie header`() {
        val pairs = mapOf("SAPISID" to "abc", "SID" to "sid", "PREF" to "f6=4000")
        val header = pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
        assertEquals(pairs, YtmCookies.parsePairs(header))
        assertTrue(Ytm.signedIn(header))
    }

    @Test
    fun `installed cookies persist and removed ones expire`() {
        val set = YtmCookies.install("SAPISID", "abc")
        assertTrue(set.startsWith("SAPISID=abc;"))
        assertTrue(set.contains("Domain=.youtube.com"))
        assertTrue(set.contains("Max-Age=31536000"))
        assertTrue(set.contains("Secure"))
        val remove = YtmCookies.remove("SAPISID")
        assertTrue(remove.startsWith("SAPISID=;"))
        assertTrue(remove.contains("Max-Age=0"))
    }
}
