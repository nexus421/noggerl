package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.ResultOf2
import bayern.kickner.noggerl.Services
import bayern.kickner.noggerl.recipe.Photo
import bayern.kickner.noggerl.recipe.PhotoError
import bayern.kickner.noggerl.recipe.Recipe
import bayern.kickner.noggerl.recipe.StoredRecipe
import bayern.kickner.noggerl.recipe.processPhoto
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.utils.io.toByteArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Limit of a whole request, photo included. */
const val MAX_REQUEST_BYTES: Long = 20L * 1024 * 1024

/** One photo at a time, a decoded one takes a lot of memory. */
private val photoWork = Dispatchers.Default.limitedParallelism(1)

/** What the browser sent: the typed fields, the pressed button and the photo, if one was chosen. */
private class SentForm(val draft: RecipeDraft, val action: String, val photo: ByteArray?)

/** Creating and editing recipes, only for editors. */
fun Route.formRoutes(services: Services) {
    editorGet("/new", services) { call.respondForm(services, null, RecipeDraft()) }

    editorPost("/new", services) {
        call.handleForm(services, null) { recipe, photo -> services.recipes.create(recipe, photo) }
    }

    editorGet("/r/{id}/edit", services) {
        val stored = services.recipes.find(call.parameters["id"].orEmpty()) ?: return@editorGet call.respondNotFound(services)
        call.respondForm(services, stored, draftOf(stored.recipe, services.config.language))
    }

    editorPost("/r/{id}", services) {
        val stored = services.recipes.find(call.parameters["id"].orEmpty()) ?: return@editorPost call.respondNotFound(services)
        call.handleForm(services, stored) { recipe, photo -> services.recipes.update(stored.id, recipe, photo) }
    }
}

/**
 * Stores the sent form with [store] and goes to the recipe. A row button or a mistake answers with the form again,
 * nothing is stored then.
 */
private suspend fun ApplicationCall.handleForm(services: Services, editing: StoredRecipe?, store: suspend (Recipe, Photo?) -> StoredRecipe?) {
    val sent = receiveForm()
    if (sent.action != "save") return respondForm(services, editing, sent.draft.apply(sent.action))

    val recipe = sent.draft.toRecipe(services.config.language, services.texts)
    val photo = sent.photo?.let { withContext(photoWork) { processPhoto(it) } }
    val photoError = (photo as? ResultOf2.Failure)?.value?.let {
        when (it) {
            PhotoError.UNREADABLE -> services.texts.errorPhoto
            PhotoError.TOO_LARGE -> services.texts.errorPhotoSize
        }
    }
    val errors = (recipe as? ResultOf2.Failure)?.value.orEmpty() + listOfNotNull(photoError)
    if (recipe !is ResultOf2.Success || photoError != null) return respondForm(services, editing, sent.draft, errors)

    // Gone when somebody else deleted it in the meantime
    val stored = store(recipe.value, photo?.getOrNull()) ?: return respondNotFound(services)
    response.header(HttpHeaders.Location, "/r/${stored.id}")
    respond(HttpStatusCode.SeeOther)
}

/** Answers with the recipe form, filled with [draft]. [editing] is `null` for a new recipe. */
internal suspend fun ApplicationCall.respondForm(services: Services, editing: StoredRecipe?, draft: RecipeDraft, errors: List<String> = emptyList()) {
    val status = if (errors.isEmpty()) HttpStatusCode.OK else HttpStatusCode.UnprocessableEntity
    val title = if (editing == null) services.texts.newRecipe else services.texts.edit
    respondPage(services, "form", title, status) { recipeForm(FormState(title, editing, draft, errors, services.recipes.all()), services.texts) }
}

private suspend fun ApplicationCall.receiveForm(): SentForm {
    val fields = mutableListOf<Pair<String, String>>()
    var photo: ByteArray? = null
    receiveMultipart(formFieldLimit = MAX_REQUEST_BYTES).forEachPart { part ->
        when (part) {
            is PartData.FormItem -> fields += part.name.orEmpty() to part.value
            // Browsers send an empty file when none was chosen
            is PartData.FileItem -> photo = part.provider().toByteArray().takeIf { it.isNotEmpty() }
            else -> Unit
        }
        part.release()
    }
    val action = fields.lastOrNull { it.first == "action" }?.second ?: "save"
    return SentForm(draftOf(fields), action, photo)
}
