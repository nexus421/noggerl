package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.Services
import bayern.kickner.noggerl.auth.User
import bayern.kickner.noggerl.config.AppConfig
import bayern.kickner.noggerl.config.Language
import bayern.kickner.noggerl.config.OidcConfig
import bayern.kickner.noggerl.recipe.Ingredient
import bayern.kickner.noggerl.recipe.Photo
import bayern.kickner.noggerl.recipe.Recipe
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.parametersOf
import io.ktor.server.application.Application
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.random.Random

internal const val ORIGIN = "http://localhost:8080"
internal val editor = User("u-editor", "Koch", listOf("family", "admin"))
internal val reader = User("u-reader", "Gast", listOf("family"))

internal val noggerlRecipe = Recipe(
    title = "Grießnoggerl",
    servings = 4,
    prepMinutes = 15,
    cookMinutes = 45,
    tags = listOf("Suppe"),
    ingredients = listOf(Ingredient(800.0, "g", "Hartweizengrieß"), Ingredient(1.0, "TL", "Salz", "fein")),
    steps = listOf("Alles <b>gut</b> verrühren.", "Noggerl formen."),
)

/** A running Noggerl with a temporary data directory, and requests as [editor], [reader] or nobody. */
internal class TestNoggerl(val services: Services, val client: HttpClient) {
    suspend fun get(path: String, user: User? = editor): HttpResponse = client.get(path) { user?.let { header(HttpHeaders.Cookie, cookieOf(it)) } }

    suspend fun post(path: String, vararg fields: Pair<String, String>, user: User? = editor, origin: String? = ORIGIN): HttpResponse = client.post(path) {
        user?.let { header(HttpHeaders.Cookie, cookieOf(it)) }
        origin?.let { header(HttpHeaders.Origin, it) }
        setBody(FormDataContent(parametersOf(*fields.map { it.first to listOf(it.second) }.toTypedArray())))
    }

    /** Sends the recipe form, [photo] as file upload. */
    suspend fun submit(path: String, vararg fields: Pair<String, String>, photo: ByteArray? = null, user: User? = editor): HttpResponse = client.post(path) {
        user?.let { header(HttpHeaders.Cookie, cookieOf(it)) }
        header(HttpHeaders.Origin, ORIGIN)
        setBody(
            MultiPartFormDataContent(
                formData {
                    fields.forEach { (name, value) -> append(name, value) }
                    append("photo", photo ?: ByteArray(0), Headers.build { append(HttpHeaders.ContentDisposition, "filename=\"${if (photo == null) "" else "x.jpg"}\"") })
                }
            )
        )
    }

    suspend fun store(recipe: Recipe, photo: Boolean = false): String =
        services.recipes.create(recipe, if (photo) Photo(byteArrayOf(1), byteArrayOf(2)) else null).id

    fun cookieOf(user: User) = "$SESSION_COOKIE=${services.sessions.encode(user)}"
}

@OptIn(ExperimentalPathApi::class)
internal fun testNoggerl(
    language: Language = Language.DE,
    issuer: String = "http://localhost:1",
    clientSecret: String = "secret",
    extra: Application.() -> Unit = {},
    block: suspend TestNoggerl.() -> Unit,
): Unit = testApplication {
    val dataDir = Files.createTempDirectory("noggerl")
    val config = AppConfig(
        publicUrl = ORIGIN,
        dataDir = dataDir.toString(),
        language = language,
        sessionSecret = "ab".repeat(32),
        oidc = OidcConfig(issuer, "noggerl", clientSecret),
    )
    val services = Services(config, clock = { 1_700_000_000_000 }, random = Random(1))
    application {
        noggerl(services)
        extra()
    }
    TestNoggerl(services, createClient { followRedirects = false }).block()
    dataDir.deleteRecursively()
}
