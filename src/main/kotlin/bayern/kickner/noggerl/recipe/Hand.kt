package bayern.kickner.noggerl.recipe

import kotlin.random.Random

/** Cards in the hand on the start page. */
const val HAND_SIZE: Int = 5

/**
 * Deals the hand of the start page: up to [HAND_SIZE] random [favorites], filled up with random other recipes.
 *
 * @param random injectable for tests.
 */
fun dealHand(recipes: List<StoredRecipe>, favorites: Set<String>, random: Random): List<StoredRecipe> {
    val (trumps, others) = recipes.partition { it.id in favorites }
    return (trumps.shuffled(random) + others.shuffled(random)).take(HAND_SIZE)
}
