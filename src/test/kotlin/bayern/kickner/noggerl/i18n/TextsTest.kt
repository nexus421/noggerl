package bayern.kickner.noggerl.i18n

import bayern.kickner.noggerl.config.Language
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TextsTest {
    private val german = textsFor(Language.DE)
    private val english = textsFor(Language.EN)

    /** Every plain text of [texts], found through the getters. */
    private fun all(texts: Texts): Map<String, String> = Texts::class.java.methods
        .filter { it.parameterCount == 0 && it.returnType == String::class.java }
        .associate { it.name to it.invoke(texts) as String }

    @Test
    fun `German has a Bavarian accent and English does not`() {
        assertEquals("Was koch ma heid?", german.headline)
        assertEquals("Hau weg", german.toTrash)
        assertEquals("What's cooking today?", english.headline)
        assertEquals("de" to "en", german.htmlLang to english.htmlLang)
    }

    @Test
    fun `times are easy to read`() {
        assertEquals(listOf("45 min", "1 h 30 min", "2 h"), listOf(45, 90, 120).map(german::minutes))
    }

    @Test
    fun `messages name the row`() {
        assertTrue("3" in german.errorAmount(3))
        assertTrue("3" in english.errorIngredient(3))
    }

    @Test
    fun `no text is empty or breaks the writing rules`() {
        val texts = all(german).values + all(english).values + german.importGuide + english.importGuide
        assertTrue(texts.size > 80)
        texts.forEach { text ->
            assertTrue(text.isNotBlank())
            assertTrue(text.none { it in ";\u2013\u2014" }, text)
        }
    }

    /** Names such as "Trumpf" may be equal in meaning, but a forgotten translation would be equal in letters. */
    @Test
    fun `hardly any text is the same in both languages`() {
        val english = all(english)
        val same = all(german).filter { (name, text) -> english[name] == text }.keys
        assertEquals(emptySet(), same)
    }
}
