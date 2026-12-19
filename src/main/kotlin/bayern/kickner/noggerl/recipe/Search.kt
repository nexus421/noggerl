package bayern.kickner.noggerl.recipe

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

private val combiningMarks = "\\p{M}+".toRegex()
private val whitespace = "\\s+".toRegex()

/** Lower case, accents and umlaut dots removed, `ß` as `ss`. `noggerl.js` does the same with the typed query. */
fun foldForSearch(text: String): String =
    Normalizer.normalize(text.lowercase(Locale.ROOT).replace("ß", "ss"), Normalizer.Form.NFD).replace(combiningMarks, "")

/**
 * Everything the search looks at: title, tags and ingredient names. Contained in both spellings, so `kase` and `kaese`
 * both find `Käse`.
 */
fun searchTextOf(recipe: Recipe): String {
    val text = (listOf(recipe.title) + recipe.tags + recipe.ingredients.map { it.name }).joinToString(" ")
    return foldForSearch(text) + "\n" + plainText(text)
}

/** The recipes in which every word of [query] occurs and which have [tag], ignoring case. */
fun search(recipes: List<StoredRecipe>, query: String, tag: String? = null): List<StoredRecipe> {
    val words = foldForSearch(query).split(whitespace).filter { it.isNotEmpty() }
    return recipes.filter { stored ->
        val tagged = tag == null || stored.recipe.tags.any { it.equals(tag, ignoreCase = true) }
        val text = searchTextOf(stored.recipe)
        tagged && words.all { it in text }
    }
}

/** Every tag in use, sorted. Spellings that only differ in case count as one, the first one wins. */
fun tagsOf(recipes: List<StoredRecipe>): List<String> =
    recipes.flatMap { it.recipe.tags }.distinctBy { it.lowercase() }.sortedWith(Collator.getInstance(Locale.GERMAN))
