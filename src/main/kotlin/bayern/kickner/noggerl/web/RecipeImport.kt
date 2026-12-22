package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.config.Language
import bayern.kickner.noggerl.recipe.formatAmount
import bayern.kickner.noggerl.recipe.recipeJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Chats like to indent with it, but JSON does not allow it. */
private const val NON_BREAKING_SPACE = '\u00A0'

/** How an object with a key starts, alone or as the first one of an array. */
private val jsonStart = "(\\[\\s*)?\\{\\s*\"".toRegex()

/** A recipe as an LLM writes it: everything may be missing, and a number may be a text. */
@Serializable
private class ImportedRecipe(
    val title: JsonPrimitive? = null,
    val description: JsonPrimitive? = null,
    val servings: JsonPrimitive? = null,
    val prepMinutes: JsonPrimitive? = null,
    val cookMinutes: JsonPrimitive? = null,
    val tags: List<JsonPrimitive>? = null,
    val ingredients: List<ImportedIngredient>? = null,
    val steps: List<JsonPrimitive>? = null,
    val notes: JsonPrimitive? = null,
    val source: JsonPrimitive? = null,
)

@Serializable
private class ImportedIngredient(val amount: JsonPrimitive? = null, val unit: JsonPrimitive? = null, val name: JsonPrimitive? = null, val note: JsonPrimitive? = null)

/**
 * The recipes in the answer of an LLM: objects or arrays in the format of `recipe.json`, with any text around them. They
 * become drafts, so [RecipeDraft.toRecipe] checks them like a form filled by hand.
 *
 * @return Empty when there is no recipe, but also when only a part of the answer is readable. A recipe never gets lost
 * without a word.
 */
fun importedDrafts(text: String, language: Language): List<RecipeDraft> = runCatching {
    jsonPartsOf(text.replace(NON_BREAKING_SPACE, ' ')).flatMap { part ->
        if (part.startsWith('[')) recipeJson.decodeFromString<List<ImportedRecipe>>(part) else listOf(recipeJson.decodeFromString<ImportedRecipe>(part))
    }.map { it.toDraft(language) }
}.getOrDefault(emptyList())

/**
 * Every part of [text] that starts like JSON, up to the bracket that closes it. Other brackets, such as in `[1]`, belong
 * to the text around. A part that never closes reaches to the end.
 */
private fun jsonPartsOf(text: String): List<String> {
    val parts = mutableListOf<String>()
    var start = 0
    var depth = 0
    var quoted = false
    var escaped = false
    text.forEachIndexed { i, char ->
        when {
            escaped -> escaped = false
            quoted -> if (char == '\\') escaped = true else quoted = char != '"'
            depth == 0 -> if (jsonStart.matchesAt(text, i)) {
                start = i
                depth = 1
            }
            char == '"' -> quoted = true
            char == '[' || char == '{' -> depth++
            char == ']' || char == '}' -> if (--depth == 0) parts += text.substring(start, i + 1)
        }
    }
    if (depth > 0) parts += text.substring(start)
    return parts
}

private fun ImportedRecipe.toDraft(language: Language): RecipeDraft {
    require(title != null || ingredients != null || steps != null) { "not a recipe" }
    return RecipeDraft(
        title = title.text(),
        description = description.text(),
        servings = servings.number(language),
        prepMinutes = prepMinutes.number(language),
        cookMinutes = cookMinutes.number(language),
        notes = notes.text(),
        source = source.text(),
        tags = tags.orEmpty().map { it.text() },
        ingredients = ingredients.orEmpty().map { IngredientDraft(it.amount.number(language), it.unit.text(), it.name.text(), it.note.text()) },
        steps = steps.orEmpty().map { it.text() },
    )
}

private fun JsonPrimitive?.text() = this?.contentOrNull.orEmpty()

/** The number as somebody would type it. A JSON number is always clear, `1.125` typed in German could be a thousand. */
private fun JsonPrimitive?.number(language: Language): String {
    val number = this?.takeIf { it.isString.not() }?.content?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return text()
    return formatAmount(number, baseServings = 1, servings = 1, language)
}
