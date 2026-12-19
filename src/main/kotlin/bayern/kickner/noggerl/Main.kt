package bayern.kickner.noggerl

import bayern.kickner.klogger.KLogger
import bayern.kickner.klogger.slf4j.slf4jBridge
import bayern.kickner.klogger.staticLog
import bayern.kickner.noggerl.config.loadConfig
import bayern.kickner.noggerl.web.noggerl
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.system.exitProcess

private const val TAG = "Main"

/** `EX_USAGE` from sysexits.h: an unknown command line argument. */
private const val EXIT_USAGE = 64

/** `EX_CONFIG` from sysexits.h: config or data directory rejected. A restart cannot fix it. */
private const val EXIT_CONFIG_ERROR = 78

/** The server could not start, for example because the port is taken. */
private const val EXIT_START_FAILED = 1

/** Only the reverse proxy on the same machine talks to Noggerl. */
private const val HOST = "127.0.0.1"

private const val USAGE = "Usage: java -jar noggerl.jar [config=<path> | config=-]"

/** Format of every printed timestamp, in the zone of the host. */
val timestampFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss z", Locale.ENGLISH)

/** Version and build time for the log, e.g. `0.1.0 (built 19.12.2026 10:30:00 CET)`. */
internal val appVersion: String =
    "${BuildConfig.VERSION} (built ${timestampFormat.format(Instant.ofEpochMilli(BuildConfig.BUILD_TIME).atZone(ZoneId.systemDefault()))})"

/**
 * Entry point. Loads the config (`config=<path>`, default `config.json`, `config=-` reads standard input) and runs the
 * server until the process ends.
 */
fun main(args: Array<String>) {
    KLogger.configure {
        logToConsole()
        minLevel = KLogger.Level.INFO
        // Ktor logs through SLF4J, only its warnings and errors are worth the journal
        slf4jBridge { minLevel = KLogger.Level.WARN }
    }
    // Scaling photos must never try to open a display
    System.setProperty("java.awt.headless", "true")

    val unknown = args.filterNot { it.startsWith("config=") }
    if (unknown.isNotEmpty()) fail(EXIT_USAGE, "Unknown argument(s): ${unknown.joinToString(" ")}. $USAGE")
    val path = args.lastOrNull()?.substringAfter("=")?.ifEmpty { null } ?: "config.json"
    val config = when (val result = loadConfig(path)) {
        is ResultOf2.Success -> result.value
        is ResultOf2.Failure -> fail(EXIT_CONFIG_ERROR, result.value)
    }
    runCatching { Files.createDirectories(Path.of(config.dataDir)) }
        .onFailure { fail(EXIT_CONFIG_ERROR, "Data directory ${config.dataDir} could not be created: ${it.message}") }

    if (Files.isWritable(Path.of(config.dataDir)).not()) fail(EXIT_CONFIG_ERROR, "Data directory ${config.dataDir} is not writable for this user")
    val services = runCatching { Services(config) }
        .getOrElse { fail(EXIT_CONFIG_ERROR, "Data directory ${config.dataDir} could not be read: ${it.message ?: it}") }
    staticLog(KLogger.Level.INFO, TAG) { "Noggerl $appVersion on $HOST:${config.port} for ${config.publicUrl}" }
    val server = embeddedServer(CIO, host = HOST, port = config.port) { noggerl(services) }
    runCatching { server.start(wait = true) }
        .onFailure { fail(EXIT_START_FAILED, "Could not start on $HOST:${config.port}: ${it.message}") }
}

/** Logs [message] as error and ends the process with [code]. */
private fun fail(code: Int, message: String): Nothing {
    staticLog(KLogger.Level.ERROR, TAG) { message }
    exitProcess(code)
}
