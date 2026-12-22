package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.Services
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.http.content.staticResources
import io.ktor.server.plugins.bodylimit.RequestBodyLimit
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing

/** The Ktor module. Kept apart from the server setup so route tests can host it. */
fun Application.noggerl(services: Services) {
    installGuard(services)
    install(RequestBodyLimit) {
        bodyLimit { MAX_REQUEST_BYTES }
    }
    routing {
        staticResources(STATIC_PATH, "static")
        // For monitoring: 200 when the data directory is readable, no details
        get("/healthz") {
            if (services.healthy()) call.respondText("ok")
            else call.respondText("data directory unavailable", status = HttpStatusCode.ServiceUnavailable)
        }
        authRoutes(services)
        recipeRoutes(services)
        formRoutes(services)
        importRoutes(services)
        trashRoutes(services)
        route("{...}") { handle { call.respondNotFound(services) } }
    }
}
