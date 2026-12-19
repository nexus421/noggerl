package bayern.kickner.noggerl.recipe

import kotlin.test.Test
import kotlin.test.assertEquals

class SuitTest {
    /** Fixed values, because a recipe must keep its suit across versions. */
    @Test
    fun `the id decides the suit`() {
        assertEquals(Suit.SCHELLN, suitOf("griessnoggerl"))
        assertEquals(Suit.EICHEL, suitOf("bolognese"))
        assertEquals(Suit.GRAS, suitOf("nudelsalat"))
        assertEquals(Suit.HERZ, suitOf("griechisches-tzatziki"))
    }
}
