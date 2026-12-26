/* SPDX-License-Identifier: GPL-3.0-only */
package app.myspoti.ytmusic

/**
 * The cookies of a signed-in YouTube Music session, as pasted by the user from a desktop browser's
 * `Cookie` request header. Pure: parsing, validation and the Set-Cookie strings the host installs
 * (and rolls back) in its WebView profile. The session cookies are the account's full access: they
 * are never logged.
 */
object YtmCookies {
    /** Attributes that appear when a cookie list was copied with its Set-Cookie attributes. */
    private val ATTRIBUTES = setOf("domain", "path", "expires", "max-age", "secure", "httponly", "samesite", "priority", "partitioned")
    private val NAME = Regex("[A-Za-z0-9_.-]+")
    private val CANONICAL = mapOf(
        "sapisid" to "SAPISID",
        "__secure-3papisid" to "__Secure-3PAPISID",
    )

    /**
     * Splits a pasted `Cookie` header into cookie pairs, ignoring Set-Cookie attributes, an optional
     * `Cookie:` prefix, blank values, malformed names and line breaks. Known YouTube auth cookie
     * names are given their exact spelling (a paste from a case-normalising tool still works).
     */
    fun parsePairs(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        var text = raw.trim()
        if (text.startsWith("Cookie:", ignoreCase = true)) text = text.substringAfter(':').trim()
        val out = LinkedHashMap<String, String>()
        for (part in text.split(';')) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val rawName = part.substring(0, eq).trim()
            if (!NAME.matches(rawName)) continue
            if (rawName.lowercase() in ATTRIBUTES) continue
            val name = CANONICAL[rawName.lowercase()] ?: rawName
            var value = part.substring(eq + 1).trim()
            if (value.length >= 2 && value.first() == '"' && value.last() == '"') value = value.substring(1, value.length - 1)
            if (value.isEmpty()) continue
            if (value.any { it == '\r' || it == '\n' || it == ';' || it == '\u0000' }) continue
            if (name !in out) out[name] = value
        }
        return out
    }

    /**
     * The cookies to install, or null when the paste is not a YouTube Music session: it must hold a
     * non-blank `SAPISID` (or `__Secure-3PAPISID`). Other cookies (SID, HSID, LOGIN_INFO, …) are kept
     * as pasted, so the whole session works for the page and the API alike.
     */
    fun parse(raw: String?): Map<String, String>? {
        val cookies = parsePairs(raw)
        if (cookies.isEmpty()) return null
        val hasAuth = (cookies["SAPISID"] ?: cookies["__Secure-3PAPISID"])?.isNotBlank() == true
        return cookies.takeIf { hasAuth }
    }

    /** The `Cookie` header those pairs make, for the verification request. */
    fun header(cookies: Map<String, String>): String = cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }

    /** The `Set-Cookie` value installing [name] on YouTube's domain (kept across app restarts). */
    fun install(name: String, value: String): String =
        "$name=$value; Domain=.youtube.com; Path=/; Secure; HttpOnly; Max-Age=31536000"

    /** The `Set-Cookie` value deleting [name] from YouTube's domain (rollback of a new cookie). */
    fun remove(name: String): String =
        "$name=; Domain=.youtube.com; Path=/; Max-Age=0; Secure; HttpOnly"
}
