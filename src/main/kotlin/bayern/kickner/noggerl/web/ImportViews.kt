package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.ResultOf2
import bayern.kickner.noggerl.i18n.Texts
import bayern.kickner.noggerl.recipe.Recipe
import kotlinx.html.ButtonType
import kotlinx.html.FlowContent
import kotlinx.html.FormMethod
import kotlinx.html.InputType
import kotlinx.html.LABEL
import kotlinx.html.MAIN
import kotlinx.html.a
import kotlinx.html.button
import kotlinx.html.details
import kotlinx.html.div
import kotlinx.html.form
import kotlinx.html.h1
import kotlinx.html.h2
import kotlinx.html.id
import kotlinx.html.input
import kotlinx.html.label
import kotlinx.html.li
import kotlinx.html.p
import kotlinx.html.section
import kotlinx.html.small
import kotlinx.html.span
import kotlinx.html.strong
import kotlinx.html.summary
import kotlinx.html.textArea
import kotlinx.html.ul

/** Longer texts are better attached in the chat as a file. */
private const val MAX_MATERIAL_LENGTH = 10_000

/**
 * One recipe of an answer with several.
 *
 * @property recipe The checked recipe or its mistakes. Only a recipe without mistakes can be chosen.
 * @property exists There is a recipe with this title, so it is not chosen from the start.
 */
class ImportEntry(val draft: RecipeDraft, val recipe: ResultOf2<Recipe, List<String>>, val exists: Boolean)

/**
 * The way to a recipe from anywhere: a guide, the [prompt] and the field for the [answer]. The script puts the link or
 * text at the end of the prompt and copies it. Without the script the prompt is there to be copied by hand.
 */
fun MAIN.importPage(prompt: String, answer: String, errors: List<String>, texts: Texts) = section("wrap stack") {
    h1 { +texts.importRecipes }
    errorList(errors)
    div("felt") {
        h2 { +texts.steps }
        ul("guide") { texts.importGuide.forEach { li { +it } } }
    }
    div("paper") {
        label("field") {
            span { +texts.importMaterial }
            textArea(rows = "2") {
                id = "material"
                maxLength = "$MAX_MATERIAL_LENGTH"
                placeholder = "https://"
            }
        }
        p("problem") {
            id = "cut"
            attributes["role"] = "alert"
            attributes["hidden"] = "hidden"
            +texts.importCut
        }
        button(type = ButtonType.button, classes = "btn dark") {
            id = "copy"
            attributes["data-done"] = texts.importCopied
            icon(Icon.COPY)
            span { +texts.importCopy }
        }
        details {
            summary {
                span { +texts.importShowPrompt }
                icon(Icon.DOWN)
            }
            textArea(rows = "12") {
                id = "prompt"
                readonly = true
                attributes["aria-label"] = texts.importShowPrompt
                +prompt
            }
        }
    }
    form(action = "/import", method = FormMethod.post, classes = "paper") {
        label("field") {
            span { +texts.importAnswer }
            textArea(rows = "4") {
                name = "answer"
                placeholder = "[ { \"title\": "
                +answer
            }
        }
        button(type = ButtonType.submit, classes = "btn") { +texts.importCheck }
    }
}

/** Several recipes to choose from. The [answer] travels along, the server keeps nothing in between. */
fun MAIN.importList(answer: String, entries: List<ImportEntry>, errors: List<String>, texts: Texts) =
    form(action = "/import/save", method = FormMethod.post, classes = "wrap stack") {
        h1 { +texts.importConfirm }
        errorList(errors)
        input(InputType.hidden, name = "answer") { value = answer }
        ul("paper picks") { entries.forEachIndexed { row, entry -> li { label { pick(row, entry, texts) } } } }
        div("savebar") {
            a("/import", classes = "btn dark") { +texts.cancel }
            button(type = ButtonType.submit, classes = "btn") { +texts.save }
        }
    }

private fun LABEL.pick(row: Int, entry: ImportEntry, texts: Texts) {
    val problems = (entry.recipe as? ResultOf2.Failure)?.value.orEmpty() + listOfNotNull(texts.importExists.takeIf { entry.exists })
    input(InputType.checkBox, name = "recipe", classes = "hidden") {
        value = "$row"
        checked = problems.isEmpty()
        disabled = entry.recipe.isFailure
    }
    span("tick") {}
    span {
        strong { +entry.draft.title.ifBlank { "?" } }
        small { +"${texts.servings}: ${entry.draft.servings.ifBlank { "?" }}, ${texts.ingredients}: ${entry.draft.ingredients.size}" }
        problems.forEach { small("problem") { +it } }
    }
}

/** Messages above a form. Always there, so the script can fill it. */
internal fun FlowContent.errorList(errors: List<String>) = ul("errors") {
    attributes["role"] = "alert"
    if (errors.isEmpty()) attributes["hidden"] = "hidden"
    errors.forEach { li { +it } }
}
