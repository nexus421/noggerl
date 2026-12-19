package bayern.kickner.noggerl.web

import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FormRoutesTest {
    private val fields = arrayOf(
        "title" to "Kraut & Noggerl", "servings" to "4", "prepMinutes" to "10", "newTags" to "Herzhaft",
        "amount-0" to "1,5", "unit-0" to "kg", "name-0" to "Sauerkraut", "note-0" to "mild", "step-0" to "Kochen.",
    )
    private val picture = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()

    @Test
    fun `a new recipe is stored with its photo`() = testNoggerl {
        assertEquals(HttpStatusCode.OK, get("/new").status)
        val answer = submit("/new", *fields, "action" to "save", photo = picture)
        assertEquals(HttpStatusCode.SeeOther, answer.status)
        assertEquals("/r/kraut-noggerl", answer.headers[HttpHeaders.Location])
        val stored = assertNotNull(services.recipes.find("kraut-noggerl"))
        assertTrue(stored.hasPhoto)
        assertEquals(1.5, stored.recipe.ingredients.single().amount)
        assertEquals(listOf("Herzhaft"), stored.recipe.tags)
    }

    @Test
    fun `without a button name the form saves as well`() = testNoggerl {
        assertEquals(HttpStatusCode.SeeOther, submit("/new", *fields).status)
        assertFalse(services.recipes.all().single().hasPhoto)
    }

    @Test
    fun `a row button answers with the changed form and stores nothing`() = testNoggerl {
        val answer = submit("/new", *fields, "action" to "add-ingredient", photo = picture)
        assertEquals(HttpStatusCode.OK, answer.status)
        val page = answer.bodyAsText()
        listOf("Kraut &amp; Noggerl", "1,5", "Sauerkraut", "mild", "Kochen.", "name=\"name-1\"", "Herzhaft").forEach { assertContains(page, it) }
        assertTrue(services.recipes.all().isEmpty())
    }

    @Test
    fun `an unreadable photo keeps everything that was typed`() = testNoggerl {
        val answer = submit("/new", *fields, "action" to "save", photo = "no image".toByteArray())
        assertEquals(HttpStatusCode.UnprocessableEntity, answer.status)
        val page = answer.bodyAsText()
        assertContains(page, "Des Foto kann i ned lesen.")
        listOf("Kraut &amp; Noggerl", "Sauerkraut", "Kochen.").forEach { assertContains(page, it) }
        assertTrue(services.recipes.all().isEmpty())
    }

    @Test
    fun `mistakes come back with the form`() = testNoggerl {
        val answer = submit("/new", "title" to "", "servings" to "4", "amount-0" to "1.000", "unit-0" to "g", "name-0" to "Mehl")
        assertEquals(HttpStatusCode.UnprocessableEntity, answer.status)
        val page = answer.bodyAsText()
        assertContains(page, "Ohne Nam geht's ned.")
        assertContains(page, "Zutat 1:")
        assertContains(page, "1.000")
    }

    /** The script swaps only this list after a mistake, so a chosen photo stays chosen. */
    @Test
    fun `the list of mistakes is always there`() = testNoggerl {
        assertContains(get("/new").bodyAsText(), """<ul class="errors" role="alert" hidden="hidden"></ul>""")
        assertContains(submit("/new", "title" to "").bodyAsText(), """<ul class="errors" role="alert"><li>""")
    }

    /** The script has no texts of its own. */
    @Test
    fun `the form brings the messages for the script`() = testNoggerl {
        val page = get("/new").bodyAsText()
        assertContains(page, "data-failed=\"${services.texts.errorNotSaved}\"")
        assertContains(page, "data-unreadable=\"${services.texts.errorPhoto}\"")
    }

    @Test
    fun `a request that is too large is refused`() = testNoggerl {
        assertEquals(HttpStatusCode.PayloadTooLarge, submit("/new", *fields, photo = ByteArray(21 * 1024 * 1024)).status)
        assertTrue(services.recipes.all().isEmpty())
    }

    @Test
    fun `editing shows the stored values and keeps the photo`() = testNoggerl {
        val id = store(noggerlRecipe, photo = true)
        val form = get("/r/$id/edit").bodyAsText()
        listOf("Grießnoggerl", "800", "Hartweizengrieß", "Noggerl formen.", "Suppe").forEach { assertContains(form, it) }
        val answer = submit("/r/$id", *fields)
        assertEquals("/r/$id", answer.headers[HttpHeaders.Location])
        val stored = assertNotNull(services.recipes.find(id))
        assertEquals("Kraut & Noggerl", stored.recipe.title)
        assertTrue(stored.hasPhoto)
    }

    @Test
    fun `saving a recipe somebody just deleted does not bring it back`() = testNoggerl {
        val id = store(noggerlRecipe)
        services.recipes.trash(id)
        assertEquals(HttpStatusCode.NotFound, submit("/r/$id", *fields).status)
        assertEquals(HttpStatusCode.NotFound, get("/r/$id/edit").status)
        assertTrue(services.recipes.all().isEmpty())
        assertEquals("Grießnoggerl", services.recipes.trashed().single().title)
    }

    @Test
    fun `a reader cannot write`() = testNoggerl {
        val id = store(noggerlRecipe)
        listOf("/new", "/r/$id/edit").forEach { assertEquals(HttpStatusCode.Forbidden, get(it, reader).status, it) }
        listOf("/new", "/r/$id").forEach { assertEquals(HttpStatusCode.Forbidden, submit(it, *fields, user = reader).status, it) }
        assertEquals("Grießnoggerl", services.recipes.all().single().recipe.title)
    }
}
