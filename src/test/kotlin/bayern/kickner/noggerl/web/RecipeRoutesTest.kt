package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.config.Language
import bayern.kickner.noggerl.recipe.Ingredient
import bayern.kickner.noggerl.recipe.Recipe
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecipeRoutesTest {
    @Test
    fun `the list shows a hand and every recipe by title`() = testNoggerl {
        listOf("Zopf", "Brot", "Äpfel").forEach { store(Recipe(it)) }
        val page = get("/").bodyAsText()
        assertContains(page, "class=\"hand\"")
        val grid = page.substringAfter("class=\"grid\"")
        assertTrue(grid.indexOf("Äpfel") < grid.indexOf("Brot") && grid.indexOf("Brot") < grid.indexOf("Zopf"))
    }

    @Test
    fun `a filtered list has no hand`() = testNoggerl {
        store(noggerlRecipe)
        store(Recipe("Brot", tags = listOf("Backen")))
        val tagged = get("/?tag=suppe").bodyAsText()
        assertFalse("class=\"hand\"" in tagged)
        assertContains(tagged, "/r/griessnoggerl")
        assertFalse("/r/brot" in tagged)

        // A search hides the other cards instead of leaving them out, so the script can go on filtering
        val searched = get("/?q=griess").bodyAsText()
        assertFalse("class=\"hand\"" in searched)
        fun card(id: String) = searched.split("<article").first { "/r/$id\"" in it }.substringBefore('>')
        assertFalse("hidden" in card("griessnoggerl"))
        assertContains(card("brot"), "hidden=\"hidden\"")
        assertContains(get("/?q=schokolade").bodyAsText(), "Nix gfunden.")
    }

    @Test
    fun `searching inside a filter keeps the filter`() = testNoggerl {
        store(noggerlRecipe)
        assertContains(get("/?tag=Suppe").bodyAsText(), """<input type="hidden" name="tag" value="Suppe">""")
        assertContains(get("/?trumps=1").bodyAsText(), """<input type="hidden" name="trumps" value="1">""")
        assertFalse("type=\"hidden\" name=\"tag\"" in get("/").bodyAsText())
    }

    @Test
    fun `the trumps filter shows only own favourites`() = testNoggerl {
        val id = store(noggerlRecipe)
        store(Recipe("Brot"))
        services.favorites.toggle(reader.sub, id)
        assertFalse("/r/brot" in get("/?trumps=1", reader).bodyAsText())
        assertContains(get("/?trumps=1", editor).bodyAsText(), "Nix gfunden.")
    }

    @Test
    fun `without recipes the list says so`() = testNoggerl {
        assertContains(get("/").bodyAsText(), "No koa Rezept da.")
    }

    @Test
    fun `the recipe page scales the ingredients`() = testNoggerl {
        val id = store(noggerlRecipe)
        val base = get("/r/$id").bodyAsText()
        assertContains(base, "800 g")
        assertContains(base, "Hartweizengrieß")
        assertContains(base, "fein")
        val scaled = get("/r/$id?servings=5").bodyAsText()
        assertContains(scaled, "1000 g")
        assertContains(scaled, "1,25 TL")
        assertContains(scaled, "?servings=4")
        assertContains(scaled, "?servings=6")
    }

    @Test
    fun `strange servings never break the page`() = testNoggerl {
        val id = store(noggerlRecipe)
        listOf("0" to 1, "-3" to 1, "abc" to 4, "" to 4, "2.5" to 4, "99999999" to 999, "99999999999999" to 999).forEach { (value, shown) ->
            val page = get("/r/$id?servings=$value")
            assertEquals(HttpStatusCode.OK, page.status, value)
            assertContains(page.bodyAsText(), "<output>$shown</output>", message = value)
        }
    }

    @Test
    fun `text of a recipe is never markup`() = testNoggerl {
        val id = store(noggerlRecipe.copy(title = "<script>alert(1)</script>", source = "javascript:alert(1)"))
        val page = get("/r/$id").bodyAsText()
        assertFalse("<script>alert" in page)
        assertContains(page, "Alles &lt;b&gt;gut&lt;/b&gt; verrühren.")
        assertFalse("href=\"javascript" in page)
        val linked = store(Recipe("Link", source = "https://example.com/rezept"))
        assertContains(get("/r/$linked").bodyAsText(), "href=\"https://example.com/rezept\"")
    }

    @Test
    fun `a reader sees no way to change anything`() = testNoggerl {
        val id = store(noggerlRecipe)
        listOf("/", "/r/$id").forEach { path ->
            val page = get(path, reader).bodyAsText()
            listOf("/new", "/edit", "/delete", "/trash").forEach { assertFalse(it in page, "$it in $path") }
            assertContains(page, "/favorite")
        }
        assertContains(get("/r/$id").bodyAsText(), "/r/$id/edit")
    }

    /** The provider sent neither `name` nor `preferred_username`, only the id is left. */
    @Test
    fun `nobody is greeted with an id`() = testNoggerl {
        assertContains(get("/", editor.copy(name = editor.sub)).bodyAsText(), "Servus, Koch!")
        assertContains(get("/", reader.copy(name = "<b>Sepp</b>")).bodyAsText(), "Servus, Lehrling &lt;b&gt;Sepp&lt;/b&gt;!")
    }

    @Test
    fun `the greeting tells what somebody may do`() {
        testNoggerl {
            assertContains(get("/", editor).bodyAsText(), "Servus, Koch Vroni!")
            assertContains(get("/", reader).bodyAsText(), "Servus, Lehrling Sepp!")
        }
        testNoggerl(Language.EN) {
            assertContains(get("/", editor).bodyAsText(), "Hello, chef Vroni!")
            assertContains(get("/", reader).bodyAsText(), "Hello, apprentice Sepp!")
        }
    }

    /** A number there explained itself to nobody, the time is in the label of the card. */
    @Test
    fun `the corner of a card shows only the suit`() = testNoggerl {
        store(noggerlRecipe)
        val corner = get("/").bodyAsText().substringAfter("class=\"corner\"").substringBefore("</span>")
        assertContains(corner, "#schelln")
        // Only text between tags counts, the address of the icon holds digits as well
        assertFalse(">\\s*\\d".toRegex().containsMatchIn(corner), corner)
        assertContains(get("/").bodyAsText(), "1 h · 4 Portionen")
    }

    @Test
    fun `everybody can make a recipe a trump`() = testNoggerl {
        val id = store(noggerlRecipe)
        val answer = post("/r/$id/favorite", "back" to "/r/$id?servings=3", user = reader)
        assertEquals("/r/$id?servings=3", answer.headers[HttpHeaders.Location])
        assertContains(get("/r/$id", reader).bodyAsText(), "Is koa Trumpf mehr")
        assertContains(get("/", reader).bodyAsText(), "trump")
        assertContains(get("/r/$id", editor).bodyAsText(), "Zum Trumpf machen")
        assertEquals("/", post("/r/$id/favorite", "back" to "https://evil.example", user = reader).headers[HttpHeaders.Location])
        assertEquals(HttpStatusCode.NotFound, post("/r/nope/favorite", user = reader).status)
    }

    @Test
    fun `photos are cached for good because their address changes`() = testNoggerl {
        val id = store(noggerlRecipe, photo = true)
        assertContains(get("/r/$id").bodyAsText(), "/img/$id/cover.jpg?v=1700000000000")
        assertContains(get("/").bodyAsText(), "/img/$id/cover-thumb.jpg?v=1700000000000")
        val image = get("/img/$id/cover.jpg?v=1")
        assertEquals("private, max-age=31536000, immutable", image.headers[HttpHeaders.CacheControl])
        assertEquals("image/jpeg", image.headers[HttpHeaders.ContentType])
        assertContentEquals(byteArrayOf(1), image.bodyAsBytes())
        listOf("/img/$id/recipe.json", "/img/nope/cover.jpg", "/img/..%2F$id/cover.jpg").forEach { assertEquals(HttpStatusCode.NotFound, get(it).status, it) }
    }

    @Test
    fun `a recipe without photo asks for none`() = testNoggerl {
        val id = store(noggerlRecipe)
        assertFalse("/img/" in get("/r/$id").bodyAsText())
        assertEquals(HttpStatusCode.NotFound, get("/img/$id/cover.jpg").status)
        assertEquals(HttpStatusCode.NotFound, get("/r/nope").status)
    }

    @Test
    fun `English uses the dot`() = testNoggerl(Language.EN) {
        val id = store(Recipe("Pancakes", servings = 2, ingredients = listOf(Ingredient(1.0, "cup", "flour"))))
        assertContains(get("/r/$id?servings=3").bodyAsText(), "1.5 cup")
    }
}
