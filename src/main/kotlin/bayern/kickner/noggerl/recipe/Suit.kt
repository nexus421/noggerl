package bayern.kickner.noggerl.recipe

/** The four suits of the Bavarian deck. Pure decoration without a meaning. */
enum class Suit {
    /** Acorns. */
    EICHEL,

    /** Leaves. */
    GRAS,

    /** Hearts. */
    HERZ,

    /** Bells. */
    SCHELLN;

    /** Id of the symbol in `icons.svg`. */
    val symbol: String get() = name.lowercase()
}

/**
 * The suit of a recipe. Computed from its [id] and never stored: `String.hashCode()` is specified, and an id never
 * changes, so a recipe keeps its suit for good.
 */
fun suitOf(id: String): Suit = Suit.entries[id.hashCode().mod(Suit.entries.size)]
