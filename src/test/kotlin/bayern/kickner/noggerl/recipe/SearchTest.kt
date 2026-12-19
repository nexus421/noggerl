package bayern.kickner.noggerl.recipe

import kotlin.test.Test
import kotlin.test.assertEquals

class SearchTest {
    private fun stored(id: String, title: String, tags: List<String>, vararg ingredients: String) =
        StoredRecipe(id, Recipe(title, tags = tags, ingredients = ingredients.map { Ingredient(1.0, "g", it) }), hasPhoto = false)

    private val recipes = listOf(
        stored("a", "Tortellini in Soße", listOf("Schnell"), "Schmelzkäse", "Sahne"),
        stored("b", "Pizzateig", listOf("Grundrezept"), "Mehl", "Olivenöl"),
        stored("c", "Käsespätzle", listOf("schnell", "Vegetarisch"), "Mehl"),
    )

    private fun find(query: String, tag: String? = null) = search(recipes, query, tag).joinToString("") { it.id }

    @Test
    fun `case umlauts and their spellings do not matter`() {
        listOf("kase", "KÄSE", "kaese", "Käse").forEach { assertEquals("ac", find(it), it) }
        listOf("sosse", "soße", "SOSSE").forEach { assertEquals("a", find(it), it) }
        listOf("öl", "oel", "ol").forEach { assertEquals("b", find(it), it) }
    }

    @Test
    fun `every word has to match somewhere`() {
        assertEquals("c", find("mehl käse"))
        assertEquals("", find("mehl sahne"))
        assertEquals("abc", find("  "))
    }

    @Test
    fun `tag and query work together`() {
        assertEquals("ac", find("", "schnell"))
        assertEquals("c", find("mehl", "Schnell"))
        assertEquals("", find("", "Schn"))
    }

    @Test
    fun `tags in use are listed once`() {
        assertEquals(listOf("Grundrezept", "Schnell", "Vegetarisch"), tagsOf(recipes))
    }
}
