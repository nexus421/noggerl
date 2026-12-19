package bayern.kickner.noggerl.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The whole configuration, read once at startup from `config.json`. Unknown keys are errors.
 *
 * @property port HTTP port on `127.0.0.1`. TLS is the reverse proxy's job.
 * @property publicUrl Origin under which browsers reach Noggerl, such as `https://rezepte.example.com`, without path.
 * @property dataDir Folder for recipes, trash and favourites.
 * @property language Language of the whole website.
 * @property sessionSecret 32 random bytes as hex, signs the session cookie.
 * @property oidc The app as registered in the identity provider.
 * @property editorGroups Members of any of these groups may edit, everybody else may only read.
 */
@Serializable
data class AppConfig(
    val port: Int = 8080,
    val publicUrl: String,
    val dataDir: String = "./data",
    val language: Language = Language.DE,
    val sessionSecret: String,
    val oidc: OidcConfig,
    val editorGroups: List<String> = listOf("admin"),
)

/**
 * The app as registered in the identity provider.
 *
 * @property issuer Discovery happens at `<issuer>/.well-known/openid-configuration`.
 */
@Serializable
data class OidcConfig(val issuer: String, val clientId: String, val clientSecret: String)

/** Language of the website. [DE] is German with a Bavarian accent and the default. */
@Serializable
enum class Language {
    /** German with a Bavarian accent. */
    @SerialName("de")
    DE,

    /** English, has to be chosen explicitly. */
    @SerialName("en")
    EN,
}
