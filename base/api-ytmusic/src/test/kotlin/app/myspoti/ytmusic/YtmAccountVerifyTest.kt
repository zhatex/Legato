package app.myspoti.ytmusic

import app.myspoti.web.PageHost
import app.myspoti.web.SessionCookies
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A pasted session is only accepted when both the API and the signed-in page accept it. */
class YtmAccountVerifyTest {
    private class FakeHost : PageHost {
        override val messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
        override val loads = MutableSharedFlow<String>(extraBufferCapacity = 1)
        override val gone = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override suspend fun evaluate(script: String) {}
        override suspend fun navigate(url: String) {}
    }

    private class FakeCookies(var header: String?) : SessionCookies {
        override suspend fun header(url: String): String? = header
        override suspend fun clear() { header = null }
    }

    private class Checked(private val apiCode: () -> Int, private val answer: () -> String) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val r = chain.request()
            return Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(apiCode()).message("")
                .body(answer().toResponseBody("application/json".toMediaType())).build()
        }
    }

    private fun TestScope.account(
        cookies: String,
        apiCode: () -> Int = { 200 },
        answer: () -> String = { tracked(1) },
    ): YtmAccount {
        val http = OkHttpClient.Builder().addInterceptor(Checked(apiCode, answer)).build()
        return YtmAccount(FakeHost(), FakeCookies(cookies), http, backgroundScope)
    }

    private fun tracked(loggedIn: Int) =
        """{"responseContext":{"serviceTrackingParams":[{"service":"GFEEDBACK","params":[{"key":"browse_id","value":"FEmusic_liked_playlists"},{"key":"logged_in","value":"$loggedIn"}]}]}}"""

    @Test fun `a session answered as logged in by the API verifies`() = runTest {
        val cookies = "PREF=x; SAPISID=abc; SID=sid"
        assertTrue(account(cookies).verifyHeader(cookies))
    }

    @Test fun `no SAPISID is refused before any request`() = runTest {
        val rec = object : Interceptor {
            override fun intercept(chain: Interceptor.Chain): Response = error("must not be called")
        }
        val http = OkHttpClient.Builder().addInterceptor(rec).build()
        val acct = YtmAccount(FakeHost(), FakeCookies("PREF=x"), http, backgroundScope)
        assertFalse(acct.verifyHeader("PREF=x"))
        assertFalse(acct.verifyHeader(null))
    }

    @Test fun `the API rejecting the auth cookie is refused`() = runTest {
        val cookies = "SAPISID=abc; SID=sid"
        assertFalse(account(cookies, apiCode = { 401 }).verifyHeader(cookies))
    }

    @Test fun `an anonymous answer to a stale SAPISID is refused`() = runTest {
        val cookies = "SAPISID=stale; SID=sid"
        assertFalse(account(cookies, answer = { tracked(0) }).verifyHeader(cookies))
    }

    @Test fun `an empty or unrelated answer is refused`() = runTest {
        val cookies = "SAPISID=abc; SID=sid"
        assertFalse(account(cookies, answer = { "{}" }).verifyHeader(cookies))
        assertFalse(account(cookies, answer = { """{"responseContext":{"serviceTrackingParams":[{"service":"CSI","params":[{"key":"logged_in","value":"1"}]}]}}""" }).verifyHeader(cookies))
    }
}
