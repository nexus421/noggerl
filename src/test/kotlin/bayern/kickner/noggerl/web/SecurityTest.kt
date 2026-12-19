package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.auth.Sessions
import bayern.kickner.noggerl.config.Language
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SecurityTest {
    @Test
    fun `without a session pages lead to the sign-in and back`() = testNoggerl {
        val page = get("/r/pizza?servings=3", user = null)
        assertEquals(HttpStatusCode.Found, page.status)
        assertEquals("/auth/login?return=%2Fr%2Fpizza%3Fservings%3D3", page.headers[HttpHeaders.Location])
        assertEquals(HttpStatusCode.Unauthorized, post("/new", user = null).status)
    }

    @Test
    fun `health static files and the signed out page are public`() = testNoggerl {
        listOf("/healthz", "/static/noggerl.css", "/signed-out").forEach { assertEquals(HttpStatusCode.OK, get(it, user = null).status, it) }
    }

    @Test
    fun `a forged session is no session`() = testNoggerl {
        assertEquals(HttpStatusCode.OK, get("/").status)
        val forged = Sessions("cd".repeat(32)).encode(editor)
        listOf(forged, "made.up", "").forEach { value ->
            assertEquals(HttpStatusCode.Found, client.get("/") { header(HttpHeaders.Cookie, "$SESSION_COOKIE=$value") }.status, value)
        }
    }

    @Test
    fun `an expired session is called by its name`() = testNoggerl {
        val answer = post("/new", user = null)
        assertEquals(HttpStatusCode.Unauthorized, answer.status)
        assertContains(answer.bodyAsText(), services.texts.sessionExpired)
    }

    @Test
    fun `a post from another site is refused`() = testNoggerl {
        val id = store(noggerlRecipe)
        listOf("https://evil.example", "null", null).forEach { origin ->
            assertEquals(HttpStatusCode.Forbidden, post("/r/$id/delete", origin = origin).status, "$origin")
            assertEquals(HttpStatusCode.Forbidden, post("/auth/logout", origin = origin).status, "$origin")
        }
        assertEquals(1, services.recipes.all().size)
    }

    @Test
    fun `every answer has the security headers`() = testNoggerl {
        listOf("/", "/healthz", "/nope", "/static/noggerl.css").forEach { path ->
            val headers = get(path).headers
            assertEquals(
                "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data: blob:; frame-ancestors 'none'; form-action 'self'; base-uri 'none'",
                headers["Content-Security-Policy"], path
            )
            assertEquals("nosniff", headers["X-Content-Type-Options"])
            assertEquals("same-origin", headers["Referrer-Policy"])
        }
    }

    @Test
    fun `pages are never cached and static files for an hour`() = testNoggerl {
        assertEquals("no-store", get("/").headers[HttpHeaders.CacheControl])
        assertEquals("public, max-age=3600", get("/static/noggerl.css").headers[HttpHeaders.CacheControl])
        assertEquals("no-store", get("/static/nope.css").headers[HttpHeaders.CacheControl])
    }

    @Test
    fun `an unexpected error shows no details`() = testNoggerl(extra = { routing { get("/boom") { error("secret detail") } } }) {
        val page = get("/boom")
        assertEquals(HttpStatusCode.InternalServerError, page.status)
        assertContains(page.bodyAsText(), "Da is was schiefganga.")
        assertFalse("secret detail" in page.bodyAsText())
    }

    @Test
    fun `an unknown page is a friendly 404`() = testNoggerl {
        val page = get("/nope/nothing")
        assertEquals(HttpStatusCode.NotFound, page.status)
        assertContains(page.bodyAsText(), "Des gibt's ned.")
        assertNull(page.headers[HttpHeaders.Location])
    }

    @Test
    fun `the language of the config is used everywhere`() {
        testNoggerl { get("/").bodyAsText().let { assertContains(it, """<html lang="de">"""); assertContains(it, "Was koch ma heid?") } }
        testNoggerl(Language.EN) { get("/").bodyAsText().let { assertContains(it, """<html lang="en">"""); assertFalse("koch ma" in it) } }
    }
}
