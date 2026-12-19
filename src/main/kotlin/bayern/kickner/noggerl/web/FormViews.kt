package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.i18n.Texts
import bayern.kickner.noggerl.recipe.StoredRecipe
import bayern.kickner.noggerl.recipe.tagsOf
import kotlinx.html.ButtonType
import kotlinx.html.FlowContent
import kotlinx.html.FormEncType
import kotlinx.html.FormMethod
import kotlinx.html.InputType
import kotlinx.html.MAIN
import kotlinx.html.a
import kotlinx.html.button
import kotlinx.html.details
import kotlinx.html.div
import kotlinx.html.form
import kotlinx.html.h1
import kotlinx.html.h2
import kotlinx.html.id
import kotlinx.html.img
import kotlinx.html.input
import kotlinx.html.label
import kotlinx.html.li
import kotlinx.html.ol
import kotlinx.html.section
import kotlinx.html.small
import kotlinx.html.span
import kotlinx.html.strong
import kotlinx.html.summary
import kotlinx.html.textArea
import kotlinx.html.ul

/**
 * The recipe form.
 *
 * @property editing The stored recipe, `null` for a new one.
 * @property errors Messages above the form.
 * @property recipes All recipes, their tags and ingredient names are offered as suggestions.
 */
class FormState(val title: String, val editing: StoredRecipe?, val draft: RecipeDraft, val errors: List<String>, val recipes: List<StoredRecipe>)

/**
 * One form for new and existing recipes. Every control has its own look, the real inputs are hidden inside their
 * labels. Rows are changed by submit buttons, so the form also works without the script.
 */
fun MAIN.recipeForm(state: FormState, texts: Texts) {
    val draft = state.draft
    val target = state.editing?.let { "/r/${it.id}" } ?: "/new"
    form(action = target, encType = FormEncType.multipartFormData, method = FormMethod.post, classes = "wrap editor") {
        attributes["autocomplete"] = "off"
        // Shown by the script when the server cannot be reached or a photo cannot be displayed
        attributes["data-failed"] = texts.errorNotSaved
        attributes["data-unreadable"] = texts.errorPhoto
        // The browser presses the first button on Enter. It must be "save", not the button of the first row
        button(type = ButtonType.submit, name = "action", classes = "hidden") {
            value = "save"
            attributes["tabindex"] = "-1"
            +texts.save
        }
        h1 { +state.title }
        ul("errors") {
            attributes["role"] = "alert"
            if (state.errors.isEmpty()) attributes["hidden"] = "hidden"
            state.errors.forEach { li { +it } }
        }
        section("paper basics") {
            photoField(state.editing, texts)
            div("fields") {
                textField("title", texts.formTitle, draft.title, "large")
                areaField("description", texts.formDescription, draft.description)
                div("numbers") {
                    numberField("servings", texts.servings, draft.servings, unit = null)
                    numberField("prepMinutes", texts.preparation, draft.prepMinutes, unit = "min")
                    numberField("cookMinutes", texts.cooking, draft.cookMinutes, unit = "min")
                }
                tagFields(draft, state.recipes, texts)
            }
        }
        section("paper") {
            id = "ingredients"
            h2 { +texts.ingredients }
            draft.ingredients.forEachIndexed { row, ingredient -> ingredientRow(row, ingredient, texts) }
            rowButton("add-ingredient", texts.addIngredient, Icon.PLUS, "btn dark", showLabel = true)
        }
        section("paper") {
            id = "steps"
            h2 { +texts.steps }
            ol { draft.steps.forEachIndexed { row, step -> li { stepRow(row, step, texts) } } }
            rowButton("add-step", texts.addStep, Icon.PLUS, "btn dark", showLabel = true)
        }
        section("paper fields") {
            areaField("notes", texts.notes, draft.notes)
            textField("source", texts.formSource, draft.source)
        }
        // Read by the script for the suggestions below an ingredient name
        ul {
            id = "names"
            attributes["hidden"] = "hidden"
            state.recipes.flatMap { it.recipe.ingredients }.map { it.name }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }.forEach { li { +it } }
        }
        div("savebar") {
            a(state.editing?.let { "/r/${it.id}" } ?: "/", classes = "btn dark") { +texts.cancel }
            button(type = ButtonType.submit, name = "action", classes = "btn") {
                value = "save"
                +texts.save
            }
        }
    }
}

private fun FlowContent.photoField(editing: StoredRecipe?, texts: Texts) = label("drop") {
    if (editing?.hasPhoto == true) img(alt = "", src = "/img/${editing.id}/cover.jpg?v=${editing.recipe.updatedAt}")
    input(InputType.file, name = "photo", classes = "hidden") { accept = "image/jpeg,image/png,image/webp" }
    span("hint") {
        icon(Icon.CAMERA)
        strong { +texts.photo }
        small { +texts.photoHint }
    }
}

private fun FlowContent.textField(name: String, label: String, value: String, classes: String = "") = label("field $classes".trim()) {
    span { +label }
    input(InputType.text, name = name) { this.value = value }
}

private fun FlowContent.areaField(name: String, label: String, value: String) = label("field") {
    span { +label }
    textArea(rows = "2") {
        this.name = name
        +value
    }
}

private fun FlowContent.numberField(name: String, label: String, value: String, unit: String?) = label("field number") {
    span { +label }
    input(InputType.text, name = name) {
        this.value = value
        attributes["inputmode"] = "numeric"
    }
    unit?.let { small { +it } }
}

private fun FlowContent.tagFields(draft: RecipeDraft, recipes: List<StoredRecipe>, texts: Texts) {
    val known = (tagsOf(recipes) + draft.tags).distinctBy { it.lowercase() }
    if (known.isNotEmpty()) div("field") {
        span { +texts.formTags }
        div("chips") {
            known.forEach { tag ->
                label("chip") {
                    input(InputType.checkBox, name = "tags", classes = "hidden") {
                        value = tag
                        checked = draft.tags.any { it.equals(tag, ignoreCase = true) }
                    }
                    span { +tag }
                }
            }
        }
    }
    textField("newTags", if (known.isEmpty()) "${texts.formTags}: ${texts.formNewTags}" else texts.formNewTags, draft.newTags)
}

private fun FlowContent.ingredientRow(row: Int, ingredient: IngredientDraft, texts: Texts) = div("row") {
    val chosen = ingredient.unit.ifBlank { texts.units.first() }
    rowInput("amount-$row", ingredient.amount, texts.formAmount, numeric = true)
    details("unit") {
        summary {
            attributes["aria-label"] = texts.formUnit
            span { +chosen }
            icon(Icon.DOWN)
        }
        div("options") {
            (texts.units + chosen).distinct().forEach { unit ->
                label {
                    input(InputType.radio, name = "unit-$row", classes = "hidden") {
                        value = unit
                        checked = unit == chosen
                    }
                    span { +unit }
                }
            }
        }
    }
    div("name") {
        rowInput("name-$row", ingredient.name, texts.formIngredient)
        div("suggestions") {}
    }
    div("note") { rowInput("note-$row", ingredient.note, texts.formNote) }
    rowButtons("ingredient", row, texts)
}

private fun FlowContent.rowInput(name: String, value: String, label: String, numeric: Boolean = false) = input(InputType.text, name = name) {
    this.value = value
    placeholder = label
    attributes["aria-label"] = label
    if (numeric) attributes["inputmode"] = "decimal"
}

private fun FlowContent.stepRow(row: Int, step: String, texts: Texts) = div("step") {
    textArea(rows = "3") {
        name = "step-$row"
        placeholder = texts.formStep
        attributes["aria-label"] = "${texts.steps} ${row + 1}"
        +step
    }
    rowButtons("step", row, texts)
}

private fun FlowContent.rowButtons(kind: String, row: Int, texts: Texts) = div("tools") {
    rowButton("up-$kind-$row", texts.moveUp, Icon.UP, "tool")
    rowButton("down-$kind-$row", texts.moveDown, Icon.DOWN, "tool")
    rowButton("remove-$kind-$row", texts.remove, Icon.CLOSE, "tool")
}

private fun FlowContent.rowButton(action: String, label: String, icon: Icon, classes: String, showLabel: Boolean = false) =
    button(type = ButtonType.submit, name = "action", classes = classes) {
        value = action
        attributes["title"] = label
        icon(icon)
        span(if (showLabel) null else "hidden") { +label }
    }
