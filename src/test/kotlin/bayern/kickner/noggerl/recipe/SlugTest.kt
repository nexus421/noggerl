package bayern.kickner.noggerl.recipe

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SlugTest {
    @Test
    fun `umlauts accents and punctuation become a readable id`() {
        assertEquals("kaesespaetzle", slugOf("Käsespätzle"))
        assertEquals("griessnoggerl", slugOf("Grießnoggerl"))
        assertEquals("tortellini-in-schinken-sahne-sosse", slugOf("Tortellini in Schinken-Sahne-Soße "))
        assertEquals("creme-brulee", slugOf("Crème brûlée"))
        assertEquals("aepfel", slugOf("ÄPFEL"))
    }

    @Test
    fun `a title without letters still gets an id`() {
        assertEquals("recipe", slugOf("???"))
        assertEquals("recipe-2", freeId("🍲") { it == "recipe" })
    }

    @Test
    fun `a taken id gets the next free number`() {
        assertEquals("pizzateig", freeId("Pizzateig") { false })
        assertEquals("pizzateig-3", freeId("Pizzateig") { it in setOf("pizzateig", "pizzateig-2") })
    }

    @Test
    fun `ids are short and always valid`() {
        val long = slugOf("a".repeat(59) + " b " + "c".repeat(200))
        assertTrue(long.length <= 60, long)
        assertTrue(isRecipeId(long), long)
    }

    @Test
    fun `only ids Noggerl could have created are accepted`() {
        listOf("", "..", "a/b", "A", "a--b", "-a", "a-", "a.b", "ä").forEach { assertFalse(isRecipeId(it), it) }
        assertTrue(isRecipeId("pizzateig-2"))
    }
}
