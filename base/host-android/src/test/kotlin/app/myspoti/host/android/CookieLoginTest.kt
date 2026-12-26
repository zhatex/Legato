package app.myspoti.host.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieLoginTest {

    @Test fun `a raw sp_dc value is accepted`() {
        val value = "AQBx1234567890abcdef"
        assertEquals(value, CookieLogin.parse(" $value "))
    }

    @Test fun `a full cookie fragment or Cookie header is reduced to the value`() {
        val value = "AQBx1234567890abcdef"
        assertEquals(value, CookieLogin.parse("sp_dc=$value; sp_key=something"))
        assertEquals(value, CookieLogin.parse("Cookie: sp_key=1; sp_dc=$value; Path=/"))
        assertEquals(value, CookieLogin.parse("\"sp_dc=$value\""))
        assertEquals(value, CookieLogin.parse("$value; sp_key=something"))
    }

    @Test fun `empty, short and malformed values are refused`() {
        assertNull(CookieLogin.parse(null))
        assertNull(CookieLogin.parse(""))
        assertNull(CookieLogin.parse("   "))
        assertNull(CookieLogin.parse("sp_dc=short"))
        assertNull(CookieLogin.parse("not a cookie value with spaces"))
        assertNull(CookieLogin.parse("AQBx1234567890abcdef\nsecond=line"))
    }

    @Test fun `the current sp_dc is read out of the cookie header`() {
        assertEquals("AQBx1234567890abcdef", CookieLogin.spDcFromHeader("sp_key=1; sp_dc=AQBx1234567890abcdef; sp_t=2"))
        assertEquals("AQBx1234567890abcdef", CookieLogin.spDcFromHeader("sp_dc=AQBx1234567890abcdef"))
        assertNull(CookieLogin.spDcFromHeader("sp_key=1; sp_t=2"))
        assertNull(CookieLogin.spDcFromHeader("sp_dc="))
        assertNull(CookieLogin.spDcFromHeader(null))
    }

    @Test fun `candidate is a session cookie and the confirmed one lasts a year`() {
        val value = "AQBx1234567890abcdef"
        val session = CookieLogin.sessionCookie(value)
        assertTrue(session.startsWith("sp_dc=$value; Domain=.spotify.com; Path=/; Secure; HttpOnly"))
        assertTrue(!session.contains("Max-Age"))
        val persistent = CookieLogin.persistentCookie(value)
        assertTrue(persistent.contains("Max-Age=31536000"))
        assertTrue(CookieLogin.CLEAR_COOKIE.contains("sp_dc=;"))
        assertTrue(CookieLogin.CLEAR_COOKIE.contains("Max-Age=0"))
    }
}
