package app.myspoti.host.android

/**
 * Why a Spotify sign-in failed, as the UI needs to explain it. Kept small and separate from the
 * WebView: the sign-in page itself decides most of these, the cookie import the rest.
 */
enum class LoginFailure {
    /** Spotify's sign-in page did not load, stayed empty or failed with a server error. */
    PAGE,
    /** The page came back to the player but no signed-in session followed. */
    NOT_SIGNED_IN,
    /** Spotify's own sign-in page showed "Something went wrong" / "Couldn't sign you in". */
    SPOTIFY_ERROR,
    /** Google's "This browser or app may not be secure" block. */
    GOOGLE_BLOCKED,
    /** An imported sp_dc cookie was not accepted by Spotify and was rolled back. */
    COOKIE_REJECTED,
    /** The player never started while checking a cookie, so Spotify could not be asked about it. */
    COOKIE_UNVERIFIED,
}

/** How an imported Spotify session cookie is doing. */
sealed interface CookieImportState {
    /** Nothing is being checked. */
    data object Idle : CookieImportState
    /** The candidate is installed as a session cookie and Spotify is being asked by loading the player. */
    data object Checking : CookieImportState
}

/**
 * The `sp_dc` session cookie import. Pure helpers (tested without Android): parsing what the user
 * pastes, reading the current cookie out of WebView's header, and building the cookie strings.
 *
 * The cookie is a live Spotify session credential: never log its value, only its length.
 */
internal object CookieLogin {
    const val NAME = "sp_dc"
    const val PLAYER_URL = "https://open.spotify.com"
    const val ACCOUNTS_URL = "https://accounts.spotify.com"
    const val MAX_AGE_SECONDS = 31_536_000 // one year once Spotify has confirmed the session

    /** What the user pasted: a raw value, a fragment (`sp_dc=…`), a whole Cookie header or a quoted value. */
    fun parse(raw: String?): String? {
        var text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val marker = text.indexOf("$NAME=")
        if (marker >= 0) text = text.substring(marker + NAME.length + 1)
        text = text.substringBefore(';').trim().trim('"').trim()
        if (text.length < 16) return null
        if (text.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7f || it == ';' || it == ',' }) return null
        // A leftover marker or header name means the paste was not a single cookie value.
        if (text.contains("sp_dc=", ignoreCase = true)) return null
        return text
    }

    /** The current `sp_dc` value in a WebView `CookieManager.getCookie` header, or null. */
    fun spDcFromHeader(header: String?): String? =
        header?.split(';')?.asSequence()
            ?.map { it.trim() }
            ?.firstOrNull { it.startsWith("$NAME=") }
            ?.substringAfter('=')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    /** The candidate while Spotify has not yet confirmed it: a session cookie (no expiry). */
    fun sessionCookie(value: String): String =
        "$NAME=$value; Domain=.spotify.com; Path=/; Secure; HttpOnly"

    /** The confirmed cookie, kept across restarts for a year like Spotify's own. */
    fun persistentCookie(value: String): String = "${sessionCookie(value)}; Max-Age=$MAX_AGE_SECONDS"

    /** Removes `sp_dc` from the browser before restoring a previous value or a clean sign-out. */
    const val CLEAR_COOKIE = "$NAME=; Domain=.spotify.com; Path=/; Max-Age=0; Secure; HttpOnly"
}
