package bayern.kickner.noggerl.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

class SessionsTest {
    private var now = 1_000_000_000_000L
    private val sessions = Sessions("ab".repeat(32)) { now }
    private val user = User("u-1", "Jürgen Größl", listOf("family", "vip"))

    @Test
    fun `a session survives the cookie`() {
        assertEquals(user, sessions.decode(sessions.encode(user)))
    }

    @Test
    fun `a changed or foreign cookie is worthless`() {
        val cookie = sessions.encode(user)
        cookie.indices.filter { cookie[it] != '.' }.forEach { i ->
            val changed = cookie.replaceRange(i, i + 1, if (cookie[i] == 'A') "B" else "A")
            assertEquals(null, sessions.decode(changed)?.takeIf { it != user }, "position $i")
        }
        assertNull(sessions.decode(cookie.replaceFirst(cookie.take(1), "X")))
        assertNull(Sessions("cd".repeat(32)) { now }.decode(cookie))
        listOf(null, "", ".", "a.b", "a.b.c", "ä.ö").forEach { assertNull(sessions.decode(it)) }
    }

    /** Max-Age is only a request to the browser, the server has to check the age itself. */
    @Test
    fun `a session ends after 30 days`() {
        val cookie = sessions.encode(user)
        now += 29.days.inWholeMilliseconds
        assertEquals(user, sessions.decode(cookie))
        now += (1.days + 1.seconds).inWholeMilliseconds
        assertNull(sessions.decode(cookie))
    }

    @Test
    fun `only own pages are a target after the sign-in`() {
        assertEquals("/r/pizzateig?servings=3", safeReturnPath("/r/pizzateig?servings=3"))
        listOf(null, "", "//evil.example", "https://evil.example", "/\\evil.example", "/auth/login", "/signed-out", "r/x", "/a\r\nb").forEach {
            assertEquals("/", safeReturnPath(it), "$it")
        }
    }
}
