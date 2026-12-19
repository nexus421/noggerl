package bayern.kickner.noggerl.recipe

import java.text.Normalizer
import java.util.Locale

/** Longer ids only make links ugly. */
private const val MAX_SLUG_LENGTH = 60

/** Id of a recipe whose title has no usable letter, such as `???`. */
private const val FALLBACK_SLUG = "recipe"

private val combiningMarks = "\\p{M}+".toRegex()
private val notIdCharacters = "[^a-z0-9]+".toRegex()
private val recipeId = "[a-z0-9]+(-[a-z0-9]+)*".toRegex()

/**
 * Lower case without umlauts and accents: `Grießnoggerl` and `Griessnoggerl` are the same. Used for ids and for the
 * search.
 */
fun plainText(text: String): String {
    val replaced = text.lowercase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
    return Normalizer.normalize(replaced, Normalizer.Form.NFD).replace(combiningMarks, "")
}

/** Turns a title into an id for directory names and links: `Käsespätzle` becomes `kaesespaetzle`. */
fun slugOf(title: String): String =
    plainText(title).replace(notIdCharacters, "-").trim('-').take(MAX_SLUG_LENGTH).trim('-').ifEmpty { FALLBACK_SLUG }

/** The id for a new recipe: the slug of [title], with a number when it is already [taken]. */
fun freeId(title: String, taken: (String) -> Boolean): String {
    val slug = slugOf(title)
    if (taken(slug).not()) return slug
    return generateSequence(2) { it + 1 }.map { "$slug-$it" }.first { taken(it).not() }
}

/** True when [value] looks like an id from [freeId]. Checked before an id from outside becomes part of a path. */
fun isRecipeId(value: String): Boolean = value.matches(recipeId)
