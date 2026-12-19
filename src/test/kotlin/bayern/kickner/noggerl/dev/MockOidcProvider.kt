package bayern.kickner.noggerl.dev

import bayern.kickner.noggerl.auth.pkceChallenge
import bayern.kickner.noggerl.auth.randomToken
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * A user the mock provider can log in.
 *
 * @property sub Stable subject.
 * @property name Display name, left out of UserInfo when `null`.
 * @property groups Value of the `groups` claim, left out when `null`.
 * @property username Value of `preferred_username`, left out when `null`.
 * @property allowed False for a user the provider sends back with `access_denied`.
 */
data class MockUser(
    val sub: String,
    val name: String?,
    val groups: List<String>? = emptyList(),
    val username: String? = null,
    val allowed: Boolean = true,
)

/**
 * A minimal OpenID Connect provider for tests and local development. Never part of the production JAR, it lives in
 * the test sources.
 *
 * It implements just enough of the protocol to exercise Noggerl's client for real: discovery, an authorization page
 * that lets you pick a user (or logs in [autoLogin] right away), a token endpoint that checks client ID, client
 * secret (HTTP Basic), redirect URI and the PKCE verifier, and UserInfo with the groups of the user.
 *
 * @property clientSecret The secret the token endpoint expects from the client.
 * @property users Users offered on the authorization page.
 * @property autoLogin If set, `/authorize` redirects back immediately as this user, for automated tests.
 */
class MockOidcProvider(
    port: Int = 0,
    private val host: String = "localhost",
    val clientSecret: String = "mock-client-secret",
    val users: List<MockUser> = devUsers,
    var autoLogin: MockUser? = null,
) : AutoCloseable {

    private data class PendingCode(val user: MockUser, val challenge: String, val redirectUri: String, val clientId: String)

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", port), 0)
    private val codes = ConcurrentHashMap<String, PendingCode>()
    private val accessTokens = ConcurrentHashMap<String, MockUser>()

    /** Query of the latest authorization request. */
    @Volatile
    var lastAuthorization: Map<String, String> = emptyMap()
        private set

    /** Makes UserInfo refuse every access token. */
    @Volatile
    var rejectUserInfo: Boolean = false

    /** Issuer URL, e.g. `http://localhost:18081`. */
    val issuer: String get() = "http://$host:${server.address.port}"

    init {
        server.createContext("/.well-known/openid-configuration") { ex ->
            val doc = buildJsonObject {
                put("issuer", issuer)
                put("authorization_endpoint", "$issuer/authorize")
                put("token_endpoint", "$issuer/token")
                put("userinfo_endpoint", "$issuer/userinfo")
            }
            respond(ex, 200, "application/json", doc.toString())
        }
        server.createContext("/authorize") { ex -> authorize(ex) }
        server.createContext("/token") { ex -> token(ex) }
        server.createContext("/userinfo") { ex -> userInfo(ex) }
        server.start()
    }

    private fun authorize(ex: HttpExchange) {
        val q = parse(ex.requestURI.rawQuery.orEmpty())
        lastAuthorization = q
        val redirectUri = q["redirect_uri"].orEmpty()
        val chosen = autoLogin ?: q["login_as"]?.let { sub -> users.firstOrNull { it.sub == sub } }
        if (chosen == null) {
            val links = users.joinToString("") { u ->
                "<li><a href=\"/authorize?${ex.requestURI.rawQuery}&login_as=${enc(u.sub)}\">${u.name ?: u.sub}: ${u.groups.orEmpty().joinToString().ifEmpty { "no group" }}${if (u.allowed) "" else ", not allowed"}</a></li>"
            }
            respond(ex, 200, "text/html", "<!doctype html><title>Mock OIDC</title><h1>Mock OIDC provider</h1><ul>$links</ul>")
            return
        }
        if (chosen.allowed.not()) return redirect(ex, "$redirectUri?error=access_denied&error_description=${enc("Not in an allowed group")}&state=${enc(q["state"].orEmpty())}")
        val code = randomToken()
        codes[code] = PendingCode(chosen, q["code_challenge"].orEmpty(), redirectUri, q["client_id"].orEmpty())
        redirect(ex, "$redirectUri?code=${enc(code)}&state=${enc(q["state"].orEmpty())}")
    }

    private fun redirect(ex: HttpExchange, target: String) {
        ex.responseHeaders.add("Location", target)
        ex.sendResponseHeaders(302, -1)
        ex.close()
    }

    private fun token(ex: HttpExchange) {
        val form = parse(ex.requestBody.readBytes().decodeToString())
        // A client the provider does not accept is invalid_client with HTTP 401 (RFC 6749 section 5.2), as with real
        // providers, before the code is looked at.
        if (basicCredentials(ex) != (form["client_id"] to clientSecret)) return respond(ex, 401, "application/json", """{"error":"invalid_client"}""")
        val pending = codes.remove(form["code"].orEmpty())
        val valid = pending != null && pending.clientId == form["client_id"] && pending.redirectUri == form["redirect_uri"] &&
            pkceChallenge(form["code_verifier"].orEmpty()) == pending.challenge
        if (valid.not()) return respond(ex, 400, "application/json", """{"error":"invalid_grant"}""")

        val accessToken = randomToken().also { accessTokens[it] = pending.user }
        respond(ex, 200, "application/json", """{"access_token":"$accessToken","token_type":"Bearer"}""")
    }

    private fun userInfo(ex: HttpExchange) {
        val user = accessTokens[ex.requestHeaders.getFirst("Authorization").orEmpty().removePrefix("Bearer ")]
        if (user == null || rejectUserInfo) return respond(ex, 401, "application/json", """{"error":"invalid_token"}""")
        val claims = buildJsonObject {
            put("sub", user.sub)
            user.name?.let { put("name", it) }
            user.username?.let { put("preferred_username", it) }
            user.groups?.let { groups -> putJsonArray("groups") { groups.forEach { add(it) } } }
        }
        respond(ex, 200, "application/json", claims.toString())
    }

    override fun close() = server.stop(0)

    private fun respond(ex: HttpExchange, status: Int, type: String, body: String) {
        val bytes = body.toByteArray()
        ex.responseHeaders.add("Content-Type", "$type; charset=utf-8")
        ex.sendResponseHeaders(status, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun parse(query: String): Map<String, String> = query.split('&').filter { it.contains('=') }.associate {
        val (k, v) = it.split('=', limit = 2)
        URLDecoder.decode(k, Charsets.UTF_8) to URLDecoder.decode(v, Charsets.UTF_8)
    }

    private fun enc(v: String) = URLEncoder.encode(v, Charsets.UTF_8)

    /** Client ID and secret from `Authorization: Basic`, form-urlencoded inside as RFC 6749 section 2.3.1 requires. */
    private fun basicCredentials(ex: HttpExchange): Pair<String, String>? = runCatching {
        val header = ex.requestHeaders.getFirst("Authorization").orEmpty()
        val (id, secret) = Base64.getDecoder().decode(header.removePrefix("Basic ")).decodeToString().split(':', limit = 2)
        URLDecoder.decode(id, Charsets.UTF_8) to URLDecoder.decode(secret, Charsets.UTF_8)
    }.getOrNull()
}

/** Users of the development server: one who may edit, one who may only read and one who may not even sign in. */
val devUsers: List<MockUser> = listOf(
    MockUser("dev-editor", "Test-Koch", listOf("family", "admin")),
    MockUser("dev-reader", "Test-Gast", listOf("family")),
    MockUser("dev-stranger", "Test-Fremder", emptyList(), allowed = false),
)
