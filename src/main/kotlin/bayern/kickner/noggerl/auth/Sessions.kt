package bayern.kickner.noggerl.auth

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/** How long a sign-in lasts. Group changes in the provider take effect at the next one. */
val SESSION_LIFETIME: Duration = 30.days

private val secureRandom = SecureRandom()
private val base64Url = Base64.getUrlEncoder().withoutPadding()
private val controlCharacters = "\\p{Cc}".toRegex()

/** Encodes as URL-safe Base64 without padding. */
internal fun ByteArray.toBase64Url(): String = base64Url.encodeToString(this)

/** An unguessable token of 256 bit. */
internal fun randomToken(): String = ByteArray(32).also(secureRandom::nextBytes).toBase64Url()

/**
 * Who is signed in.
 *
 * @property sub Stable id from the provider, the key of the favourites.
 * @property groups Decide whether the user may edit.
 */
@Serializable
data class User(val sub: String, val name: String, val groups: List<String>)

/**
 * Signs cookie values with HMAC-SHA256, so the server keeps no state and still trusts only what it wrote itself. The
 * content is readable for the user, it only cannot be changed.
 */
internal class CookieSigner(key: ByteArray) {
    private val keySpec = SecretKeySpec(key, "HmacSHA256")

    /** `content.signature`, both Base64url. */
    fun sign(content: String): String {
        val bytes = content.toByteArray()
        return bytes.toBase64Url() + "." + hmac(bytes).toBase64Url()
    }

    /** The signed content, `null` when the cookie is missing, broken or signed with another key. */
    fun verify(cookie: String?): String? = runCatching {
        val parts = cookie.orEmpty().split('.')
        if (parts.size != 2) return null
        val bytes = Base64.getUrlDecoder().decode(parts[0])
        val valid = MessageDigest.isEqual(hmac(bytes), Base64.getUrlDecoder().decode(parts[1]))
        if (valid) bytes.decodeToString() else null
    }.getOrNull()

    private fun hmac(bytes: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").apply { init(keySpec) }.doFinal(bytes)
}

/**
 * Turns a [User] into the session cookie and back.
 *
 * @param secretHex `sessionSecret` of the config. A new one signs everybody out.
 * @property clock Unix milliseconds, injectable for tests.
 */
class Sessions(secretHex: String, private val clock: () -> Long = System::currentTimeMillis) {
    private val signer = CookieSigner(secretHex.hexToByteArray())

    @Serializable
    private data class Content(val user: User, val signedInAt: Long)

    /** The cookie value for a user who just signed in. */
    fun encode(user: User): String = signer.sign(Json.encodeToString<Content>(Content(user, clock())))

    /** The user of a cookie, `null` when it is not valid or older than [SESSION_LIFETIME]. */
    fun decode(cookie: String?): User? {
        val text = signer.verify(cookie) ?: return null
        val content = runCatching { Json.decodeFromString<Content>(text) }.getOrNull() ?: return null
        val expired = clock() - content.signedInAt > SESSION_LIFETIME.inWholeMilliseconds
        return if (expired) null else content.user
    }
}

/**
 * The page to show after the sign-in. Only own pages are accepted, anything that could lead to another site or back
 * into the sign-in becomes the start page.
 */
fun safeReturnPath(value: String?): String {
    val ownPath = value != null && value.startsWith("/") && value.startsWith("//").not() && '\\' !in value
    val usable = ownPath && value.contains(controlCharacters).not() && value.startsWith("/auth/").not() && value != "/signed-out"
    return if (usable) value else "/"
}
