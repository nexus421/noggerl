package bayern.kickner.noggerl.recipe

import bayern.kickner.noggerl.config.Language.DE
import bayern.kickner.noggerl.config.Language.EN
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AmountsTest {
    @Test
    fun `amounts follow the servings`() {
        assertEquals("1,5", formatAmount(1.0, 4, 6, DE))
        assertEquals("1.5", formatAmount(1.0, 4, 6, EN))
        assertEquals("0,33", formatAmount(1.0, 3, 1, DE))
        assertEquals("2", formatAmount(1.0, 2, 4, DE))
    }

    @Test
    fun `scaled amounts from 10 upwards are whole numbers without thousands separator`() {
        assertEquals("1000", formatAmount(800.0, 4, 5, DE))
        assertEquals("13", formatAmount(25.0, 4, 2, DE))
        assertEquals("12345", formatAmount(12345.0, 1, 1, EN))
    }

    @Test
    fun `at the base servings the amount is shown as typed`() {
        assertEquals("12,5", formatAmount(12.5, 4, 4, DE))
        assertEquals("0,125", formatAmount(0.125, 2, 2, DE))
    }

    @Test
    fun `an amount never becomes zero`() {
        assertEquals("0,01", formatAmount(0.01, 10, 1, DE))
    }

    @Test
    fun `comma and dot both work as decimal separator`() {
        assertEquals(1.5, parseAmount("1,5", DE))
        assertEquals(1.5, parseAmount("1.5", DE))
        assertEquals(1.5, parseAmount(" 1,5 ", EN))
        assertEquals(800.0, parseAmount("800", DE))
        assertEquals(0.5, parseAmount(",5", DE))
    }

    @Test
    fun `anything but one positive number is rejected`() {
        listOf("", "0", "0,0", "-1", "abc", "1-2", "1,2,3", "NaN", "Infinity", "1e5", "1 000", "1d", "99999999999").forEach {
            assertNull(parseAmount(it, DE), it)
        }
    }

    /** In German `1.000` means a thousand, stored as 1 it would silently ruin the recipe. */
    @Test
    fun `a number that may have a thousands separator is rejected`() {
        assertNull(parseAmount("1.000", DE))
        assertNull(parseAmount("1,000", EN))
        assertEquals(0.125, parseAmount("0,125", DE))
        assertEquals(0.125, parseAmount("0.125", EN))
    }
}
