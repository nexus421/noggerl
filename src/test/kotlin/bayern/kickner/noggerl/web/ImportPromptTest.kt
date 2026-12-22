package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.ResultOf2
import bayern.kickner.noggerl.config.Language
import bayern.kickner.noggerl.i18n.textsFor
import bayern.kickner.noggerl.recipe.Ingredient
import bayern.kickner.noggerl.recipe.Recipe
import kotlinx.serialization.descriptors.elementNames
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The prompt has to fit what the import reads, in both languages. */
class ImportPromptTest {
    private val tags = listOf("Süß & fein", "Brotzeit")

    private fun forBoth(check: (Language, String) -> Unit) = Language.entries.forEach { language ->
        listOf(tags, emptyList()).forEach { check(language, textsFor(language).importPrompt(it)) }
    }

    @Test
    fun `the example can be imported`() = forBoth { language, prompt ->
        val texts = textsFor(language)
        val recipe = assertIs<ResultOf2.Success<Recipe>>(importedDrafts(prompt, language).single().toRecipe(language, texts)).value
        assertTrue(recipe.ingredients.size > 2 && recipe.steps.size > 1)
        recipe.ingredients.forEach { assertContains(texts.units, it.unit) }
    }

    @Test
    fun `every field is explained`() = forBoth { _, prompt ->
        val fields = Recipe.serializer().descriptor.elementNames + Ingredient.serializer().descriptor.elementNames - setOf("createdAt", "updatedAt")
        val rules = prompt.substringBefore("```")
        assertEquals(emptyList(), fields.filterNot { "\\b$it\\b".toRegex() in rules })
    }

    @Test
    fun `the units of the form and the known tags are offered`() = forBoth { language, prompt ->
        assertContains(prompt, textsFor(language).units.joinToString())
        assertContains(textsFor(language).importPrompt(tags), "Süß & fein, Brotzeit")
    }

    /** The script and people without it just add the link or text at the end. */
    @Test
    fun `the source comes last on its own line`() = forBoth { _, prompt -> assertTrue(prompt.endsWith(":\n")) }

    @Test
    fun `the prompt keeps the writing rules`() = forBoth { _, prompt -> assertTrue(prompt.none { it in ";\u2013\u2014" }) }
}
