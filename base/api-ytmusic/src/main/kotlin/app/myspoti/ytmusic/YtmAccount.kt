/* SPDX-License-Identifier: GPL-3.0-only */
package app.myspoti.ytmusic

import app.myspoti.api.account.SignedOut
import app.myspoti.api.sync.ListenSyncHost
import app.myspoti.api.sync.TrackIdResolver
import app.myspoti.web.PageBridge
import app.myspoti.web.PageHost
import app.myspoti.web.SessionCookies
import app.myspoti.web.WebListenSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient

/**
 * YouTube Music as the user's account provider, on one hidden page ([host], with [cookies], the
 * session the user signed in to in a WebView of the official site): the page and its script, the
 * web app's API on that session, the library read, the metadata, and the listen sync.
 */
class YtmAccount(
    val host: PageHost,
    private val cookies: SessionCookies,
    private val http: OkHttpClient,
    scope: CoroutineScope,
    language: () -> String = { "en" },
    country: () -> String = { "US" },
) {
    val bridge = PageBridge(host, YtmPage.SCRIPT, scope)
    val page = YtmPage(host, bridge, scope)
    val api = InnerTube(
        http, cookies = { cookies.header(Ytm.ORIGIN) },
        clientVersion = { page.pageInfo("clientVersion") ?: InnerTube.DEFAULT_CLIENT_VERSION },
        language = { page.pageInfo("hl") ?: language() }, country = { page.pageInfo("gl") ?: country() },
    )
    val library = YtmLibrary(api)
    val metadata = YtmMetadata(api)

    private val _signedIn = MutableStateFlow(false)
    /** The session holds a signed-in account (its auth cookie), as last read ([refreshSignIn]). */
    val signedIn: StateFlow<Boolean> = _signedIn

    /** Reads the session's cookies again: true when an account is signed in. */
    suspend fun refreshSignIn(): Boolean = Ytm.signedIn(cookies.header(Ytm.ORIGIN)).also { _signedIn.value = it }

    /**
     * Checks the session with YouTube Music itself, not only for the presence of a cookie name:
     * the API must accept the SAPISIDHASH and the answer must be made on a signed-in session
     * ([Ytm.loggedInResponse]). Used when a session is imported from cookies, so a stale or
     * incomplete copy is refused and the previous session restored.
     */
    suspend fun verifySession(): Boolean = verifyHeader(cookies.header(Ytm.ORIGIN)).also { _signedIn.value = it }

    /**
     * Checks a session's `Cookie` header without installing it: the API must answer the account's
     * liked playlists as signed in (an expired or wrong SAPISID is answered anonymously with
     * `logged_in = 0`, even though the HTTP status is 200). Used before pasted cookies replace the
     * browser's session.
     */
    suspend fun verifyHeader(cookieHeader: String?): Boolean {
        if (!Ytm.signedIn(cookieHeader)) return false
        return try {
            val answer = InnerTube(http, cookies = { cookieHeader }).browse(YtmLibrary.LIKED_PLAYLISTS)
            Ytm.loggedInResponse(answer)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SignedOut) {
            false
        } catch (e: Exception) {
            false
        }
    }

    /** Loads the web app's home in the hidden page (nothing plays there until the sync asks). */
    suspend fun open() = host.navigate(Ytm.HOME_URL)

    /** Signs out: the session's cookies are deleted, the page is loaded again signed out. */
    suspend fun signOut() {
        cookies.clear()
        _signedIn.value = false
        host.navigate(Ytm.HOME_URL)
    }

    /** The listen sync on this page (see [WebListenSync]). */
    fun listenSync(syncHost: ListenSyncHost, scope: CoroutineScope, clock: () -> Long, resolver: TrackIdResolver = TrackIdResolver.KnownIds) =
        WebListenSync(Ytm.PROVIDER, page, syncHost, scope, clock, Ytm::isVideoId, resolver)
}
