package bayern.kickner.noggerl.web

import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Rules for the part that is not Kotlin. */
class StaticFilesTest {
    private val static = File("src/main/resources/static")
    private val css = static.resolve("noggerl.css").readText()
    private val script = static.resolve("noggerl.js").readText()

    @Test
    fun `the script stays small`() {
        val lines = script.trimEnd().lines()
        assertTrue(lines.size in 20..120, "${lines.size} lines")
        assertTrue(lines.all { it.length <= 140 }, "a line is too long")
    }

    @Test
    fun `nothing is loaded from another host`() {
        listOf(css, script).forEach { text ->
            assertFalse("https://" in text)
            assertFalse("http://" in text.replace("http://www.w3.org/", ""))
        }
    }

    @Test
    fun `every file the stylesheet names exists`() {
        val targets = "url\\(\"?([^\")]+)".toRegex().findAll(css).map { it.groupValues[1] }.filterNot { it.startsWith("data:") }.toList()
        assertTrue(targets.isNotEmpty())
        targets.forEach { assertTrue(static.resolve(it).isFile, it) }
    }

    /** With it Chromium stopped drawing the start page after a search, until the page was loaded again. */
    @Test
    fun `there are no page transitions`() = assertFalse("view-transition" in css)

    @Test
    fun `every icon is in the sprite`() {
        val sprite = static.resolve("icons.svg").readText()
        val ids = Icon.entries.map { it.name.lowercase() } + listOf("eichel", "gras", "herz", "schelln")
        ids.forEach { assertContains(sprite, "id=\"$it\"") }
    }

    /** What a phone needs to offer "add to home screen". */
    @Test
    fun `the website can be installed as an app`() = testNoggerl {
        assertContains(get("/").bodyAsText(), "rel=\"manifest\"")
        val answer = get("/static/manifest.json", user = null)
        val manifest = Json.parseToJsonElement(answer.bodyAsText()).jsonObject
        assertEquals("standalone", manifest.getValue("display").jsonPrimitive.content)
        assertEquals("/", manifest.getValue("start_url").jsonPrimitive.content)
        val icons = manifest.getValue("icons").jsonArray.map { it.jsonObject }
        assertTrue(icons.any { it.getValue("purpose").jsonPrimitive.content == "maskable" })
        icons.forEach { icon ->
            val file = static.resolve(icon.getValue("src").jsonPrimitive.content.removePrefix(STATIC_PATH))
            val image = ImageIO.read(file)
            assertEquals(icon.getValue("sizes").jsonPrimitive.content, "${image.width}x${image.height}")
        }
        assertTrue(static.resolve("icons/app-180.png").isFile)
    }

    /** The Content Security Policy would ignore them without a word. */
    @Test
    fun `no page has inline styles or scripts`() = testNoggerl {
        val id = store(noggerlRecipe, photo = true)
        store(noggerlRecipe.copy(title = "Ohne Foto"))
        services.recipes.trash(store(noggerlRecipe.copy(title = "Weg")))
        listOf("/", "/r/$id", "/r/$id/edit", "/new", "/import", "/trash", "/signed-out").forEach { path ->
            val page = get(path).bodyAsText()
            assertFalse(" style=" in page, path)
            assertFalse("<style" in page, path)
            assertFalse("<script>" in page, path)
            assertFalse("onclick" in page, path)
        }
    }
}
