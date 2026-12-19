package bayern.kickner.noggerl.auth

import bayern.kickner.klogger.infoLog
import bayern.kickner.noggerl.ResultOf2
import bayern.kickner.noggerl.config.OidcConfig
import bayern.kickner.noggerl.config.isLoopback
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Semaphore
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/** Name of the claim with the groups. */
private const val GROUPS_CLAIM = "groups"

private val controlCharacters = "\\p{Cc}+".toRegex()

/**
 * Result of [OidcClient.startLogin].
 *
 * @property cookie Value of the short-lived login cookie.
 * @property redirectUrl The provider's authorization URL to send the browser to.
 */
data class LoginStart(val cookie: String, val redirectUrl: String)

/**
 * Result of [OidcClient.finishLogin].
 *
 * @property returnPath The page that led to the sign-in, see [safeReturnPath].
 */
data class SignedIn(val user: User, val returnPath: String)

/** Why a sign-in failed. The user only sees a general message, the detail goes to the log. */
sealed interface LoginError {
    /** The provider cannot answer right now. Trying again later can help. @property reason For the log. */
    data class ProviderUnavailable(val reason: String) : LoginError

    /** The provider's answer does not fit the `oidc` settings, somebody has to change them. @property reason For the log. */
    data class ProviderMisconfigured(val reason: String) : LoginError

    /** Callback without a valid login cookie: expired, missing, tampered with, or from before a restart. */
    data object UnknownAttempt : LoginError

    /** The `state` parameter does not match: a forged or mixed-up callback. */
    data object StateMismatch : LoginError

    /** The provider does not let the user in, for example because of a missing group. @property description For the log. */
    data class Denied(val description: String) : LoginError

    /** The provider refused the code or the access token. @property reason For the log. */
    data class Rejected(val reason: String) : LoginError
}

/**
 * OpenID Connect authorization code flow with PKCE (`S256`) against any provider with a discovery document, without an
 * OIDC library.
 *
 * The user comes from the UserInfo endpoint. It is asked directly over TLS, so there is no ID token to validate. All
 * calls are blocking and must run off the request thread.
 *
 * @property redirectUri `publicUrl` plus `/auth/callback`, registered as redirect URI in the provider.
 * @property clock Unix milliseconds, injectable for tests.
 */
class OidcClient(
    private val config: OidcConfig,
    private val redirectUri: String,
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT.toJavaDuration()).build(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Signs login cookies. New on every start, so a restart only invalidates sign-ins in progress. */
    private val signer = CookieSigner(ByteArray(32).also(SecureRandom()::nextBytes))

    @Volatile
    private var metadata: Metadata? = null

    /** Anybody can trigger calls to the provider. With a slow one they must not use up all IO threads. */
    private val providerCalls = Semaphore(MAX_CONCURRENT_PROVIDER_CALLS)

    @Serializable
    private data class Metadata(
        val issuer: String,
        @SerialName("authorization_endpoint") val authorizationEndpoint: String,
        @SerialName("token_endpoint") val tokenEndpoint: String,
        @SerialName("userinfo_endpoint") val userInfoEndpoint: String,
    )

    /** A sign-in between the redirect and the callback. Lives in the login cookie, the server keeps no state. */
    @Serializable
    private data class Attempt(val state: String, val codeVerifier: String, val createdAt: Long, val returnPath: String)

    @Serializable
    private data class TokenResponse(@SerialName("access_token") val accessToken: String? = null, val error: String? = null)

    /** Creates a login attempt that ends at [returnPath], and the provider URL to send the browser to. */
    fun startLogin(returnPath: String): ResultOf2<LoginStart, LoginError> {
        val provider = when (val result = provider()) {
            is ResultOf2.Success -> result.value
            is ResultOf2.Failure -> return result
        }
        val attempt = Attempt(randomToken(), randomToken(), clock(), returnPath)
        val query = formEncode(
            mapOf(
                "response_type" to "code",
                "client_id" to config.clientId,
                "redirect_uri" to redirectUri,
                "scope" to "openid profile groups",
                "state" to attempt.state,
                "code_challenge" to pkceChallenge(attempt.codeVerifier),
                "code_challenge_method" to "S256",
            )
        )
        val separator = if ('?' in provider.authorizationEndpoint) "&" else "?"
        return ResultOf2.Success(LoginStart(signer.sign(Json.encodeToString<Attempt>(attempt)), provider.authorizationEndpoint + separator + query))
    }

    /**
     * Completes the sign-in from the query parameters of the callback.
     *
     * @param cookie Value of the login cookie, `null` if the browser did not send it.
     */
    fun finishLogin(cookie: String?, state: String?, code: String?, error: String?, errorDescription: String?): ResultOf2<SignedIn, LoginError> {
        val attempt = signer.verify(cookie)?.let { runCatching { Json.decodeFromString<Attempt>(it) }.getOrNull() }
        if (attempt == null || clock() - attempt.createdAt > ATTEMPT_LIFETIME.inWholeMilliseconds) return ResultOf2.Failure(LoginError.UnknownAttempt)
        if (state != attempt.state) return ResultOf2.Failure(LoginError.StateMismatch)
        if (error != null) return ResultOf2.Failure(LoginError.Denied(forLog(errorDescription ?: error)))
        if (code.isNullOrBlank()) return ResultOf2.Failure(LoginError.Rejected("Callback without code"))

        val provider = when (val result = provider()) {
            is ResultOf2.Success -> result.value
            is ResultOf2.Failure -> return result
        }
        val accessToken = when (val result = exchangeCode(provider, code, attempt.codeVerifier)) {
            is ResultOf2.Success -> result.value
            is ResultOf2.Failure -> return result
        }
        return when (val result = userInfo(provider, accessToken)) {
            is ResultOf2.Success -> ResultOf2.Success(SignedIn(result.value, attempt.returnPath))
            is ResultOf2.Failure -> result
        }
    }

    /** The discovery document, fetched once and kept after the first success. */
    private fun provider(): ResultOf2<Metadata, LoginError> {
        metadata?.let { return ResultOf2.Success(it) }
        val url = "${config.issuer.removeSuffix("/")}/.well-known/openid-configuration"
        val response = when (val result = send(HttpRequest.newBuilder(URI(url)).GET())) {
            is ResultOf2.Success -> result.value
            is ResultOf2.Failure -> return result
        }
        if (response.statusCode() != 200) return ResultOf2.Failure(LoginError.ProviderMisconfigured("Discovery returned HTTP ${response.statusCode()}"))
        val parsed = runCatching { json.decodeFromString<Metadata>(response.body()) }
            .getOrElse { return ResultOf2.Failure(LoginError.ProviderMisconfigured("Discovery document is unreadable: ${it.message?.lineSequence()?.first()}")) }
        val problem = when {
            parsed.issuer != config.issuer -> "Discovery issuer \"${parsed.issuer}\" differs from the configured issuer"
            listOf(parsed.authorizationEndpoint, parsed.tokenEndpoint, parsed.userInfoEndpoint).all(::isSecure).not() -> "Every endpoint must use https"
            else -> null
        }
        if (problem != null) return ResultOf2.Failure(LoginError.ProviderMisconfigured(problem))
        infoLog { "Loaded the discovery document of ${parsed.issuer}" }
        metadata = parsed
        return ResultOf2.Success(parsed)
    }

    /** Exchanges the code for an access token. A refused client ID or secret is a wrong setting, not a bad code. */
    private fun exchangeCode(provider: Metadata, code: String, codeVerifier: String): ResultOf2<String, LoginError> {
        val form = formEncode(
            mapOf(
                "grant_type" to "authorization_code",
                "code" to code,
                "redirect_uri" to redirectUri,
                "client_id" to config.clientId,
                "code_verifier" to codeVerifier,
            )
        )
        val request = HttpRequest.newBuilder(URI(provider.tokenEndpoint))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Authorization", basicAuthorization(config.clientId, config.clientSecret))
            .POST(HttpRequest.BodyPublishers.ofString(form))
        val response = when (val result = send(request)) {
            is ResultOf2.Success -> result.value
            is ResultOf2.Failure -> return result
        }
        val body = runCatching { json.decodeFromString<TokenResponse>(response.body()) }.getOrNull()
        if (response.statusCode() == 200 && body?.accessToken != null) return ResultOf2.Success(body.accessToken)
        val reason = "Token endpoint returned HTTP ${response.statusCode()} ${forLog(body?.error.orEmpty())}".trim()
        val refusedClient = response.statusCode() == 401 || body?.error in setOf("invalid_client", "unauthorized_client")
        return ResultOf2.Failure(if (refusedClient) LoginError.ProviderMisconfigured(reason) else LoginError.Rejected(reason))
    }

    private fun userInfo(provider: Metadata, accessToken: String): ResultOf2<User, LoginError> {
        val request = HttpRequest.newBuilder(URI(provider.userInfoEndpoint)).header("Authorization", "Bearer $accessToken").GET()
        val response = when (val result = send(request)) {
            is ResultOf2.Success -> result.value
            is ResultOf2.Failure -> return result
        }
        if (response.statusCode() != 200) return ResultOf2.Failure(LoginError.Rejected("UserInfo returned HTTP ${response.statusCode()}"))
        val claims = runCatching { json.decodeFromString<JsonObject>(response.body()) }.getOrNull()
        val sub = claims?.text("sub") ?: return ResultOf2.Failure(LoginError.Rejected("UserInfo contains no sub"))
        val groups = (claims[GROUPS_CLAIM] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        return ResultOf2.Success(User(sub, claims.text("name") ?: claims.text("preferred_username") ?: sub, groups))
    }

    /** Sends [request]. No connection, no free slot, HTTP 429 and 5xx all mean "try again later". */
    private fun send(request: HttpRequest.Builder): ResultOf2<HttpResponse<String>, LoginError> {
        if (providerCalls.tryAcquire().not()) return ResultOf2.Failure(LoginError.ProviderUnavailable("Too many concurrent requests to the provider"))
        val response = try {
            runCatching { http.send(request.timeout(TIMEOUT.toJavaDuration()).header("Accept", "application/json").build(), HttpResponse.BodyHandlers.ofString()) }
        } finally {
            providerCalls.release()
        }.getOrElse { return ResultOf2.Failure(LoginError.ProviderUnavailable(it.message ?: it.toString())) }
        val status = response.statusCode()
        if (status >= 500 || status == 429) return ResultOf2.Failure(LoginError.ProviderUnavailable("Provider returned HTTP $status"))
        return ResultOf2.Success(response)
    }

    private fun isSecure(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme == "https" || (uri.scheme == "http" && isLoopback(uri.host.orEmpty()))
    }

    private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.ifBlank { null }

    companion object {
        /** How long a sign-in may take between redirect and callback. */
        val ATTEMPT_LIFETIME = 10.minutes

        private val TIMEOUT = 10.seconds

        private const val MAX_CONCURRENT_PROVIDER_CALLS = 4
    }
}

/** PKCE `S256` challenge: Base64url of the SHA-256 of the verifier (RFC 7636). */
internal fun pkceChallenge(verifier: String): String =
    MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)).toBase64Url()

/** Text from outside, on one line and short enough for the log. */
private fun forLog(text: String): String = text.replace(controlCharacters, " ").take(200)

private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

private fun formEncode(parameters: Map<String, String>): String = parameters.entries.joinToString("&") { (name, value) -> "${encode(name)}=${encode(value)}" }

/** HTTP Basic credentials, both parts form-encoded first as RFC 6749 section 2.3.1 requires. */
private fun basicAuthorization(user: String, password: String): String =
    "Basic " + Base64.getEncoder().encodeToString("${encode(user)}:${encode(password)}".toByteArray())
