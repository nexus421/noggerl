package bayern.kickner.noggerl.recipe

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readBytes
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecipeStoreTest {
    private val dataDir: Path = Files.createTempDirectory("noggerl")
    private var now = 1000L
    private val store = open()
    private val photo = Photo(cover = byteArrayOf(1), thumbnail = byteArrayOf(2))

    private fun open() = RecipeStore(dataDir) { now }

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun cleanUp() = dataDir.deleteRecursively()

    @Test
    fun `a created recipe survives a restart`(): Unit = runBlocking {
        val created = store.create(Recipe("Käsespätzle", steps = listOf("Schaben")), photo)
        assertEquals("kaesespaetzle", created.id)
        assertTrue(created.hasPhoto)
        assertEquals(1000, created.recipe.createdAt)
        assertEquals(listOf(created), open().all())
        assertContentEquals(byteArrayOf(2), store.photo("kaesespaetzle", PhotoFile.THUMBNAIL)!!.readBytes())
    }

    @Test
    fun `an update keeps id creation time and photo`(): Unit = runBlocking {
        store.create(Recipe("Pizza"), photo)
        now = 2000
        val updated = assertNotNull(store.update("pizza", Recipe("Pizza Napoli"), null))
        assertEquals("pizza", updated.id)
        assertEquals("Pizza Napoli", updated.recipe.title)
        assertEquals(1000, updated.recipe.createdAt)
        assertEquals(2000, updated.recipe.updatedAt)
        assertTrue(updated.hasPhoto)
        assertEquals(updated, open().find("pizza"))
    }

    @Test
    fun `a new photo replaces the old one`(): Unit = runBlocking {
        store.create(Recipe("Pizza"), photo)
        store.update("pizza", Recipe("Pizza"), Photo(byteArrayOf(8), byteArrayOf(9)))
        assertContentEquals(byteArrayOf(8), store.photo("pizza", PhotoFile.COVER)!!.readBytes())
    }

    @Test
    fun `a recipe in the trash cannot be updated`(): Unit = runBlocking {
        store.create(Recipe("Pizza"), null)
        store.trash("pizza")
        assertNull(store.update("pizza", Recipe("Neu"), null))
        assertEquals(listOf(TrashedRecipe("pizza", "Pizza")), store.trashed())
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun `trash and restore bring everything back`(): Unit = runBlocking {
        val created = store.create(Recipe("Pizza"), photo)
        assertTrue(store.trash("pizza"))
        assertNull(store.find("pizza"))
        assertNull(store.photo("pizza", PhotoFile.COVER))
        assertEquals(listOf(TrashedRecipe("pizza", "Pizza")), open().trashed())
        assertTrue(store.restore("pizza"))
        assertEquals(created, store.find("pizza"))
        assertEquals(listOf(created), open().all())
        assertTrue(store.trashed().isEmpty())
    }

    @Test
    fun `a new recipe never takes an id from the trash`(): Unit = runBlocking {
        store.create(Recipe("Pizzateig"), null)
        store.trash("pizzateig")
        assertEquals("pizzateig-2", store.create(Recipe("Pizzateig"), null).id)
        assertTrue(store.restore("pizzateig"))
        assertEquals(2, store.all().size)
    }

    @Test
    fun `purge removes only what is in the trash`(): Unit = runBlocking {
        store.create(Recipe("Pizza"), photo)
        assertFalse(store.purge("pizza"))
        assertNotNull(store.find("pizza"))
        store.trash("pizza")
        assertTrue(store.purge("pizza"))
        assertTrue(store.trashed().isEmpty())
        assertFalse(dataDir.resolve("trash/pizza").exists())
        assertFalse(store.restore("pizza"))
    }

    @Test
    fun `a broken recipe is skipped and keeps its id`(): Unit = runBlocking {
        dataDir.resolve("recipes/pizza").createDirectories().resolve("recipe.json").writeText("{ nope")
        store.create(Recipe("Brot"), null)
        val reopened = open()
        assertEquals(listOf("brot"), reopened.all().map { it.id })
        assertEquals("pizza-2", reopened.create(Recipe("Pizza"), null).id)
    }

    @Test
    fun `ids from outside never leave the directory`(): Unit = runBlocking {
        dataDir.resolve("recipe.json").writeText("""{"title": "outside"}""")
        listOf("..", "../x", "", "/etc", "a/../..").forEach { id ->
            assertNull(store.find(id))
            assertNull(store.photo(id, PhotoFile.COVER))
            assertNull(store.update(id, Recipe("X"), null))
            assertFalse(store.trash(id))
            assertFalse(store.restore(id))
            assertFalse(store.purge(id))
        }
        assertTrue(dataDir.resolve("recipe.json").exists())
    }

    @Test
    fun `recipes are sorted the German way`(): Unit = runBlocking {
        listOf("Zwiebelkuchen", "Äpfel im Schlafrock", "apfelstrudel", "Brot").forEach { store.create(Recipe(it), null) }
        assertEquals(listOf("Äpfel im Schlafrock", "apfelstrudel", "Brot", "Zwiebelkuchen"), store.all().map { it.recipe.title })
    }

    @Test
    fun `many writes at once get different ids and leave no temporary files`(): Unit = runBlocking {
        val ids = (1..20).map { async { store.create(Recipe("Pizza"), photo).id } }.awaitAll()
        assertEquals(20, ids.toSet().size)
        assertEquals(20, open().all().size)
        assertTrue(dataDir.resolve("recipes").listDirectoryEntries().none { it.name.startsWith(".") })
    }

    @Test
    fun `a half written recipe is removed on start`() {
        dataDir.resolve("recipes/.tmp-pizza").createDirectories().resolve("cover.jpg").writeText("x")
        assertTrue(open().all().isEmpty())
        assertFalse(dataDir.resolve("recipes/.tmp-pizza").exists())
    }
}
