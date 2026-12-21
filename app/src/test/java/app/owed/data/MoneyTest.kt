package app.owed.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class MoneyTest {
    @Test fun parsesBothDecimalSeparators() {
        assertEquals(1250L, Money.parse("12,50", "EUR"))
        assertEquals(1250L, Money.parse("12.50", "EUR"))
        assertEquals(123450L, Money.parse("1.234,50", "EUR"))
        assertEquals(123400L, Money.parse("1234", "EUR"))
        assertEquals(10L, Money.parse("0,10", "EUR"))
    }

    @Test fun rejectsInvalidAndNonPositive() {
        assertNull(Money.parse("", "EUR"))
        assertNull(Money.parse("abc", "EUR"))
        assertNull(Money.parse("0", "EUR"))
        assertNull(Money.parse("-5", "EUR"))
        assertNull(Money.parse("1e5", "EUR"))
    }

    @Test fun startingBalanceMayBeZeroOrNegative() {
        assertEquals(0L, Money.parse("0", "EUR", allowZeroOrNegative = true))
        assertEquals(-3000L, Money.parse("-30", "EUR", allowZeroOrNegative = true))
    }

    @Test fun noFloatingPointDrift() {
        // 0.1 + 0.2 style errors cannot happen with integer cents
        val sum = Money.parse("0.10", "EUR")!! + Money.parse("0.20", "EUR")!!
        assertEquals(30L, sum)
    }

    @Test fun formatsPerLocale() {
        val el = Money.format(138500, "EUR", Locale.forLanguageTag("el-GR"))
        assertEquals(true, el.contains("1.385,00"))
        val en = Money.format(138500, "EUR", Locale.forLanguageTag("en-IE"))
        assertEquals(true, en.contains("1,385.00"))
    }

    @Test fun plainRoundTrips() {
        assertEquals("12.5", Money.plain(1250, "EUR"))
        assertEquals(1250L, Money.parse(Money.plain(1250, "EUR"), "EUR"))
    }

    @Test fun keypadTyping() {
        fun type(keys: String, sep: Char = ','): String = keys.fold("") { acc, k -> keypadInput(acc, k, sep) }
        assertEquals("12,5", type("12,5"))
        assertEquals("0,5", type(",5"))
        assertEquals("12,34", type("12,345"))      // max 2 decimals
        assertEquals("7", type("07"))              // no leading zero
        assertEquals("12", type("12,,"+"<"))       // one separator, backspace removes it
        assertEquals("123456789", type("1234567890")) // max 9 digits
        assertEquals("1.5", type("1.5", '.'))
        assertEquals(1250L, Money.parse(type("12,5"), "EUR"))
        assertEquals(150L, Money.parse(type("1.5", '.'), "EUR"))
    }

    @Test fun arabicAndOtherScriptsParse() {
        assertEquals(1250L, Money.parse("12\u066B50", "EUR"))          // Arabic decimal mark
        assertEquals(1250L, Money.parse("\u0661\u0662,\u0665", "EUR")) // Arabic-Indic digits
        assertEquals(990L, Money.parse("\u0669.\u0669", "EUR"))
    }

    @Test fun keypadForCurrenciesWithoutCents() {
        fun type(keys: String): String = keys.fold("") { acc, k -> keypadInput(acc, k, ',', maxDecimals = 0) }
        assertEquals("125", type("12,5"))   // yen: the decimal key does nothing
        assertEquals(125L, Money.parse("125", "JPY"))
        assertEquals(0, Money.digits("JPY"))
    }
}
