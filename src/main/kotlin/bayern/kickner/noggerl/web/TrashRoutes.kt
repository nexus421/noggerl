package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.Services
import bayern.kickner.noggerl.recipe.TrashedRecipe
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import kotlinx.html.MAIN
import kotlinx.html.article
import kotlinx.html.div
import kotlinx.html.h1
import kotlinx.html.p
import kotlinx.html.section
import kotlinx.html.strong

/** Deleting, restoring and deleting for good, only for editors. One click each, the trash is the safety net. */
fun Route.trashRoutes(services: Services) {
    editorPost("/r/{id}/delete", services) {
        if (services.recipes.trash(call.parameters["id"].orEmpty())) call.respondRedirect("/")
        else call.respondNotFound(services)
    }

    editorGet("/trash", services) {
        call.respondPage(services, "trash", services.texts.trash) { trashPage(services.recipes.trashed(), services) }
    }

    editorPost("/trash/{id}/restore", services) {
        val id = call.parameters["id"].orEmpty()
        if (services.recipes.restore(id)) call.respondRedirect("/r/$id") else call.respondNotFound(services)
    }

    editorPost("/trash/{id}/purge", services) {
        val id = call.parameters["id"].orEmpty()
        if (services.recipes.purge(id).not()) return@editorPost call.respondNotFound(services)
        services.favorites.removeRecipe(id)
        call.respondRedirect("/trash")
    }
}

/** Cards that lie face down: the title is all there is to see. */
private fun MAIN.trashPage(recipes: List<TrashedRecipe>, services: Services) = section("wrap") {
    val texts = services.texts
    h1 { +texts.trash }
    if (recipes.isEmpty()) p("empty") { +texts.trashEmpty }
    div("grid") {
        recipes.forEach { trashed ->
            article("card back") {
                strong { +trashed.title }
                postButton("/trash/${trashed.id}/restore", texts.restore, "btn", Icon.RESTORE)
                postButton("/trash/${trashed.id}/purge", texts.purge, "btn dark", Icon.CLOSE)
            }
        }
    }
}
