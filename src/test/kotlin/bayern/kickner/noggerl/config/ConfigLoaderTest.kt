package bayern.kickner.noggerl.config

import bayern.kickner.noggerl.ResultOf2
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class ConfigLoaderTest {
    private val secret = "ab".repeat(32)

    private fun json(
        publicUrl: String = "https://rezepte.example.com",
        sessionSecret: String = secret,
        extra: String = "",
        issuer: String = "https://auth.example.com",
    ) = """
        {"publicUrl": "$publicUrl", "sessionSecret": "$sessionSecret", $extra
         "oidc": {"issuer": "$issuer", "clientId": "recipes", "clientSecret": "very-secret-client"}}
    """

    private fun success(text: String) = assertIs<ResultOf2.Success<AppConfig>>(parseConfig(text, "test")).value

    private fun failure(text: String) = assertIs<ResultOf2.Failure<String>>(parseConfig(text, "test")).value.also {
        assertFalse("very-secret-client" in it, it)
        assertFalse(secret in it, it)
    }

    @Test
    fun `the versioned example works once the secrets are filled in`() {
        val example = File("config.example.json").readText()
        assertContains(failure(example), "sessionSecret")
        val config = success(example.replace("replace-with-64-hex-chars-from-openssl-rand-hex-32", secret))
        assertEquals(8080, config.port)
        assertEquals(Language.DE, config.language)
        assertEquals(listOf("admin", "vip"), config.editorGroups)
    }

    @Test
    fun `German is the default and English has to be chosen`() {
        assertEquals(Language.DE, success(json()).language)
        assertEquals(Language.EN, success(json(extra = """"language": "en",""")).language)
        failure(json(extra = """"language": "fr","""))
    }

    @Test
    fun `an unknown key is an error`() {
        assertContains(failure(json(extra = """"prot": 80,""")), "prot")
    }

    @Test
    fun `the session secret needs 64 hex characters`() {
        failure(json(sessionSecret = "abcd"))
        failure(json(sessionSecret = "zz".repeat(32)))
    }

    @Test
    fun `publicUrl is a bare https origin`() {
        failure(json(publicUrl = "https://rezepte.example.com/app"))
        failure(json(publicUrl = "https://rezepte.example.com/"))
        failure(json(publicUrl = "http://rezepte.example.com"))
        failure(json(publicUrl = "rezepte.example.com"))
        assertEquals("http://localhost:8080", success(json(publicUrl = "http://localhost:8080")).publicUrl)
    }

    @Test
    fun `every problem is reported at once`() {
        val message = failure(json(publicUrl = "nope", sessionSecret = "short", extra = """"port": 0,"""))
        listOf("publicUrl", "sessionSecret", "port").forEach { assertContains(message, it) }
    }
}
