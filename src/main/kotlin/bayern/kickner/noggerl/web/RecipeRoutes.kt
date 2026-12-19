package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.Services
import bayern.kickner.noggerl.auth.safeReturnPath
import bayern.kickner.noggerl.recipe.PhotoFile
import bayern.kickner.noggerl.recipe.dealHand
import bayern.kickner.noggerl.recipe.search
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.http.content.LocalPathContent
import io.ktor.server.request.receiveParameters
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

/** Answers with the "not found" page. */
suspend fun ApplicationCall.respondNotFound(services: Services) = respondMessage(services, HttpStatusCode.NotFound, services.texts.notFound)

/** Everything a reader may do: list, recipe, photos and the own favourites. */
fun Route.recipeRoutes(services: Services) {
    get("/") {
        val query = call.request.queryParameters["q"].orEmpty().trim()
        val tag = call.request.queryParameters["tag"]?.trim()?.ifEmpty { null }
        val onlyTrumps = call.request.queryParameters["trumps"] != null
        val favorites = services.favorites.of(call.user.sub)
        val all = services.recipes.all()
        val filteredByLink = search(all, "", tag).filter { onlyTrumps.not() || it.id in favorites }
        val matches = search(filteredByLink, query).map { it.id }.toSet()
        val filtered = query.isNotEmpty() || tag != null || onlyTrumps
        val hand = if (filtered) emptyList() else dealHand(all, favorites, services.random)
        val state = ListState(all, filteredByLink, matches, hand, favorites, query, tag, onlyTrumps)
        call.respondPage(services, "list", services.texts.headline) { recipeList(state, services) }
    }

    get("/r/{id}") {
        val stored = services.recipes.find(call.parameters["id"].orEmpty()) ?: return@get call.respondNotFound(services)
        val servings = servingsOf(call.request.queryParameters["servings"], stored.recipe.servings)
        val state = RecipeState(stored, servings, stored.id in services.favorites.of(call.user.sub), services.canEdit(call.user))
        call.respondPage(services, "recipe", stored.recipe.title) { recipePage(state, services) }
    }

    post("/r/{id}/favorite") {
        val stored = services.recipes.find(call.parameters["id"].orEmpty()) ?: return@post call.respondNotFound(services)
        services.favorites.toggle(call.user.sub, stored.id)
        call.respondRedirect(safeReturnPath(call.receiveParameters()["back"]))
    }

    get("/img/{id}/{file}") {
        val file = PhotoFile.entries.find { it.fileName == call.parameters["file"] }
        val path = file?.let { services.recipes.photo(call.parameters["id"].orEmpty(), it) } ?: return@get call.respondNotFound(services)
        // The address carries the time of the last change, so the photo behind it never changes
        call.response.header(HttpHeaders.CacheControl, "private, max-age=31536000, immutable")
        call.respond(LocalPathContent(path, ContentType.Image.JPEG))
    }
}
