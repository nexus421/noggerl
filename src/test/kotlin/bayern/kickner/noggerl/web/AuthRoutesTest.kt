package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.dev.MockOidcProvider
import bayern.kickner.noggerl.dev.MockUser
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class AuthRoutesTest {
    private val provider = MockOidcProvider(autoLogin = MockUser("u-1", "Ada", listOf("admin")))

    @AfterTest
    fun stop() = provider.close()

    private fun withProvider(block: suspend TestNoggerl.() -> Unit) = testNoggerl(issuer = provider.issuer, clientSecret = provider.clientSecret, block = block)

    private fun HttpResponse.cookie(name: String) = headers.getAll(HttpHeaders.SetCookie).orEmpty().first { it.startsWith("$name=") }

    /** Walks through the sign-in like a browser and returns the answer of the callback. */
    private suspend fun TestNoggerl.signIn(path: String = "/auth/login?return=%2Fr%2Fpizza"): HttpResponse {
        val start = get(path, user = null)
        assertEquals(HttpStatusCode.Found, start.status)
        val atProvider = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI(start.headers[HttpHeaders.Location]!!)).build(), BodyHandlers.discarding())
        val callback = atProvider.headers().firstValue("Location").get().removePrefix(ORIGIN)
        return client.get(callback) { header(HttpHeaders.Cookie, start.cookie("__Host-noggerl_login").substringBefore(";")) }
    }

    @Test
    fun `signing in sets a session cookie although the request is plain HTTP`() = withProvider {
        val answer = signIn()
        assertEquals(HttpStatusCode.Found, answer.status)
        assertEquals("/r/pizza", answer.headers[HttpHeaders.Location])
        val cookie = answer.cookie(SESSION_COOKIE)
        assertEquals("Path=/; Max-Age=2592000; Secure; HttpOnly; SameSite=Lax", cookie.substringAfter("; "))
        assertContains(answer.cookie("__Host-noggerl_login"), "Max-Age=0")
        val page = client.get("/") { header(HttpHeaders.Cookie, cookie.substringBefore(";")) }
        assertEquals(HttpStatusCode.OK, page.status)
        assertContains(page.bodyAsText(), "Servus, Koch!")
        assertContains(page.bodyAsText(), "title=\"Ada\"")
    }

    @Test
    fun `the sign-in never leads to another site`() = withProvider {
        assertEquals("/", signIn("/auth/login?return=%2F%2Fevil.example").headers[HttpHeaders.Location])
    }

    /** A redirect would start the sign-in again and never end. */
    @Test
    fun `a user without access gets a page and no redirect`() = withProvider {
        provider.autoLogin = MockUser("u-2", "Eve", allowed = false)
        val answer = signIn()
        assertEquals(HttpStatusCode.Forbidden, answer.status)
        assertNull(answer.headers[HttpHeaders.Location])
        assertContains(answer.bodyAsText(), "Da derfst leider ned nei.")
        assertContains(answer.bodyAsText(), "/auth/login")
    }

    @Test
    fun `an unreachable provider is an error page`() = testNoggerl {
        val answer = get("/auth/login", user = null)
        assertEquals(HttpStatusCode.ServiceUnavailable, answer.status)
        assertContains(answer.bodyAsText(), "Des Anmelden hod ned klappt.")
    }

    /** Without the page in between the provider would sign the user in again at once. */
    @Test
    fun `signing out ends on a page that stays`() = testNoggerl {
        val answer = post("/auth/logout")
        assertEquals("/signed-out", answer.headers[HttpHeaders.Location])
        assertContains(answer.cookie(SESSION_COOKIE), "Max-Age=0")
        val page = get("/signed-out", user = null)
        assertContains(page.bodyAsText(), "Pfiat di!")
        assertFalse("http-equiv" in page.bodyAsText())
    }
}
