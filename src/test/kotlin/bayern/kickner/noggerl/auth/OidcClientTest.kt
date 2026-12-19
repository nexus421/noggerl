package bayern.kickner.noggerl.auth

import bayern.kickner.noggerl.ResultOf2
import bayern.kickner.noggerl.config.OidcConfig
import bayern.kickner.noggerl.dev.MockOidcProvider
import bayern.kickner.noggerl.dev.MockUser
import java.net.URI
import java.net.URLDecoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

class OidcClientTest {
    private val provider = MockOidcProvider(autoLogin = MockUser("u-1", "Ada", listOf("family", "admin")))
    private var now = 1_000_000_000_000L
    private val client = client()

    private fun client(issuer: String = provider.issuer, secret: String = provider.clientSecret) =
        OidcClient(OidcConfig(issuer, "noggerl", secret), "https://rezepte.example.com/auth/callback", clock = { now })

    @AfterTest
    fun stop() = provider.close()

    private fun start(client: OidcClient = this.client, path: String = "/r/pizza") =
        assertIs<ResultOf2.Success<LoginStart>>(client.startLogin(path)).value

    /** Follows the redirect to the provider like a browser and returns the query of the callback. */
    private fun authorize(start: LoginStart): Map<String, String> {
        val http = HttpClient.newHttpClient()
        val response = http.send(HttpRequest.newBuilder(URI(start.redirectUrl)).build(), HttpResponse.BodyHandlers.discarding())
        return URI(response.headers().firstValue("Location").get()).rawQuery.split('&')
            .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), Charsets.UTF_8) }
    }

    private fun finish(start: LoginStart, client: OidcClient = this.client, cookie: String? = start.cookie, change: (Map<String, String>) -> Map<String, String> = { it }): ResultOf2<SignedIn, LoginError> {
        val query = change(authorize(start))
        return client.finishLogin(cookie, query["state"], query["code"], query["error"], query["error_description"])
    }

    private fun user(result: ResultOf2<SignedIn, LoginError>) = assertIs<ResultOf2.Success<SignedIn>>(result).value.user

    private fun error(result: ResultOf2<*, LoginError>) = assertIs<ResultOf2.Failure<LoginError>>(result).value

    @Test
    fun `sign-in returns the user with groups and the page to go back to`() {
        val signedIn = assertIs<ResultOf2.Success<SignedIn>>(finish(start())).value
        assertEquals(User("u-1", "Ada", listOf("family", "admin")), signedIn.user)
        assertEquals("/r/pizza", signedIn.returnPath)
    }

    @Test
    fun `the request uses PKCE and asks for groups`() {
        authorize(start())
        val query = provider.lastAuthorization
        assertEquals("openid profile groups", query["scope"])
        assertEquals("S256", query["code_challenge_method"])
        assertEquals("https://rezepte.example.com/auth/callback", query["redirect_uri"])
        assertNotEquals(start().redirectUrl, start().redirectUrl)
    }

    @Test
    fun `missing claims have fallbacks`() {
        provider.autoLogin = MockUser("u-2", name = null, groups = null, username = "ada")
        assertEquals(User("u-2", "ada", emptyList()), user(finish(start())))
        provider.autoLogin = MockUser("u-3", name = null, groups = null)
        assertEquals("u-3", user(finish(start())).name)
    }

    @Test
    fun `a callback of another browser is refused`() {
        assertEquals(LoginError.StateMismatch, error(finish(start()) { it + ("state" to "other") }))
        assertEquals(LoginError.UnknownAttempt, error(finish(start(), cookie = null)))
        assertEquals(LoginError.UnknownAttempt, error(finish(start(), cookie = "made.up")))
    }

    @Test
    fun `an attempt expires`() {
        val start = start()
        now += 11 * 60_000
        assertEquals(LoginError.UnknownAttempt, error(finish(start)))
    }

    @Test
    fun `a user the provider does not let in is denied`() {
        provider.autoLogin = MockUser("u-4", "Eve", allowed = false)
        assertIs<LoginError.Denied>(error(finish(start())))
    }

    @Test
    fun `a code works only once`() {
        val start = start()
        val query = authorize(start)
        val finish = { client.finishLogin(start.cookie, query["state"], query["code"], null, null) }
        assertIs<ResultOf2.Success<SignedIn>>(finish())
        assertIs<LoginError.Rejected>(error(finish()))
    }

    @Test
    fun `problems of the provider are told apart`() {
        provider.rejectUserInfo = true
        assertIs<LoginError.Rejected>(error(finish(start())))
        val wrongSecret = client(secret = "wrong")
        assertIs<LoginError.ProviderMisconfigured>(error(finish(start(wrongSecret), wrongSecret)))
        assertIs<LoginError.ProviderUnavailable>(error(client(issuer = "http://localhost:1").startLogin("/")))
    }
}
