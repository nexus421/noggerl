package bayern.kickner.noggerl.recipe

import bayern.kickner.klogger.warnLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.text.Collator
import java.util.Locale
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText

private const val RECIPE_FILE = "recipe.json"

/** Prefix of files and directories that are still being written. No id starts with a dot. */
private const val TEMPORARY = ".tmp-"

/** A processed photo, see [processPhoto]. Both are JPEG. */
class Photo(val cover: ByteArray, val thumbnail: ByteArray)

/** The photo files of a recipe directory. */
enum class PhotoFile(val fileName: String) {
    /** The photo of the recipe page. */
    COVER("cover.jpg"),

    /** The small version for the cards. */
    THUMBNAIL("cover-thumb.jpg"),
}

/**
 * A recipe together with what its directory knows about it.
 *
 * @property id Name of the directory, never changes.
 */
data class StoredRecipe(val id: String, val recipe: Recipe, val hasPhoto: Boolean)

/** A deleted recipe. The title is all anybody gets to see of it. */
data class TrashedRecipe(val id: String, val title: String)

/**
 * All recipes, one directory each below [dataDir]. They are read once and kept in memory, every change goes to the disk
 * first. Noggerl is the only writer, so nothing watches the files.
 *
 * @property clock Unix milliseconds, injectable for tests.
 */
class RecipeStore(dataDir: Path, private val clock: () -> Long = System::currentTimeMillis) {
    private val recipesDir = dataDir.resolve("recipes").createDirectories()
    private val trashDir = dataDir.resolve("trash").createDirectories()
    private val writes = Mutex()
    private val byTitle = compareBy(Collator.getInstance(Locale.GERMAN)) { stored: StoredRecipe -> stored.recipe.title }.thenBy { it.id }

    @Volatile
    private var index: Map<String, StoredRecipe>

    @Volatile
    private var trash: Map<String, TrashedRecipe>

    init {
        removeLeftovers()
        index = directoriesOf(recipesDir).mapNotNull(::load).associateBy { it.id }
        trash = directoriesOf(trashDir).map { TrashedRecipe(it.name, readRecipe(it)?.title ?: it.name) }.associateBy { it.id }
    }

    /** Every recipe, sorted by title. */
    fun all(): List<StoredRecipe> = index.values.sortedWith(byTitle)

    /** The recipe with this [id], `null` when it does not exist or is in the trash. */
    fun find(id: String): StoredRecipe? = index[id]

    /** Everything in the trash, sorted by title. */
    fun trashed(): List<TrashedRecipe> = trash.values.sortedWith(compareBy(Collator.getInstance(Locale.GERMAN)) { it.title })

    /** Path of a photo file, `null` when there is none. */
    fun photo(id: String, file: PhotoFile): Path? {
        if (index[id]?.hasPhoto != true) return null
        return recipesDir.resolve(id).resolve(file.fileName).takeIf { it.isRegularFile() }
    }

    /** Stores a new recipe. Its id comes from the title and is taken neither by a recipe nor by anything in the trash. */
    suspend fun create(recipe: Recipe, photo: Photo?): StoredRecipe = write {
        val id = freeId(recipe.title) { recipesDir.resolve(it).exists() || trashDir.resolve(it).exists() }
        val now = clock()
        val stored = StoredRecipe(id, recipe.copy(createdAt = now, updatedAt = now), hasPhoto = photo != null)
        // Written next to the others and moved as a whole, so a crash never leaves half a recipe
        val temporary = recipesDir.resolve(TEMPORARY + id).createDirectories()
        photo?.let { writePhoto(temporary, it) }
        writeRecipe(temporary, stored.recipe)
        Files.move(temporary, recipesDir.resolve(id), StandardCopyOption.ATOMIC_MOVE)
        index = index + (id to stored)
        stored
    }

    /**
     * Replaces the recipe [id]. Without a new [photo] the old one stays.
     *
     * @return `null` when the recipe does not exist, for example because somebody else just deleted it.
     */
    suspend fun update(id: String, recipe: Recipe, photo: Photo?): StoredRecipe? = write {
        val old = index[id] ?: return@write null
        val changed = recipe.copy(createdAt = old.recipe.createdAt, updatedAt = clock())
        val directory = recipesDir.resolve(id)
        photo?.let { writePhoto(directory, it) }
        writeRecipe(directory, changed)
        StoredRecipe(id, changed, hasPhoto = old.hasPhoto || photo != null).also { index = index + (id to it) }
    }

    /** Moves a recipe to the trash. False when it does not exist. */
    suspend fun trash(id: String): Boolean = write {
        val stored = index[id] ?: return@write false
        Files.move(recipesDir.resolve(id), trashDir.resolve(id), StandardCopyOption.ATOMIC_MOVE)
        index = index - id
        trash = trash + (id to TrashedRecipe(id, stored.recipe.title))
        true
    }

    /** Moves a recipe back out of the trash. False when it is not there or its file is broken. */
    suspend fun restore(id: String): Boolean = write {
        if (id !in trash || readRecipe(trashDir.resolve(id)) == null) return@write false
        Files.move(trashDir.resolve(id), recipesDir.resolve(id), StandardCopyOption.ATOMIC_MOVE)
        trash = trash - id
        load(recipesDir.resolve(id))?.let { index = index + (id to it) }
        true
    }

    /** Deletes a recipe in the trash for good. False when it is not there. */
    @OptIn(ExperimentalPathApi::class)
    suspend fun purge(id: String): Boolean = write {
        if (id !in trash) return@write false
        trashDir.resolve(id).deleteRecursively()
        trash = trash - id
        true
    }

    private suspend fun <T> write(block: () -> T): T = writes.withLock { withContext(Dispatchers.IO) { block() } }

    private fun load(directory: Path): StoredRecipe? {
        val recipe = readRecipe(directory) ?: return null
        val hasPhoto = PhotoFile.entries.all { directory.resolve(it.fileName).isRegularFile() }
        return StoredRecipe(directory.name, recipe, hasPhoto)
    }

    private fun readRecipe(directory: Path): Recipe? =
        runCatching { recipeJson.decodeFromString<Recipe>(directory.resolve(RECIPE_FILE).readText()) }
            .onFailure { warnLog { "Skipped $directory: ${it.message?.lineSequence()?.first()}" } }
            .getOrNull()

    private fun writeRecipe(directory: Path, recipe: Recipe) =
        replace(directory.resolve(RECIPE_FILE)) { it.writeText(recipeJson.encodeToString<Recipe>(recipe)) }

    private fun writePhoto(directory: Path, photo: Photo) {
        replace(directory.resolve(PhotoFile.COVER.fileName)) { it.writeBytes(photo.cover) }
        replace(directory.resolve(PhotoFile.THUMBNAIL.fileName)) { it.writeBytes(photo.thumbnail) }
    }

    private fun directoriesOf(parent: Path): List<Path> = parent.listDirectoryEntries().filter { it.isDirectory() && isRecipeId(it.name) }

    @OptIn(ExperimentalPathApi::class)
    private fun removeLeftovers() = recipesDir.listDirectoryEntries("$TEMPORARY*").forEach { it.deleteRecursively() }
}

/** Writes [target] through a temporary file next to it, so readers see either the old or the new content. */
internal fun replace(target: Path, write: (Path) -> Unit) {
    val temporary = target.resolveSibling(TEMPORARY + target.name)
    write(temporary)
    Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
}
