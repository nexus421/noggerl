package bayern.kickner.noggerl.web

import bayern.kickner.klogger.KLogger
import bayern.kickner.klogger.staticLog
import bayern.kickner.noggerl.ResultOf2
import bayern.kickner.noggerl.Services
import bayern.kickner.noggerl.auth.LoginError
import bayern.kickner.noggerl.auth.OidcClient
import bayern.kickner.noggerl.auth.SESSION_LIFETIME
import bayern.kickner.noggerl.auth.safeReturnPath
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "Auth"

/** Holds the sign-in between the redirect to the provider and the callback. */
private const val LOGIN_COOKIE = "__Host-noggerl_login"

/** Sign-in through the provider, sign-out and the page after it. */
fun Route.authRoutes(services: Services) {
    get("/auth/login") {
        val returnPath = safeReturnPath(call.request.queryParameters["return"])
        when (val start = withContext(Dispatchers.IO) { services.oidc.startLogin(returnPath) }) {
            is ResultOf2.Success -> {
                call.setCookie(LOGIN_COOKIE, start.value.cookie, OidcClient.ATTEMPT_LIFETIME.inWholeSeconds)
                call.respondRedirect(start.value.redirectUrl)
            }

            is ResultOf2.Failure -> call.respondLoginError(services, start.value)
        }
    }

    get("/auth/callback") {
        val query = call.request.queryParameters
        val loginCookie = call.cookie(LOGIN_COOKIE)
        call.clearCookie(LOGIN_COOKIE)
        val result = withContext(Dispatchers.IO) {
            services.oidc.finishLogin(loginCookie, query["state"], query["code"], query["error"], query["error_description"])
        }
        when (result) {
            is ResultOf2.Success -> {
                call.setCookie(SESSION_COOKIE, services.sessions.encode(result.value.user), SESSION_LIFETIME.inWholeSeconds)
                call.respondRedirect(result.value.returnPath)
            }

            is ResultOf2.Failure -> call.respondLoginError(services, result.value)
        }
    }

    post("/auth/logout") {
        call.clearCookie(SESSION_COOKIE)
        call.respondRedirect("/signed-out")
    }

    // Public and without a redirect: the session at the provider goes on and would sign the user in again at once
    get("/signed-out") { call.respondMessage(services, HttpStatusCode.OK, services.texts.signedOut, signInButton = true) }
}

private suspend fun ApplicationCall.respondLoginError(services: Services, error: LoginError) {
    // A problem with the provider needs somebody to look, a refused user is everyday noise
    val (level, status) = when (error) {
        is LoginError.ProviderUnavailable -> KLogger.Level.ERROR to HttpStatusCode.ServiceUnavailable
        is LoginError.ProviderMisconfigured -> KLogger.Level.ERROR to HttpStatusCode.BadGateway
        is LoginError.Denied -> KLogger.Level.WARN to HttpStatusCode.Forbidden
        is LoginError.Rejected, LoginError.StateMismatch, LoginError.UnknownAttempt -> KLogger.Level.WARN to HttpStatusCode.BadRequest
    }
    staticLog(level, TAG) { "Sign-in failed: $error" }
    val text = if (error is LoginError.Denied) services.texts.noAccess else services.texts.signInFailed
    respondMessage(services, status, text, signInButton = true)
}
