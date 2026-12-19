package bayern.kickner.noggerl.config

import bayern.kickner.noggerl.ResultOf2
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.net.URI
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path

private val loopbackHosts = setOf("localhost", "127.0.0.1", "::1", "[::1]")

private val sessionSecretPattern = "[0-9a-fA-F]{64,}".toRegex()

/** The `config=` value that reads the config from standard input, as systemd's `StandardInput=file:` hands it over. */
const val CONFIG_FROM_STDIN = "-"

/**
 * Loads and validates the configuration file at [path], or reads it from [stdin] when [path] is [CONFIG_FROM_STDIN].
 *
 * @return the config, or a human-readable failure message that never contains a secret.
 */
fun loadConfig(path: String, stdin: InputStream = System.`in`): ResultOf2<AppConfig, String> {
    val fromStdin = path == CONFIG_FROM_STDIN
    val source = if (fromStdin) "on standard input" else File(path).absolutePath
    val text = runCatching { if (fromStdin) stdin.readBytes().decodeToString() else Files.readString(Path.of(path)) }
        .getOrElse {
            return ResultOf2.Failure(
                when (it) {
                    is NoSuchFileException -> "Config file not found: $source"
                    is AccessDeniedException -> "Config file $source is not readable for this user"
                    else -> "Config $source could not be read: ${it.message}"
                }
            )
        }
    return parseConfig(text, source)
}

/**
 * Parses and validates config [text]. Every validation issue is collected into one message, so a broken config needs
 * only one restart to fix. [source] names the origin in messages.
 */
fun parseConfig(text: String, source: String): ResultOf2<AppConfig, String> {
    val config = runCatching { Json.decodeFromString<AppConfig>(text) }
        .getOrElse { return ResultOf2.Failure("Config $source could not be parsed: ${sanitize(it.message)}") }
    val issues = validate(config)
    if (issues.isNotEmpty()) return ResultOf2.Failure("Config $source is invalid:\n" + issues.joinToString("\n") { "- $it" })
    return ResultOf2.Success(config)
}

/** True when [host] is a loopback name or address. */
fun isLoopback(host: String): Boolean = host in loopbackHosts

/**
 * Keeps only the first line of a kotlinx.serialization message: the following lines are either a developer hint or
 * the offending document, which holds secrets.
 */
private fun sanitize(message: String?): String =
    message?.substringBefore("JSON input")?.lineSequence()?.first()?.trim()?.ifEmpty { null } ?: "unknown error"

private fun validate(config: AppConfig): List<String> = buildList {
    if (config.port !in 1..65535) add("port must be between 1 and 65535")
    if (config.dataDir.isBlank()) add("dataDir must not be blank")
    if (config.sessionSecret.matches(sessionSecretPattern).not()) add("sessionSecret must be at least 64 hex characters, create one with: openssl rand -hex 32")
    addAll(validateUrl("publicUrl", config.publicUrl, pathAllowed = false))
    addAll(validateUrl("oidc.issuer", config.oidc.issuer, pathAllowed = true))
    if (config.oidc.clientId.isBlank()) add("oidc.clientId must not be blank")
    if (config.oidc.clientSecret.isBlank()) add("oidc.clientSecret must not be blank")
}

/** Browsers send `Origin` without path and the origin check compares exactly, so `publicUrl` must look the same. */
private fun validateUrl(name: String, value: String, pathAllowed: Boolean): List<String> {
    val uri = runCatching { URI(value) }.getOrNull()
    val host = uri?.host ?: return listOf("$name must be an absolute URL such as https://host.example.com")
    val secure = uri.scheme == "https" || (uri.scheme == "http" && isLoopback(host))
    return buildList {
        if (secure.not()) add("$name must use https (http is only allowed for localhost)")
        if (pathAllowed.not() && uri.rawPath.isNullOrEmpty().not()) add("$name must not have a path, not even a trailing slash")
        if (uri.rawQuery != null || uri.rawFragment != null) add("$name must not have a query or fragment")
        if (pathAllowed.not() && host != host.lowercase()) add("$name must be lowercase")
    }
}
