package bayern.kickner.noggerl.recipe

import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FavoriteStoreTest {
    private val file = Files.createTempDirectory("noggerl").resolve("favorites.json")
    private val store = FavoriteStore(file)

    @Test
    fun `toggle adds and removes for one user only`(): Unit = runBlocking {
        assertTrue(store.toggle("ada", "pizza"))
        assertTrue(store.toggle("bob", "brot"))
        assertEquals(setOf("pizza"), store.of("ada"))
        assertFalse(store.toggle("ada", "pizza"))
        assertTrue(store.of("ada").isEmpty())
        assertEquals(setOf("brot"), FavoriteStore(file).of("bob"))
    }

    @Test
    fun `a purged recipe disappears for everybody`(): Unit = runBlocking {
        listOf("ada", "bob").forEach { store.toggle(it, "pizza") }
        store.toggle("bob", "brot")
        store.removeRecipe("pizza")
        assertTrue(FavoriteStore(file).of("ada").isEmpty())
        assertEquals(setOf("brot"), FavoriteStore(file).of("bob"))
    }

    @Test
    fun `a broken file is kept aside`(): Unit = runBlocking {
        file.writeText("{ nope")
        val reopened = FavoriteStore(file)
        assertTrue(reopened.of("ada").isEmpty())
        assertTrue(file.resolveSibling("favorites.json.broken").exists())
        reopened.toggle("ada", "pizza")
        assertEquals(setOf("pizza"), FavoriteStore(file).of("ada"))
        file.resolveSibling("favorites.json.broken").deleteIfExists()
    }
}
