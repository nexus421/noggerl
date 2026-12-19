package bayern.kickner.noggerl.web

import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrashRoutesTest {
    @Test
    fun `deleting moves to the trash where only the title is left`() = testNoggerl {
        val id = store(noggerlRecipe, photo = true)
        assertEquals("/", post("/r/$id/delete").headers[HttpHeaders.Location])
        listOf("/r/$id", "/img/$id/cover.jpg", "/r/$id/edit").forEach { assertEquals(HttpStatusCode.NotFound, get(it).status, it) }
        val page = get("/trash").bodyAsText()
        assertContains(page, "Grießnoggerl")
        assertContains(page, "/trash/$id/restore")
        assertContains(page, "/trash/$id/purge")
        assertFalse("/r/$id" in page)
        assertFalse("Hartweizengrieß" in page)
    }

    @Test
    fun `a restored recipe is a trump again`() = testNoggerl {
        val id = store(noggerlRecipe)
        services.favorites.toggle(reader.sub, id)
        post("/r/$id/delete")
        assertEquals("/r/$id", post("/trash/$id/restore").headers[HttpHeaders.Location])
        assertContains(get("/r/$id", reader).bodyAsText(), "Is koa Trumpf mehr")
        assertContains(get("/trash").bodyAsText(), "Da Kübel is leer.")
    }

    @Test
    fun `delete for good leaves nothing behind`() = testNoggerl {
        val id = store(noggerlRecipe)
        services.favorites.toggle(reader.sub, id)
        post("/r/$id/delete")
        assertEquals("/trash", post("/trash/$id/purge").headers[HttpHeaders.Location])
        assertTrue(services.recipes.trashed().isEmpty())
        assertTrue(services.favorites.of(reader.sub).isEmpty())
        assertEquals(HttpStatusCode.NotFound, post("/trash/$id/restore").status)
    }

    @Test
    fun `purge touches only the trash`() = testNoggerl {
        val id = store(noggerlRecipe)
        services.favorites.toggle(reader.sub, id)
        assertEquals(HttpStatusCode.NotFound, post("/trash/$id/purge").status)
        assertEquals(1, services.recipes.all().size)
        assertEquals(setOf(id), services.favorites.of(reader.sub))
    }

    @Test
    fun `a reader has no access to the trash`() = testNoggerl {
        val id = store(noggerlRecipe)
        assertEquals(HttpStatusCode.Forbidden, post("/r/$id/delete", user = reader).status)
        services.recipes.trash(id)
        assertEquals(HttpStatusCode.Forbidden, get("/trash", reader).status)
        listOf("restore", "purge").forEach { assertEquals(HttpStatusCode.Forbidden, post("/trash/$id/$it", user = reader).status) }
        assertEquals(1, services.recipes.trashed().size)
    }
}
