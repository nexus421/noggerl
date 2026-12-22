package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.ResultOf2
import bayern.kickner.noggerl.Services
import bayern.kickner.noggerl.recipe.slugOf
import bayern.kickner.noggerl.recipe.tagsOf
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receiveParameters
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route

/**
 * Recipes from the answer of an LLM, only for editors. Noggerl writes the prompt and reads the answer, everything in
 * between happens in a chat of the user. Nothing is stored before the user has seen it.
 */
fun Route.importRoutes(services: Services) {
    editorGet("/import", services) { call.respondImport(services) }

    editorPost("/import", services) {
        val answer = call.receiveParameters()["answer"].orEmpty()
        val drafts = importedDrafts(answer, services.config.language)
        val draft = drafts.singleOrNull() ?: return@editorPost call.respondImportList(services, answer, entriesOf(drafts, services))
        val errors = (draft.toRecipe(services.config.language, services.texts) as? ResultOf2.Failure)?.value.orEmpty()
        call.respondForm(services, editing = null, draft, errors)
    }

    editorPost("/import/save", services) {
        val sent = call.receiveParameters()
        val answer = sent["answer"].orEmpty()
        val entries = entriesOf(importedDrafts(answer, services.config.language), services)
        val rows = sent.getAll("recipe").orEmpty()
        val chosen = entries.filterIndexed { i, _ -> "$i" in rows }.mapNotNull { it.recipe.getOrNull() }
        if (chosen.isEmpty()) return@editorPost call.respondImportList(services, answer, entries, listOf(services.texts.importNothingChosen))
        chosen.forEach { services.recipes.create(it, photo = null) }
        call.respondRedirect("/")
    }
}

/** Checks every draft. A title counts as taken when it leads to the same id as a recipe that exists or comes earlier in the list. */
private fun entriesOf(drafts: List<RecipeDraft>, services: Services): List<ImportEntry> {
    val taken = services.recipes.all().map { slugOf(it.recipe.title) }.toMutableSet()
    return drafts.map { ImportEntry(it, it.toRecipe(services.config.language, services.texts), exists = taken.add(slugOf(it.title)).not()) }
}

private suspend fun ApplicationCall.respondImport(services: Services, answer: String = "", errors: List<String> = emptyList()) {
    val prompt = services.texts.importPrompt(tagsOf(services.recipes.all()))
    respondPage(services, "import", services.texts.importRecipes, statusFor(errors)) { importPage(prompt, answer, errors, services.texts) }
}

/** The list to choose from. Without a recipe the [answer] goes back into its field. */
private suspend fun ApplicationCall.respondImportList(services: Services, answer: String, entries: List<ImportEntry>, errors: List<String> = emptyList()) {
    if (entries.isEmpty()) return respondImport(services, answer, listOf(services.texts.importUnreadable))
    respondPage(services, "import", services.texts.importConfirm, statusFor(errors)) { importList(answer, entries, errors, services.texts) }
}

private fun statusFor(errors: List<String>) = if (errors.isEmpty()) HttpStatusCode.OK else HttpStatusCode.UnprocessableEntity
