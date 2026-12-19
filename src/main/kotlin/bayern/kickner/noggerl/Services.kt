package bayern.kickner.noggerl

import bayern.kickner.noggerl.auth.OidcClient
import bayern.kickner.noggerl.auth.Sessions
import bayern.kickner.noggerl.auth.User
import bayern.kickner.noggerl.config.AppConfig
import bayern.kickner.noggerl.i18n.Texts
import bayern.kickner.noggerl.i18n.textsFor
import bayern.kickner.noggerl.recipe.FavoriteStore
import bayern.kickner.noggerl.recipe.RecipeStore
import java.nio.file.Files
import java.nio.file.Path
import kotlin.random.Random

/**
 * Everything the routes need, wired once. Reads all recipes from the data directory.
 *
 * @property random Deals the hand on the start page, injectable for tests.
 */
class Services(val config: AppConfig, clock: () -> Long = System::currentTimeMillis, val random: Random = Random.Default) {
    private val dataDir = Path.of(config.dataDir)

    /** All texts in the configured language. */
    val texts: Texts = textsFor(config.language)

    /** Recipes and trash. */
    val recipes: RecipeStore = RecipeStore(dataDir, clock)

    /** Favourites of every user. */
    val favorites: FavoriteStore = FavoriteStore(dataDir.resolve("favorites.json"))

    /** Session cookies. */
    val sessions: Sessions = Sessions(config.sessionSecret, clock)

    /** Sign-in through the identity provider. */
    val oidc: OidcClient = OidcClient(config.oidc, "${config.publicUrl}/auth/callback", clock = clock)

    /** True when [user] is in one of the editor groups. Everybody else may only read. */
    fun canEdit(user: User): Boolean = user.groups.any { it in config.editorGroups }

    /** True when the data directory can be read. */
    fun healthy(): Boolean = Files.isDirectory(dataDir) && Files.isReadable(dataDir)
}
