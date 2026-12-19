package bayern.kickner.noggerl.recipe

import bayern.kickner.noggerl.config.Language
import java.math.BigDecimal
import java.math.RoundingMode

private val plainNumber = "\\d*[.,]?\\d+".toRegex()

/** `1.000` in German and `1,000` in English: a thousand, or one with three decimals? */
private val thousandsDe = "[1-9]\\d{0,2}\\.\\d{3}".toRegex()
private val thousandsEn = "[1-9]\\d{0,2},\\d{3}".toRegex()

private val smallestShown = BigDecimal("0.01")
private val wholeNumbersFrom = BigDecimal.TEN

/** Bigger amounts are a typing mistake. */
private const val MAX_AMOUNT = 1_000_000.0

/**
 * The amount for [servings] when [amount] is meant for [baseServings]. Scaled amounts have at most two decimals, from
 * 10 upwards none. At the base servings the amount is shown as it was typed. Never a thousands separator, so the text
 * can be typed back into the form.
 */
fun formatAmount(amount: Double, baseServings: Int, servings: Int, language: Language): String {
    val typed = BigDecimal.valueOf(amount)
    val shown = if (servings == baseServings) typed else scale(typed, baseServings, servings)
    val text = shown.stripTrailingZeros().toPlainString()
    return if (language == Language.DE) text.replace('.', ',') else text
}

private fun scale(amount: BigDecimal, baseServings: Int, servings: Int): BigDecimal {
    val exact = amount.multiply(BigDecimal(servings)).divide(BigDecimal(baseServings), 6, RoundingMode.HALF_UP)
    val decimals = if (exact < wholeNumbersFrom) 2 else 0
    return exact.setScale(decimals, RoundingMode.HALF_UP).max(smallestShown)
}

/**
 * Reads an amount typed by a person. Comma and dot both work in every [language].
 *
 * @return `null` when [text] is not one number greater than zero, or when it could mean a thousand as well as one.
 */
fun parseAmount(text: String, language: Language): Double? {
    val trimmed = text.trim()
    val thousands = if (language == Language.DE) thousandsDe else thousandsEn
    if (trimmed.matches(plainNumber).not() || trimmed.matches(thousands)) return null
    return trimmed.replace(',', '.').toDouble().takeIf { it > 0 && it <= MAX_AMOUNT }
}
