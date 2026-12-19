package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.Services
import bayern.kickner.noggerl.recipe.PhotoFile
import bayern.kickner.noggerl.recipe.StoredRecipe
import bayern.kickner.noggerl.recipe.formatAmount
import kotlinx.html.FlowContent
import kotlinx.html.InputType
import kotlinx.html.MAIN
import kotlinx.html.P
import kotlinx.html.UL
import kotlinx.html.a
import kotlinx.html.aside
import kotlinx.html.b
import kotlinx.html.br
import kotlinx.html.div
import kotlinx.html.h1
import kotlinx.html.h2
import kotlinx.html.input
import kotlinx.html.label
import kotlinx.html.li
import kotlinx.html.ol
import kotlinx.html.output
import kotlinx.html.p
import kotlinx.html.section
import kotlinx.html.small
import kotlinx.html.span
import kotlinx.html.ul
import java.net.URI

/** Servings that can be chosen. */
val SERVINGS_RANGE: IntRange = 1..999

/**
 * The servings from the query. Missing or no whole number means [base], everything else is limited to
 * [SERVINGS_RANGE].
 */
fun servingsOf(parameter: String?, base: Int): Int =
    parameter?.toBigIntegerOrNull()?.toDouble()?.coerceIn(SERVINGS_RANGE.first.toDouble(), SERVINGS_RANGE.last.toDouble())?.toInt() ?: base

/**
 * The page of one recipe.
 *
 * @property servings What the amounts are scaled to.
 */
class RecipeState(val stored: StoredRecipe, val servings: Int, val isTrump: Boolean, val canEdit: Boolean)

/** Photo, ingredients for the chosen servings and steps. */
fun MAIN.recipePage(state: RecipeState, services: Services) {
    val texts = services.texts
    val recipe = state.stored.recipe
    section("hero wrap") {
        div(if (state.isTrump) "card big trump" else "card big") {
            div("face") {
                span("sheet") {
                    photo(state.stored, PhotoFile.COVER)
                    corner(state.stored)
                }
            }
        }
        div("head") {
            h1 { +recipe.title }
            recipe.description?.let { p("description") { lines(it) } }
            ul("facts") {
                recipe.prepMinutes?.let { fact(texts.preparation, texts.minutes(it)) }
                recipe.cookMinutes?.let { fact(texts.cooking, texts.minutes(it)) }
            }
            if (recipe.tags.isNotEmpty()) ul("chips") { recipe.tags.forEach { li("chip") { +it } } }
            actions(state, services)
        }
    }
    div("columns wrap") {
        section("ingredients paper") {
            h2 { +texts.ingredients }
            servings(state, services)
            ul("list") {
                recipe.ingredients.forEach { ingredient ->
                    li {
                        label {
                            input(InputType.checkBox, classes = "hidden") {}
                            span("tick") {}
                            b { +"${formatAmount(ingredient.amount, recipe.servings, state.servings, services.config.language)} ${ingredient.unit}" }
                            span {
                                +ingredient.name
                                ingredient.note?.let { small { +it } }
                            }
                        }
                    }
                }
            }
            label("switch") {
                attributes["hidden"] = "hidden"
                input(InputType.checkBox, classes = "hidden") { attributes["id"] = "wake" }
                span("track") {}
                span { +texts.keepScreenOn }
            }
        }
        section("steps") {
            h2 { +texts.steps }
            ol { recipe.steps.forEach { step -> li("paper") { p { lines(step) } } } }
            p("done") { +texts.done }
            recipe.notes?.let {
                aside("felt") {
                    h2 { +texts.notes }
                    p { lines(it) }
                }
            }
            recipe.source?.let {
                p("source") {
                    +"${texts.source}: "
                    if (isWebAddress(it)) a(it) {
                        attributes["rel"] = "noreferrer"
                        +URI(it).host.removePrefix("www.")
                    } else +it
                }
            }
        }
    }
}

private fun FlowContent.actions(state: RecipeState, services: Services) = div("actions") {
    val id = state.stored.id
    val texts = services.texts
    a("/", classes = "btn dark") {
        icon(Icon.BACK)
        +texts.backToAll
    }
    trumpButton(id, state.isTrump, "/r/$id", texts, "btn dark heart", showLabel = true)
    if (state.canEdit) {
        a("/r/$id/edit", classes = "btn dark") {
            icon(Icon.EDIT)
            +texts.edit
        }
        postButton("/r/$id/delete", texts.toTrash, "btn dark", Icon.TRASH)
    }
}

private fun UL.fact(name: String, value: String) = li {
    icon(Icon.CLOCK)
    b { +value }
    span { +name }
}

/** Two links around the number. The script follows them without loading the whole page. */
private fun FlowContent.servings(state: RecipeState, services: Services) = div("servings") {
    val texts = services.texts
    fun step(target: Int, label: String, icon: Icon) {
        val path = "/r/${state.stored.id}?servings=${target.coerceIn(SERVINGS_RANGE)}"
        a(path, classes = "round") {
            attributes["aria-label"] = label
            icon(icon)
        }
    }
    step(state.servings - 1, texts.fewer, Icon.MINUS)
    div("dial") {
        output { +"${state.servings}" }
        span { +texts.servings }
    }
    step(state.servings + 1, texts.more, Icon.PLUS)
}

/** Text with its line breaks. */
private fun P.lines(text: String) = text.lines().forEachIndexed { i, line ->
    if (i > 0) br {}
    +line
}

/** Only real web addresses become links, never `javascript:` or the like. */
private fun isWebAddress(text: String): Boolean {
    val uri = runCatching { URI(text) }.getOrNull() ?: return false
    return uri.scheme in setOf("http", "https") && uri.host != null
}
