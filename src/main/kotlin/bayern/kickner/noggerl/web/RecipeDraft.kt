package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.ResultOf2
import bayern.kickner.noggerl.config.Language
import bayern.kickner.noggerl.i18n.Texts
import bayern.kickner.noggerl.recipe.Ingredient
import bayern.kickner.noggerl.recipe.Recipe
import bayern.kickner.noggerl.recipe.formatAmount
import bayern.kickner.noggerl.recipe.parseAmount

/** More minutes than a week are a typing mistake. */
private const val MAX_MINUTES = 7 * 24 * 60

private val numberedField = "(amount|unit|name|note|step)-(\\d{1,9})".toRegex()
private val rowAction = "(remove|up|down)-(ingredient|step)-(\\d{1,9})".toRegex()

/** One row of the ingredient form, exactly as typed. */
data class IngredientDraft(val amount: String = "", val unit: String = "", val name: String = "", val note: String = "") {
    /** The unit is always preselected, so it does not count. */
    val isEmpty: Boolean get() = amount.isBlank() && name.isBlank() && note.isBlank()
}

/**
 * The recipe form exactly as typed, so a form with a mistake comes back with nothing lost.
 *
 * @property tags Ticked known tags.
 * @property newTags More tags, separated by commas.
 */
data class RecipeDraft(
    val title: String = "",
    val description: String = "",
    val servings: String = "4",
    val prepMinutes: String = "",
    val cookMinutes: String = "",
    val notes: String = "",
    val source: String = "",
    val tags: List<String> = emptyList(),
    val newTags: String = "",
    val ingredients: List<IngredientDraft> = listOf(IngredientDraft()),
    val steps: List<String> = listOf(""),
) {
    /**
     * The draft after a click on a row button: `add-ingredient`, `add-step`, or `remove`, `up` and `down` with kind and
     * row such as `up-step-2`. Anything else changes nothing.
     */
    fun apply(action: String): RecipeDraft {
        if (action == "add-ingredient") return copy(ingredients = ingredients + IngredientDraft())
        if (action == "add-step") return copy(steps = steps + "")
        val (change, kind, row) = rowAction.matchEntire(action)?.destructured ?: return this
        return if (kind == "step") copy(steps = steps.changed(change, row.toInt())) else copy(ingredients = ingredients.changed(change, row.toInt()))
    }

    /** The recipe, or every mistake as a message for the user. Empty rows are dropped. */
    fun toRecipe(language: Language, texts: Texts): ResultOf2<Recipe, List<String>> {
        val errors = mutableListOf<String>()
        val numberOfServings = servings.trim().toIntOrNull()?.takeIf { it in SERVINGS_RANGE }
        val preparation = prepMinutes.toMinutes()
        val cooking = cookMinutes.toMinutes()
        if (title.isBlank()) errors += texts.errorTitle
        if (numberOfServings == null) errors += texts.errorServings
        if (preparation.isFailure || cooking.isFailure) errors += texts.errorMinutes
        val parsed = ingredients.withIndex().filterNot { it.value.isEmpty }.mapNotNull { (i, row) ->
            val amount = parseAmount(row.amount, language)
            if (amount == null) errors += texts.errorAmount(i + 1)
            val named = row.name.isNotBlank() && row.unit.isNotBlank()
            if (named.not()) errors += texts.errorIngredient(i + 1)
            if (amount == null || named.not()) null else Ingredient(amount, row.unit.trim(), row.name.trim(), row.note.orNull())
        }
        if (errors.isNotEmpty() || numberOfServings == null) return ResultOf2.Failure(errors)
        return ResultOf2.Success(
            Recipe(
                title = title.trim(),
                description = description.orNull(),
                servings = numberOfServings,
                prepMinutes = preparation.getOrNull(),
                cookMinutes = cooking.getOrNull(),
                tags = (tags + newTags.split(',')).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() },
                ingredients = parsed,
                steps = steps.mapNotNull { it.orNull() },
                notes = notes.orNull(),
                source = source.orNull(),
            )
        )
    }
}

private fun String.orNull(): String? = replace("\r\n", "\n").trim().ifEmpty { null }

/** Blank means unknown. */
private fun String.toMinutes(): ResultOf2<Int?, Unit> {
    if (isBlank()) return ResultOf2.Success(null)
    val minutes = trim().toIntOrNull()?.takeIf { it in 0..MAX_MINUTES } ?: return ResultOf2.Failure(Unit)
    return ResultOf2.Success(minutes.takeIf { it > 0 })
}

private fun <T> List<T>.changed(change: String, row: Int): List<T> {
    val target = when (change) {
        "up" -> row - 1
        "down" -> row + 1
        else -> row
    }
    if (row !in indices || target !in indices) return this
    val rest = filterIndexed { i, _ -> i != row }
    return if (change == "remove") rest else rest.take(target) + this[row] + rest.drop(target)
}

/** The form for an existing recipe. Amounts are the base amounts, ready to be typed over. */
fun draftOf(recipe: Recipe, language: Language): RecipeDraft = RecipeDraft(
    title = recipe.title,
    description = recipe.description.orEmpty(),
    servings = "${recipe.servings}",
    prepMinutes = recipe.prepMinutes?.toString().orEmpty(),
    cookMinutes = recipe.cookMinutes?.toString().orEmpty(),
    notes = recipe.notes.orEmpty(),
    source = recipe.source.orEmpty(),
    tags = recipe.tags,
    ingredients = recipe.ingredients.map { IngredientDraft(formatAmount(it.amount, 1, 1, language), it.unit, it.name, it.note.orEmpty()) },
    steps = recipe.steps,
)

/** The form as sent by the browser. Rows stay in the order of [fields], their numbers only hold them together. */
fun draftOf(fields: List<Pair<String, String>>): RecipeDraft {
    val values = fields.toMap()
    val rows = LinkedHashMap<String, MutableMap<String, String>>()
    val steps = mutableListOf<String>()
    fields.forEach { (name, value) ->
        val (kind, row) = numberedField.matchEntire(name)?.destructured ?: return@forEach
        if (kind == "step") steps += value else rows.getOrPut(row) { mutableMapOf() }[kind] = value
    }
    fun value(name: String) = values[name].orEmpty()
    return RecipeDraft(
        title = value("title"),
        description = value("description"),
        servings = value("servings"),
        prepMinutes = value("prepMinutes"),
        cookMinutes = value("cookMinutes"),
        notes = value("notes"),
        source = value("source"),
        tags = fields.filter { it.first == "tags" }.map { it.second },
        newTags = value("newTags"),
        ingredients = rows.values.map { IngredientDraft(it["amount"].orEmpty(), it["unit"].orEmpty(), it["name"].orEmpty(), it["note"].orEmpty()) },
        steps = steps,
    )
}
