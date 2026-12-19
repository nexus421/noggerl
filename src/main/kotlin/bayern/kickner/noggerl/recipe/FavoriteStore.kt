package bayern.kickner.noggerl.recipe

import bayern.kickner.klogger.warnLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.exists
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText

/**
 * The favourites ("trumps") of every user in one [file]: user id to recipe ids. Ids of recipes that are in the trash
 * stay, so a restored recipe is a favourite again.
 */
class FavoriteStore(private val file: Path) {
    private val writes = Mutex()

    @Volatile
    private var favorites: Map<String, Set<String>> = load()

    /** Recipe ids of the user [sub]. */
    fun of(sub: String): Set<String> = favorites[sub].orEmpty()

    /** Adds or removes the recipe [id] for the user [sub]. True when it is a favourite afterwards. */
    suspend fun toggle(sub: String, id: String): Boolean {
        val added = change { all ->
            val old = all[sub].orEmpty()
            all + (sub to if (id in old) old - id else old + id)
        }
        return id in added[sub].orEmpty()
    }

    /** Removes the recipe [id] for every user, called when it is deleted for good. */
    suspend fun removeRecipe(id: String) {
        change { all -> all.mapValues { (_, ids) -> ids - id } }
    }

    private suspend fun change(update: (Map<String, Set<String>>) -> Map<String, Set<String>>): Map<String, Set<String>> = writes.withLock {
        withContext(Dispatchers.IO) {
            val changed = update(favorites).filterValues { it.isNotEmpty() }
            replace(file) { it.writeText(recipeJson.encodeToString<Map<String, Set<String>>>(changed)) }
            favorites = changed
            changed
        }
    }

    private fun load(): Map<String, Set<String>> {
        if (file.exists().not()) return emptyMap()
        return runCatching { recipeJson.decodeFromString<Map<String, Set<String>>>(file.readText()) }.getOrElse {
            val kept = file.resolveSibling("${file.name}.broken")
            Files.move(file, kept, StandardCopyOption.REPLACE_EXISTING)
            warnLog { "Favourites could not be read and start empty, the old file is $kept" }
            emptyMap()
        }
    }
}
