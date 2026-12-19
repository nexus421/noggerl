package bayern.kickner.noggerl.dev

import bayern.kickner.noggerl.main
import bayern.kickner.noggerl.recipe.Ingredient
import bayern.kickner.noggerl.recipe.Recipe
import bayern.kickner.noggerl.recipe.RecipeStore
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Path

/** Port when there is no `port=` argument. The mock provider always takes the next one. */
private const val DEFAULT_PORT = 18100

/**
 * Noggerl for local development on `http://localhost:18100`, with [MockOidcProvider] as sign-in on port 18101. Runs the
 * real `main` with a generated config.
 *
 * Arguments: `data=<path>` for another data directory than `build/dev/data`, `language=en` for English, `port=<number>`
 * for a second server. An empty data directory is filled with a few sample recipes.
 */
fun main(args: Array<String>) {
    fun argument(name: String) = args.firstOrNull { it.startsWith("$name=") }?.substringAfter("=")
    val port = argument("port")?.toInt() ?: DEFAULT_PORT
    val provider = MockOidcProvider(port = port + 1)
    val dataDir = Path.of(argument("data") ?: "build/dev/data").toAbsolutePath()
    val store = RecipeStore(dataDir)
    if (store.all().isEmpty() && store.trashed().isEmpty()) runBlocking { sampleRecipes.forEach { store.create(it, null) } }

    val config = File("build/dev/config-$port.json").apply { parentFile.mkdirs() }
    config.writeText(
        """
        {
          "port": $port,
          "publicUrl": "http://localhost:$port",
          "dataDir": "$dataDir",
          "language": "${argument("language") ?: "de"}",
          "sessionSecret": "${"0d".repeat(32)}",
          "oidc": { "issuer": "${provider.issuer}", "clientId": "noggerl-dev", "clientSecret": "${provider.clientSecret}" },
          "editorGroups": ["admin"]
        }
        """.trimIndent()
    )
    println("Noggerl: http://localhost:$port, mock sign-in: ${provider.issuer}, data: $dataDir")
    main(arrayOf("config=${config.path}"))
}

private val sampleRecipes = listOf(
    Recipe(
        title = "Noggerl, Kraut und Fleisch",
        description = "Das Lieblingsessen. Mehr muss man nicht wissen.",
        servings = 4, prepMinutes = 30, cookMinutes = 90,
        tags = listOf("Herzhaft", "Sonntag"),
        ingredients = listOf(Ingredient(8.0, "Stück", "Grießnoggerl"), Ingredient(500.0, "g", "Sauerkraut", "mild"), Ingredient(1.5, "kg", "Schweinefleisch")),
        steps = listOf("Fleisch würzen und rundum scharf anbraten.", "Kraut dazugeben und schmoren lassen.", "Noggerl in Brühe ziehen lassen."),
        notes = "Am nächsten Tag noch besser.",
    ),
    Recipe(
        title = "Käsespätzle", servings = 4, prepMinutes = 30, cookMinutes = 15, tags = listOf("Herzhaft", "Vegetarisch"),
        ingredients = listOf(Ingredient(400.0, "g", "Mehl"), Ingredient(4.0, "Stück", "Eier"), Ingredient(200.0, "g", "Bergkäse", "gerieben")),
        steps = listOf("Teig schlagen, bis er Blasen wirft.", "Schaben und mit Käse schichten."), source = "Oma",
    ),
    Recipe(
        title = "Breznteig", servings = 10, prepMinutes = 25, tags = listOf("Backen"),
        ingredients = listOf(Ingredient(500.0, "g", "Mehl"), Ingredient(280.0, "ml", "Wasser"), Ingredient(1.0, "Packung", "Hefe")),
        steps = listOf("Kneten.", "Ruhen lassen und formen."),
    ),
    Recipe(
        title = "Kaiserschmarrn", servings = 2, prepMinutes = 15, cookMinutes = 10, tags = listOf("Süß", "Vegetarisch"),
        ingredients = listOf(Ingredient(125.0, "g", "Mehl"), Ingredient(250.0, "ml", "Milch"), Ingredient(3.0, "Stück", "Eier", "getrennt")),
        steps = listOf("Eiweiß steif schlagen und unterheben.", "Goldbraun backen und zerrupfen."),
    ),
    Recipe(
        title = "Kartoffelsalat", servings = 6, prepMinutes = 40, tags = listOf("Brotzeit", "Vegetarisch"),
        ingredients = listOf(Ingredient(1.5, "kg", "Kartoffeln", "festkochend"), Ingredient(300.0, "ml", "Gemüsebrühe", "heiß"), Ingredient(4.0, "EL", "Essig")),
        steps = listOf("Kartoffeln kochen und warm schneiden.", "Mit heißer Brühe und Essig ziehen lassen."),
    ),
    Recipe(title = "Obazda", servings = 2, prepMinutes = 10, tags = listOf("Brotzeit"), ingredients = listOf(Ingredient(250.0, "g", "Camembert"), Ingredient(0.5, "TL", "Paprikapulver")), steps = listOf("Alles zerdrücken.")),
)
