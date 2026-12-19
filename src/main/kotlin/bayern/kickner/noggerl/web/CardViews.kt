package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.Services
import bayern.kickner.noggerl.i18n.Texts
import bayern.kickner.noggerl.recipe.PhotoFile
import bayern.kickner.noggerl.recipe.Recipe
import bayern.kickner.noggerl.recipe.StoredRecipe
import bayern.kickner.noggerl.recipe.searchTextOf
import bayern.kickner.noggerl.recipe.suitOf
import bayern.kickner.noggerl.recipe.tagsOf
import kotlinx.html.ButtonType
import kotlinx.html.FlowContent
import kotlinx.html.FlowOrPhrasingContent
import kotlinx.html.FormMethod
import kotlinx.html.InputType
import kotlinx.html.MAIN
import kotlinx.html.a
import kotlinx.html.article
import kotlinx.html.button
import kotlinx.html.div
import kotlinx.html.form
import kotlinx.html.h1
import kotlinx.html.h2
import kotlinx.html.img
import kotlinx.html.input
import kotlinx.html.nav
import kotlinx.html.p
import kotlinx.html.section
import kotlinx.html.small
import kotlinx.html.span
import kotlinx.html.strong
import io.ktor.http.encodeURLParameter

/**
 * What the list shows.
 *
 * @property all Every recipe, for the filter and to tell "none yet" from "none found".
 * @property cards What the tag or the trumps filter leaves.
 * @property matches Ids of the [cards] that match [query]. The others are there but hidden, so the script can go on
 * filtering while somebody types.
 * @property hand Cards dealt for this visit, empty while a filter is active.
 */
class ListState(
    val all: List<StoredRecipe>,
    val cards: List<StoredRecipe>,
    val matches: Set<String>,
    val hand: List<StoredRecipe>,
    val favorites: Set<String>,
    val query: String,
    val tag: String?,
    val onlyTrumps: Boolean,
)

/** Photo of a recipe, or a drawn card face when it has none. */
fun FlowOrPhrasingContent.photo(stored: StoredRecipe, file: PhotoFile) = span("photo") {
    if (stored.hasPhoto) img(alt = "", src = "/img/${stored.id}/${file.fileName}?v=${stored.recipe.updatedAt}")
    else span("no-photo") { symbol(suitOf(stored.id).symbol) }
}

/** The suit in the corner of a card. */
fun FlowOrPhrasingContent.corner(stored: StoredRecipe) = span("corner") {
    attributes["aria-hidden"] = "true"
    symbol(suitOf(stored.id).symbol)
}

/** The face of a card, a link to the recipe. Only the sheet inside moves, so the link never slips away below the mouse. */
private fun FlowContent.cardFace(stored: StoredRecipe, texts: Texts) = a("/r/${stored.id}", classes = "face") {
    span("sheet") {
        photo(stored, PhotoFile.THUMBNAIL)
        corner(stored)
        span("label") {
            strong { +stored.recipe.title }
            small { +facts(stored.recipe, texts) }
        }
    }
}

private fun facts(recipe: Recipe, texts: Texts): String =
    listOfNotNull(recipe.totalMinutes?.let(texts::minutes), "${recipe.servings} ${texts.servings}").joinToString(" · ")

/** Adds the recipe to the own favourites or removes it, then returns to [back]. */
fun FlowContent.trumpButton(id: String, isTrump: Boolean, back: String, texts: Texts, classes: String, showLabel: Boolean) =
    postButton("/r/$id/favorite", if (isTrump) texts.removeTrump else texts.addTrump, classes, Icon.HEART, mapOf("back" to back), showLabel)

private fun cardClasses(isTrump: Boolean) = if (isTrump) "card trump" else "card"

/** The start page: hand, search, filter and every recipe as card. */
fun MAIN.recipeList(state: ListState, services: Services) {
    val texts = services.texts
    section("intro wrap") {
        h1 { +texts.headline }
        p("tagline") { +texts.tagline }
        form(action = "/", method = FormMethod.get, classes = "search") {
            attributes["role"] = "search"
            icon(Icon.SEARCH)
            input(InputType.search, name = "q") {
                value = state.query
                placeholder = texts.searchHint
                attributes["aria-label"] = texts.searchHint
                attributes["autocomplete"] = "off"
            }
            state.tag?.let { input(InputType.hidden, name = "tag") { value = it } }
            if (state.onlyTrumps) input(InputType.hidden, name = "trumps") { value = "1" }
            button(type = ButtonType.submit, classes = "btn") { +texts.search }
        }
    }
    if (state.hand.isNotEmpty()) section {
        attributes["class"] = "hand"
        attributes["aria-label"] = texts.hand
        state.hand.forEach { stored -> div(cardClasses(stored.id in state.favorites)) { cardFace(stored, texts) } }
    }
    section("all wrap") {
        h2("hidden") { +texts.allRecipes }
        if (state.all.isEmpty()) p("empty") { +texts.noRecipesYet }
        else filterLinks(state, texts)
        div {
            attributes["class"] = "grid"
            state.cards.forEach { recipeCard(it, it.id in state.favorites, matches = it.id in state.matches, texts) }
        }
        if (state.all.isNotEmpty()) p("empty") {
            if (state.matches.isNotEmpty()) attributes["hidden"] = "hidden"
            +texts.nothingFound
        }
    }
}

private fun FlowContent.filterLinks(state: ListState, texts: Texts) = nav("chips") {
    fun chip(label: String, target: String, active: Boolean) = a(target, classes = "chip") {
        if (active) attributes["aria-current"] = "true"
        +label
    }
    chip(texts.allTags, "/", active = state.tag == null && state.onlyTrumps.not())
    chip(texts.trumps, "/?trumps=1", active = state.onlyTrumps)
    tagsOf(state.all).forEach { chip(it, "/?tag=${it.encodeURLParameter()}", active = it.equals(state.tag, ignoreCase = true)) }
}

/** One recipe in the list. `data-search` lets the script filter while typing. */
fun FlowContent.recipeCard(stored: StoredRecipe, isTrump: Boolean, matches: Boolean, texts: Texts) = article(cardClasses(isTrump)) {
    if (matches.not()) attributes["hidden"] = "hidden"
    attributes["data-search"] = searchTextOf(stored.recipe)
    cardFace(stored, texts)
    trumpButton(stored.id, isTrump, "/", texts, "heart", showLabel = false)
}
