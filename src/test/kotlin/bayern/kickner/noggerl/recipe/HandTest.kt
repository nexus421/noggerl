package bayern.kickner.noggerl.recipe

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HandTest {
    private val recipes = (1..12).map { StoredRecipe("r$it", Recipe("R$it"), hasPhoto = false) }

    @Test
    fun `trumps come first and random recipes fill up`() {
        val hand = dealHand(recipes, setOf("r3", "r7", "gone"), Random(1))
        assertEquals(setOf("r3", "r7"), hand.take(2).map { it.id }.toSet())
        assertEquals(5, hand.toSet().size)
    }

    @Test
    fun `with many trumps the hand holds nothing else`() {
        val trumps = (1..8).map { "r$it" }.toSet()
        val hand = dealHand(recipes, trumps, Random(1))
        assertEquals(5, hand.size)
        assertTrue(hand.all { it.id in trumps })
        assertTrue((1..20).map { seed -> dealHand(recipes, trumps, Random(seed)) }.toSet().size > 5)
    }

    @Test
    fun `few recipes make a small hand`() {
        assertEquals(3, dealHand(recipes.take(3), emptySet(), Random(1)).size)
        assertTrue(dealHand(emptyList(), setOf("r1"), Random(1)).isEmpty())
    }
}
