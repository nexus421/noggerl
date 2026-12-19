package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.ResultOf2
import bayern.kickner.noggerl.config.Language
import bayern.kickner.noggerl.i18n.TextsDe
import bayern.kickner.noggerl.recipe.Ingredient
import bayern.kickner.noggerl.recipe.Recipe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class RecipeDraftTest {
    private val recipe = Recipe(
        title = "Pizzateig",
        description = "Einfach.",
        servings = 2,
        prepMinutes = 20,
        tags = listOf("Grundrezept"),
        ingredients = listOf(Ingredient(0.5, "kg", "Mehl"), Ingredient(1.0, "Würfel", "Hefe", "frisch"), Ingredient(12.5, "ml", "Öl")),
        steps = listOf("Kneten.", "Ruhen\nlassen."),
        source = "Oma",
    )

    private fun RecipeDraft.recipe() = assertIs<ResultOf2.Success<Recipe>>(toRecipe(Language.DE, TextsDe)).value
    private fun RecipeDraft.errors() = assertIs<ResultOf2.Failure<List<String>>>(toRecipe(Language.DE, TextsDe)).value
    private val draft = draftOf(recipe, Language.DE)

    @Test
    fun `editing without a change changes nothing`() {
        assertEquals(recipe, draft.recipe())
        assertEquals("0,5", draft.ingredients[0].amount)
    }

    @Test
    fun `rows keep the order of the request and not of their number`() {
        val sent = draftOf(
            listOf("amount-2", "unit-2", "name-2", "amount-0", "unit-0", "name-0", "step-1", "step-0").map { it to it } + ("title" to "X")
        )
        assertEquals(listOf("name-2", "name-0"), sent.ingredients.map { it.name })
        assertEquals(listOf("step-1", "step-0"), sent.steps)
    }

    @Test
    fun `row buttons change exactly their row`() {
        fun names(action: String) = draft.apply(action).ingredients.map { it.name }
        assertEquals(listOf("Mehl", "Öl"), names("remove-ingredient-1"))
        assertEquals(listOf("Hefe", "Mehl", "Öl"), names("up-ingredient-1"))
        assertEquals(listOf("Mehl", "Öl", "Hefe"), names("down-ingredient-1"))
        assertEquals(listOf("Mehl", "Hefe", "Öl", ""), names("add-ingredient"))
        assertEquals(listOf("Ruhen\nlassen.", "Kneten."), draft.apply("down-step-0").steps)
        assertEquals(3, draft.apply("add-step").steps.size)
    }

    @Test
    fun `buttons that make no sense change nothing`() {
        listOf("up-ingredient-0", "down-ingredient-2", "remove-ingredient-9", "remove-step-x", "nope", "").forEach { assertEquals(draft, draft.apply(it), it) }
    }

    @Test
    fun `empty rows are dropped`() {
        val sent = draft.copy(ingredients = draft.ingredients + IngredientDraft(" ", "g", "", ""), steps = draft.steps + "  ")
        assertEquals(recipe, sent.recipe())
    }

    @Test
    fun `amounts that are no clear number are refused with their row`() {
        listOf("", "1-2", "1.000", "viel").forEach { amount ->
            val sent = draft.copy(ingredients = draft.ingredients + IngredientDraft(amount, "g", "Salz", ""))
            assertEquals(listOf(TextsDe.errorAmount(4)), sent.errors(), amount)
        }
        assertEquals(listOf(TextsDe.errorIngredient(1)), draft.copy(ingredients = listOf(IngredientDraft("1", "g", " ", ""))).errors())
    }

    @Test
    fun `all problems are reported at once`() {
        val sent = draft.copy(title = " ", servings = "0", prepMinutes = "1,5", ingredients = listOf(IngredientDraft("x", "g", "Salz", "")))
        assertEquals(listOf(TextsDe.errorTitle, TextsDe.errorServings, TextsDe.errorMinutes, TextsDe.errorAmount(1)), sent.errors())
        assertEquals(listOf(TextsDe.errorServings), draft.copy(servings = "1000").errors())
        assertEquals(listOf(TextsDe.errorMinutes), draft.copy(cookMinutes = "-5").errors())
    }

    @Test
    fun `new tags are split trimmed and unique`() {
        val sent = draft.copy(tags = listOf("Grundrezept"), newTags = " Schnell, grundrezept ,, schnell,Für Gäste ")
        assertEquals(listOf("Grundrezept", "Schnell", "Für Gäste"), sent.recipe().tags)
    }

    @Test
    fun `empty texts are not stored`() {
        val stored = draft.copy(description = " ", source = "", notes = "\n", prepMinutes = "").recipe()
        assertEquals(listOf(null, null, null, null), listOf(stored.description, stored.source, stored.notes, stored.prepMinutes))
    }
}
