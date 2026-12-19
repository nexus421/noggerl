package bayern.kickner.noggerl.recipe

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class RecipeJsonTest {
    private val recipe = Recipe(
        title = "Käsespätzle",
        description = "Wie bei Oma.",
        servings = 4,
        prepMinutes = 30,
        cookMinutes = 15,
        tags = listOf("Hauptgericht"),
        ingredients = listOf(Ingredient(400.0, "g", "Mehl"), Ingredient(200.0, "g", "Bergkäse", "gerieben")),
        steps = listOf("Teig schlagen.", "Spätzle schaben."),
        notes = "Mit Röstzwiebeln.",
        source = "Oma",
        createdAt = 1,
        updatedAt = 2,
    )

    @Test
    fun `a recipe survives the file`() {
        assertEquals(recipe, recipeJson.decodeFromString<Recipe>(recipeJson.encodeToString<Recipe>(recipe)))
    }

    @Test
    fun `unknown keys are ignored and missing ones get defaults`() {
        val loaded = recipeJson.decodeFromString<Recipe>("""{"title": "X", "formatVersion": 7}""")
        assertEquals(Recipe(title = "X"), loaded)
        assertEquals(1, loaded.servings)
    }

    @Test
    fun `empty fields are left out of the file`() {
        assertFalse("notes" in recipeJson.encodeToString<Recipe>(Recipe(title = "X")))
    }

    @Test
    fun `the total time is the sum of what is known`() {
        assertEquals(45, recipe.totalMinutes)
        assertEquals(15, recipe.copy(prepMinutes = null).totalMinutes)
        assertNull(recipe.copy(prepMinutes = null, cookMinutes = null).totalMinutes)
    }
}
