package app.owed.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** All money is integer minor units (cents). BigDecimal only for parsing and display. */
object Money {
    /** Offered in the currency picker. Any ISO code still works in backups. */
    val currencies = listOf(
        "EUR", "USD", "GBP", "CHF", "JPY", "CNY", "INR", "RUB", "TRY", "BRL", "KRW", "MXN",
        "CAD", "AUD", "SEK", "NOK", "DKK", "PLN", "CZK", "HUF", "RON", "BGN", "AED", "SAR",
    )

    fun digits(code: String): Int =
        runCatching { Currency.getInstance(code).defaultFractionDigits }.getOrNull()
            ?.takeIf { it >= 0 } ?: 2

    fun format(cents: Long, code: String, locale: Locale): String {
        val d = digits(code)
        val value = BigDecimal.valueOf(cents, d)
        return runCatching {
            NumberFormat.getCurrencyInstance(locale).apply {
                currency = Currency.getInstance(code)
                minimumFractionDigits = d
                maximumFractionDigits = d
            }.format(value)
        }.getOrElse { "$value $code" }
    }

    /** Value suitable to pre-fill an input field, e.g. "12.5" or "-30". */
    fun plain(cents: Long, code: String): String =
        BigDecimal.valueOf(cents, digits(code)).stripTrailingZeros().toPlainString()

    /**
     * Accepts "12,50", "12.50", "1.234,50", "1234". Returns cents, or null if invalid.
     * By default only amounts > 0 are valid; [allowZeroOrNegative] is for the starting balance.
     */
    fun parse(text: String, code: String, allowZeroOrNegative: Boolean = false): Long? {
        // keypad sums: "45+12,5-3" adds up the parts (each part parsed on its own)
        val expr = text.trim().replace('−', '-').replace(" ", "").replace("\u00A0", "")
        if (Regex("[0-9.,٫][+-]").containsMatchIn(expr)) {
            var total = 0L
            Regex("[+-]?[^+-]+").findAll(expr).forEach { m ->
                val part = m.value
                val sign = if (part.startsWith("-")) -1 else 1
                val v = parse(part.trimStart('+', '-'), code, allowZeroOrNegative = true) ?: return null
                total += sign * v
            }
            return if (!allowZeroOrNegative && total <= 0) null else total
        }
        var t = text.trim().replace(" ", "").replace("\u00A0", "").replace("\u066C", "")
            .replace(',', '.').replace('\u066B', '.')                 // Arabic decimal separator
            .map { ch -> if (ch.isDigit()) ('0' + Character.digit(ch, 10)) else ch } // any script's digits -> 0-9
            .joinToString("")
        val negative = t.startsWith("-") || t.startsWith("−")
        if (negative) t = t.substring(1)
        if (t.isEmpty()) return null
        if (!t.all { it.isDigit() || it == '.' }) return null
        val last = t.lastIndexOf('.')
        val normalized = if (last >= 0) t.substring(0, last).replace(".", "") + t.substring(last) else t
        val parsed = normalized.toBigDecimalOrNull() ?: return null
        val bd = if (negative) parsed.negate() else parsed
        if (!allowZeroOrNegative && bd.signum() <= 0) return null
        return runCatching {
            bd.movePointRight(digits(code)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        }.getOrNull()
    }
}

/**
 * Appends a keypad key to an amount being typed. Max 2 decimals and 9 integer digits per number.
 * '+' and '-' start the next number of a sum; '=' replaces the sum with its result.
 */
fun keypadInput(current: String, key: Char, decimalSep: Char, maxDecimals: Int = 2): String {
    val ops = "+-"
    val lastOp = current.indexOfLast { it in ops }
    val term = current.substring(lastOp + 1)
    val hasSep = term.contains(decimalSep)
    return when {
        key == '<' -> current.dropLast(1)
        key in ops -> when {
            current.isEmpty() -> current
            current.last() in ops -> current.dropLast(1) + key
            current.last() == decimalSep -> current.dropLast(1) + key
            current.count { it in ops } >= 12 -> current
            else -> current + key
        }
        key == '=' -> {
            if (lastOp < 0) current
            else {
                val cents = Money.parse(current.replace(decimalSep, '.'), "", allowZeroOrNegative = true) ?: return current
                if (cents <= 0) return current
                sumText(cents, decimalSep, maxDecimals)
            }
        }
        key == decimalSep -> when {
            maxDecimals == 0 || hasSep -> current          // e.g. yen has no cents
            else -> (if (term.isEmpty()) current + "0" else current) + decimalSep
        }
        !key.isDigit() -> current
        hasSep && term.substringAfter(decimalSep).length >= maxDecimals -> current
        !hasSep && term.length >= 9 -> current
        term == "0" -> current.dropLast(1) + key
        else -> current + key
    }
}

/** The result of a keypad sum, written back as keypad text ("57,5"). */
private fun sumText(units: Long, sep: Char, maxDecimals: Int): String {
    // Money.parse with an empty code uses 2 decimals
    val whole = units / 100
    val frac = units % 100
    if (maxDecimals == 0 || frac == 0L) return whole.toString()
    val f = frac.toString().padStart(2, '0').trimEnd('0')
    return "$whole$sep$f"
}
