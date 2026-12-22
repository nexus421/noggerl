package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.i18n.TextsDe
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ImportRoutesTest {
    private fun recipe(title: String, amount: String = "2") =
        """{"title": "$title", "servings": 4, "ingredients": [{"amount": $amount, "unit": "kg", "name": "Kraut <roh>"}], "steps": ["Kochen."]}"""

    private val three = "[${recipe("Krautsalat")}, ${recipe("Grießnoggerl")}, ${recipe("Suppe", amount = "null")}]"

    private fun boxOf(page: String, row: Int) = "<input[^>]*name=\"recipe\"[^>]*value=\"$row\"[^>]*>".toRegex().find(page)?.value.orEmpty()

    @Test
    fun `the page explains the import and brings the prompt`() = testNoggerl {
        store(noggerlRecipe)
        assertContains(get("/").bodyAsText(), "href=\"/import\"")
        assertFalse("href=\"/import\"" in get("/", reader).bodyAsText())
        assertFalse("href=\"/import\"" in get("/new").bodyAsText().substringBefore("<footer"))
        val page = get("/import").bodyAsText()
        listOf("Prompt kopieren", "Mealie", "maxlength=\"10000\"", "Nimm passende aus dieser Liste: Suppe.", "data-done=\"${TextsDe.importCopied}\"").forEach { assertContains(page, it) }
    }

    @Test
    fun `one recipe opens in the form and is not stored yet`() = testNoggerl {
        val answer = post("/import", "answer" to "Gern!\n```json\n[${recipe("Krautsalat")}]\n```")
        assertEquals(HttpStatusCode.OK, answer.status)
        val page = answer.bodyAsText()
        listOf("action=\"/new\"", "value=\"Krautsalat\"", "value=\"2\"", "Kraut &lt;roh&gt;", "Kochen.").forEach { assertContains(page, it) }
        assertTrue(services.recipes.all().isEmpty())
    }

    @Test
    fun `one recipe with a mistake opens in the form with the reason`() = testNoggerl {
        val answer = post("/import", "answer" to recipe("Krautsalat", amount = "null"))
        assertEquals(HttpStatusCode.UnprocessableEntity, answer.status)
        val page = answer.bodyAsText()
        assertContains(page, "<li>${TextsDe.errorAmount(1)}</li>")
        assertContains(page, "value=\"Krautsalat\"")
    }

    @Test
    fun `an unreadable answer stays in the field`() = testNoggerl {
        val answer = post("/import", "answer" to "Den <Link> kann ich nicht öffnen.")
        assertEquals(HttpStatusCode.UnprocessableEntity, answer.status)
        val page = answer.bodyAsText()
        assertContains(page, "Den &lt;Link&gt; kann ich nicht öffnen.</textarea>")
        assertContains(page, TextsDe.importUnreadable)
    }

    @Test
    fun `several recipes are listed and only good new ones are ticked`() = testNoggerl {
        store(noggerlRecipe)
        val answer = post("/import", "answer" to three)
        assertEquals(HttpStatusCode.OK, answer.status)
        val page = answer.bodyAsText()
        assertContains(boxOf(page, 0), "checked")
        assertFalse("disabled" in boxOf(page, 0))
        assertFalse("checked" in boxOf(page, 1) || "disabled" in boxOf(page, 1))
        assertContains(page, TextsDe.importExists)
        assertContains(boxOf(page, 2), "disabled")
        assertFalse("checked" in boxOf(page, 2))
        assertContains(page, TextsDe.errorAmount(1))
        assertEquals(1, services.recipes.all().size)
    }

    @Test
    fun `the same recipe twice in one answer is ticked once`() = testNoggerl {
        val page = post("/import", "answer" to "[${recipe("Käsespätzle")}, ${recipe("Kaesespaetzle")}]").bodyAsText()
        assertContains(boxOf(page, 0), "checked")
        assertFalse("checked" in boxOf(page, 1))
    }

    @Test
    fun `exactly the ticked recipes are stored`() = testNoggerl {
        store(noggerlRecipe)
        val answer = post("/import/save", "answer" to "[${recipe("Suppe")}, ${recipe("Grießnoggerl")}, ${recipe("Krautsalat")}]", "recipe" to "1", "recipe" to "2")
        assertEquals(HttpStatusCode.Found, answer.status)
        assertEquals("/", answer.headers[HttpHeaders.Location])
        assertEquals(setOf("griessnoggerl", "griessnoggerl-2", "krautsalat"), services.recipes.all().map { it.id }.toSet())
    }

    @Test
    fun `recipes with a mistake are never stored`() = testNoggerl {
        listOf("2", "7", "-1", "x").forEach { assertEquals(HttpStatusCode.UnprocessableEntity, post("/import/save", "answer" to three, "recipe" to it).status, it) }
        assertTrue(services.recipes.all().isEmpty())
    }

    @Test
    fun `nothing ticked shows the list again`() = testNoggerl {
        val answer = post("/import/save", "answer" to three)
        assertEquals(HttpStatusCode.UnprocessableEntity, answer.status)
        val page = answer.bodyAsText()
        assertContains(page, TextsDe.importNothingChosen)
        assertContains(page, "Krautsalat")
    }

    @Test
    fun `a big collection fits`() = testNoggerl {
        val many = List(500) { recipe("Kraut $it ${"x".repeat(1000)}") }.joinToString(prefix = "[", postfix = "]")
        assertContains(boxOf(post("/import", "answer" to many).bodyAsText(), 499), "checked")
    }

    @Test
    fun `a reader cannot import`() = testNoggerl {
        assertEquals(HttpStatusCode.Forbidden, get("/import", reader).status)
        listOf("/import", "/import/save").forEach { assertEquals(HttpStatusCode.Forbidden, post(it, "answer" to three, "recipe" to "0", user = reader).status, it) }
        assertTrue(services.recipes.all().isEmpty())
    }
}
