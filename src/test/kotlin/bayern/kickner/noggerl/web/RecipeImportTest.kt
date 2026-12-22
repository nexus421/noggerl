package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.ResultOf2
import bayern.kickner.noggerl.config.Language
import bayern.kickner.noggerl.i18n.TextsDe
import bayern.kickner.noggerl.recipe.Ingredient
import bayern.kickner.noggerl.recipe.Recipe
import bayern.kickner.noggerl.recipe.recipeJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class RecipeImportTest {
    private val soup = """{"title": "Suppe", "servings": 2, "ingredients": [{"amount": 1.5, "unit": "l", "name": "Brühe", "note": null}], "steps": ["Kochen."]}"""
    private val cake = """{"title": "Kuchen", "servings": 12, "ingredients": [], "steps": []}"""

    private fun drafts(text: String) = importedDrafts(text, Language.DE)
    private fun titles(text: String) = drafts(text).map { it.title }
    private fun RecipeDraft.recipe() = assertIs<ResultOf2.Success<Recipe>>(toRecipe(Language.DE, TextsDe)).value
    private fun RecipeDraft.errors() = assertIs<ResultOf2.Failure<List<String>>>(toRecipe(Language.DE, TextsDe)).value

    @Test
    fun `one recipe or many`() {
        assertEquals(listOf("Suppe"), titles(soup))
        assertEquals(listOf("Suppe"), titles("[$soup]"))
        assertEquals(listOf("Suppe", "Kuchen"), titles("[$soup, $cake]"))
    }

    @Test
    fun `a stored recipe comes back unchanged`() {
        val recipe = noggerlRecipe.copy(description = "Wie \"bei\" Oma [alt] {neu}.", notes = "Eins\nzwei \\ drei", source = "https://example.com/?a=[1]")
        assertEquals(recipe, drafts(recipeJson.encodeToString(recipe)).single().recipe())
    }

    @Test
    fun `text around the JSON does not matter`() {
        assertEquals(listOf("Suppe"), titles("Gern [1], hier ist \"dein Rezept:\n\n```json\n[$soup]\n```\n\nQuelle: [1] [Seite](https://example.com)"))
    }

    /** Not every bracket in the chatter around it belongs to the JSON, and not every one is closed. */
    @Test
    fun `brackets in the text around the JSON do not matter`() {
        listOf("Leider ohne Foto :-[\n", "Hier ist {dein Rezept} [1: Seite\n", "Im Format [ { ... } ]:\n", "Das \"[\" steht für eine Liste.\n").forEach { chatter ->
            assertEquals(listOf("Suppe", "Kuchen"), titles("$chatter[$soup, $cake]\n$chatter"), chatter)
        }
        assertEquals(listOf("Suppe"), titles("Hier ist {dein Rezept} [1: Seite\n$soup\nGuten Appetit :-["))
    }

    @Test
    fun `every recipe counts when each one has its own block`() {
        assertEquals(listOf("Suppe", "Kuchen"), titles("Erstens:\n```json\n$soup\n```\nZweitens:\n```json\n[$cake]\n```"))
    }

    /** Copied from a chat, the indentation is often made of them. */
    @Test
    fun `non-breaking spaces are spaces`() = assertEquals(listOf("Suppe"), titles("[\n\u00A0\u00A0$soup\n]"))

    /** Otherwise recipes would be missing without a word. An open bracket right before a recipe looks like a list that is cut off. */
    @Test
    fun `an answer that is cut off or broken counts as a whole`() {
        listOf("[$soup, {\"title\": \"Kuch", "[\n$soup", "[$soup, $cake", "$soup {\"title\": Kuchen oder so}", "[$soup, \"Kuchen\"]", "\"title\": \"Kuchen\", \"ingredients\": [{\"amount\": 1}]}, $soup]").forEach {
            assertEquals(emptyList(), titles(it), it)
        }
    }

    @Test
    fun `an answer without a recipe gives none`() {
        listOf("", "Den Link kann ich nicht öffnen.", "[]", "{}", "[1]", "{\"error\": \"nix\"}", "[{}]", "{\"title\": [\"Suppe\"]}", "}{", "[".repeat(100_000)).forEach {
            assertEquals(emptyList(), titles(it), it.take(40))
        }
    }

    /** Typed by hand `1.125` could be a thousand in German, a JSON number is always clear. */
    @Test
    fun `numbers are read as numbers`() {
        fun amount(json: String) = drafts("""{"title": "X", "servings": 4.0, "prepMinutes": 90, "cookMinutes": 0, "ingredients": [{"amount": $json, "unit": "g", "name": "Mehl"}]}""").single()
        mapOf("1.125" to 1.125, "1000" to 1000.0, "1e3" to 1000.0, "0.5" to 0.5, "\"1,5\"" to 1.5, "\" 2 \"" to 2.0).forEach { (json, expected) ->
            val recipe = amount(json).recipe()
            assertEquals(listOf(Ingredient(expected, "g", "Mehl")), recipe.ingredients, json)
            assertEquals(listOf(4, 90, null), listOf(recipe.servings, recipe.prepMinutes, recipe.cookMinutes))
        }
        listOf("null", "0", "-1", "\"2-3\"", "\"etwas\"", "1e400").forEach { assertEquals(listOf(TextsDe.errorAmount(1)), amount(it).errors(), it) }
    }

    @Test
    fun `what is missing stays empty and is reported`() {
        val draft = drafts("""{"title": null, "description": null, "tags": null, "ingredients": [{"name": "Salz"}], "steps": null}""").single()
        assertEquals(RecipeDraft(servings = "", ingredients = listOf(IngredientDraft(name = "Salz")), steps = emptyList()), draft)
        assertEquals(listOf(TextsDe.errorTitle, TextsDe.errorServings, TextsDe.errorAmount(1), TextsDe.errorIngredient(1)), draft.errors())
    }

    @Test
    fun `null in a list is no text`() {
        val recipe = drafts("""{"title": "X", "servings": 1, "tags": [null, "Suppe"], "steps": [null, "Kochen."]}""").single().recipe()
        assertEquals(listOf("Suppe") to listOf("Kochen."), recipe.tags to recipe.steps)
    }
}
