package bayern.kickner.noggerl.recipe

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One recipe, the content of `recipe.json`. Its id is the name of its directory and not part of the file.
 *
 * @property servings What all amounts in [ingredients] refer to.
 * @property tags Free text. A tag exists as long as a recipe has it.
 * @property steps Numbered in the view, never in the text.
 * @property source Where the recipe comes from, a name or a link.
 * @property createdAt Unix milliseconds, set by [RecipeStore].
 * @property updatedAt Unix milliseconds, set by [RecipeStore].
 */
@Serializable
data class Recipe(
    val title: String,
    val description: String? = null,
    val servings: Int = 1,
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    val tags: List<String> = emptyList(),
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val notes: String? = null,
    val source: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    /** Preparation plus cooking, `null` when neither is known. */
    val totalMinutes: Int? get() = listOfNotNull(prepMinutes, cookMinutes).ifEmpty { null }?.sum()
}

/**
 * One line of the ingredient list.
 *
 * @property amount Always one concrete number greater than zero, never a range.
 * @property unit Never converted, only the amount is scaled.
 * @property note Shown after the name, such as "gerieben".
 */
@Serializable
data class Ingredient(val amount: Double, val unit: String, val name: String, val note: String? = null)

/** Reads and writes recipe files. Unknown keys are ignored, so the format can grow. */
@OptIn(ExperimentalSerializationApi::class)
val recipeJson: Json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    prettyPrintIndent = "  "
}
