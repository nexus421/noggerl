package bayern.kickner.noggerl.web

import bayern.kickner.klogger.KLogger
import bayern.kickner.klogger.staticLog
import bayern.kickner.noggerl.Services
import bayern.kickner.noggerl.auth.User
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.hooks.ResponseBodyReadyForSend
import io.ktor.server.application.install
import io.ktor.server.plugins.PayloadTooLargeException
import io.ktor.server.request.header
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.uri
import io.ktor.server.response.header
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingHandler
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.util.AttributeKey
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val TAG = "Web"

/** Only own scripts, styles and images. `blob:` is the preview of a photo that was just chosen. */
private const val CONTENT_SECURITY_POLICY = "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data: blob:; " +
    "frame-ancestors 'none'; form-action 'self'; base-uri 'none'"

private val publicPaths = setOf("/healthz", "/signed-out", "/auth/login", "/auth/callback", "/auth/logout")

private val readingMethods = setOf(HttpMethod.Get, HttpMethod.Head)

/**
 * Name of the session cookie. The `__Host-` prefix makes the browser insist on `Secure`, `Path=/` and no `Domain`, so
 * no subdomain can set or overwrite it.
 */
const val SESSION_COOKIE: String = "__Host-noggerl_session"

private val UserKey = AttributeKey<User>("noggerl.user")

/** Who is signed in. Only valid behind the guard, see [installGuard]. */
val ApplicationCall.user: User get() = attributes[UserKey]

/** The user when there is one, for pages that are public as well. */
val ApplicationCall.userOrNull: User? get() = attributes.getOrNull(UserKey)

/** Raw value of the cookie [name]. */
fun ApplicationCall.cookie(name: String): String? = request.cookies.rawCookies[name]

/**
 * Sets a cookie. Written as raw header: Ktor refuses `Secure` cookies on plain HTTP, but behind the reverse proxy every
 * request is plain HTTP while the browser sees HTTPS. `Lax`, because the way back from the provider is a navigation
 * from another site.
 */
fun ApplicationCall.setCookie(name: String, value: String, maxAgeSeconds: Long) =
    response.headers.append(HttpHeaders.SetCookie, "$name=$value; Path=/; Max-Age=$maxAgeSeconds; Secure; HttpOnly; SameSite=Lax")

/** Removes a cookie from the browser. */
fun ApplicationCall.clearCookie(name: String) = setCookie(name, "", 0)

/**
 * Security headers on every answer. Pages are never cached, static files for an hour and only when they were found. A
 * route that sets `Cache-Control` itself keeps it.
 */
private val SecurityHeaders = createApplicationPlugin("SecurityHeaders") {
    onCall { call ->
        call.response.header("Content-Security-Policy", CONTENT_SECURITY_POLICY)
        call.response.header("X-Content-Type-Options", "nosniff")
        call.response.header("X-Frame-Options", "DENY")
        // Not no-referrer: with it browsers send "Origin: null" on form posts and the origin check would reject them
        call.response.header("Referrer-Policy", "same-origin")
    }
    on(ResponseBodyReadyForSend) { call, content ->
        if (call.response.headers[HttpHeaders.CacheControl] != null) return@on
        val status = content.status ?: call.response.status() ?: HttpStatusCode.OK
        val static = call.request.path().startsWith(STATIC_PATH) && status.isSuccess()
        call.response.header(HttpHeaders.CacheControl, if (static) "public, max-age=3600" else "no-store")
    }
}

/** Wraps a route so that readers get the "forbidden" page instead. Hiding buttons is only cosmetic, this is the check. */
private fun RoutingHandler.forEditors(services: Services): RoutingHandler = {
    if (services.canEdit(call.user)) this@forEditors() else call.respondMessage(services, HttpStatusCode.Forbidden, services.texts.forbidden)
}

/** A `GET` route only editors may use. */
fun Route.editorGet(path: String, services: Services, handler: RoutingHandler): Route = get(path, handler.forEditors(services))

/** A `POST` route only editors may use. */
fun Route.editorPost(path: String, services: Services, handler: RoutingHandler): Route = post(path, handler.forEditors(services))

/**
 * Checks every request before routing: changes must come from an own page (`Origin`, the CSRF protection), everything
 * that is not public needs a session, and an error in a route becomes a page without details.
 */
fun Application.installGuard(services: Services) {
    install(SecurityHeaders)
    intercept(ApplicationCallPipeline.Plugins) {
        val reading = call.request.httpMethod in readingMethods
        if (reading.not() && call.request.header(HttpHeaders.Origin) != services.config.publicUrl) {
            call.respondMessage(services, HttpStatusCode.Forbidden, services.texts.forbidden)
            return@intercept finish()
        }
        val user = services.sessions.decode(call.cookie(SESSION_COOKIE))
        user?.let { call.attributes.put(UserKey, it) }
        val path = call.request.path()
        val public = path in publicPaths || path.startsWith(STATIC_PATH)
        if (user == null && public.not()) {
            if (reading) call.respondRedirect("/auth/login?return=${call.request.uri.encodeURLParameter()}")
            else call.respondMessage(services, HttpStatusCode.Unauthorized, services.texts.sessionExpired, signInButton = true)
            return@intercept finish()
        }
        runCatching { proceed() }.onFailure { error ->
            currentCoroutineContext().ensureActive()
            if (error is PayloadTooLargeException) return@onFailure call.respondMessage(services, HttpStatusCode.PayloadTooLarge, services.texts.tooLarge)
            staticLog(KLogger.Level.ERROR, TAG) { "${call.request.httpMethod.value} $path failed: ${error.stackTraceToString()}" }
            call.respondMessage(services, HttpStatusCode.InternalServerError, services.texts.unexpected)
        }
    }
}
