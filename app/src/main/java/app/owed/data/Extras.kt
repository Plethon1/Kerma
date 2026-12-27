package app.owed.data

import java.time.LocalDate
import kotlin.math.abs

// ---------------------------------------------------------------- money owed inside groups

/**
 * One amount inside a group that involves you and has not been moved to your own lists yet:
 * [theyOweMe] = this member owes you (shows in Who Owes Me), otherwise you owe them (I Owe).
 */
data class GroupOwe(
    val groupId: Long,
    val groupName: String,
    val memberId: Long,
    val name: String,
    val cents: Long,
    val currency: String,
    val theyOweMe: Boolean,
    val transfer: Transfer,
)

/** Every open amount between you and someone in your groups (the fewest-payments plan). */
fun groupOwes(groups: List<GroupUi>): List<GroupOwe> = groups.flatMap { g ->
    val me = g.me ?: return@flatMap emptyList()
    g.transfers.mapNotNull { t ->
        when (me.id) {
            t.to -> GroupOwe(g.group.id, g.group.name, t.from, g.name(t.from), t.cents, g.group.currency, true, t)
            t.from -> GroupOwe(g.group.id, g.group.name, t.to, g.name(t.to), t.cents, g.group.currency, false, t)
            else -> null
        }
    }
}

/** The totals with group amounts included: what you are owed and what you owe, everywhere. */
fun Summary.withGroups(owes: List<GroupOwe>): Summary {
    if (owes.isEmpty()) return this
    val rec = receivable.toMutableMap(); val pay = payable.toMutableMap(); val n = net.toMutableMap()
    owes.forEach { o ->
        if (o.theyOweMe) { rec.merge(o.currency, o.cents, Long::plus); n.merge(o.currency, o.cents, Long::plus) }
        else { pay.merge(o.currency, o.cents, Long::plus); n.merge(o.currency, -o.cents, Long::plus) }
    }
    return copy(receivable = rec.filterValues { it != 0L }, payable = pay.filterValues { it != 0L }, net = n.filterValues { it != 0L })
}

// ---------------------------------------------------------------- forecast

/** What your balance will do over the next [days]: one point per day, from today. */
data class Forecast(
    val currency: String,
    val days: Int,
    val points: List<Pair<Long, Long>>,
    val incoming: Long,
    val outgoing: Long,
) {
    val start: Long get() = points.first().second
    val end: Long get() = points.last().second
    val lowest: Pair<Long, Long> get() = points.minBy { it.second }
}

/**
 * Today's balance plus what is already planned: scheduled and repeating income and expenses, and
 * open debts with a deadline in the window (money owed to you comes in, money you owe goes out).
 * Only [currency]; nothing is guessed.
 */
fun forecast(
    cashToday: Long,
    txns: List<Txn>,
    debts: List<Debt>,
    payments: List<Payment>,
    today: Long,
    days: Int,
    currency: String,
): Forecast {
    val until = today + days
    val delta = LongArray(days + 1)
    var inSum = 0L; var outSum = 0L
    fun add(day: Long, cents: Long) {
        if (day <= today || day > until) return
        delta[(day - today).toInt()] += cents
        if (cents > 0) inSum += cents else outSum -= cents
    }
    txns.filter { it.currency == currency }.forEach { t ->
        val sign = if (t.isIncome) 1 else -1
        add(t.date, sign * t.amountCents)
        // a repeating series: its next dates within the window
        if (t.repeat != 0) {
            var d = Repeat.next(t.date, t.repeat); var guard = 0
            while (d <= until && guard < 400) { add(d, sign * t.amountCents); d = Repeat.next(d, t.repeat); guard++ }
        }
    }
    val paid = payments.groupBy { it.debtId }.mapValues { (_, v) -> v.sumOf { it.amountCents } }
    debts.filter { it.currency == currency }.forEach { d ->
        val due = d.dueDate ?: return@forEach
        val left = d.amountCents - (paid[d.id] ?: 0L)
        if (left > 0) add(due, if (d.theyOweMe) left else -left)
    }
    var bal = cashToday
    val points = (0..days).map { i -> bal += delta[i]; (today + i) to bal }
    return Forecast(currency, days, points, inSum, outSum)
}

// ---------------------------------------------------------------- budgets

/** Settings key of a monthly budget for one category in one book. */
fun budgetKey(book: Int, category: String) = "budget:$book:$category"

/** Spent this month (up to today) in [category], in [currency]. */
fun monthSpent(txns: List<Txn>, category: String, currency: String, today: Long): Long {
    val first = LocalDate.ofEpochDay(today).withDayOfMonth(1).toEpochDay()
    return txns.filter { !it.isIncome && it.category == category && it.currency == currency && it.date in first..today }.sumOf { it.amountCents }
}

/** Which budget line was just crossed by adding [added]: 100, 80, or 0 for none. */
fun budgetCrossed(budget: Long, before: Long, added: Long): Int {
    if (budget <= 0) return 0
    val after = before + added
    return when {
        before < budget && after >= budget -> 100
        before * 10 < budget * 8 && after * 10 >= budget * 8 -> 80
        else -> 0
    }
}

// ---------------------------------------------------------------- unusual amounts

/**
 * True when [cents] is far above what you usually enter (an extra zero, a slip of the finger):
 * ten times your typical amount, or very large when there is no history yet.
 */
fun isUnusual(cents: Long, history: List<Long>): Boolean {
    val h = history.filter { it > 0 }
    if (h.size < 3) return cents >= 10_000_00
    val typical = h.sorted()[h.size / 2]
    return cents >= 100_00 && cents >= typical * 10
}

// ---------------------------------------------------------------- tags and search

/** "trip, Client A ,trip" → ["trip", "Client A"] (trimmed, no duplicates, case kept). */
fun parseTags(text: String): List<String> =
    text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

fun allTags(debts: List<Debt>, txns: List<Txn>): List<String> {
    val all = debts.flatMap { parseTags(it.tags) } + txns.flatMap { parseTags(it.tags) }
    val first = LinkedHashMap<String, String>(); val count = HashMap<String, Int>()
    all.forEach { t -> val k = t.lowercase(); first.putIfAbsent(k, t); count[k] = (count[k] ?: 0) + 1 }
    return first.keys.sortedByDescending { count[it] }.map { first.getValue(it) }
}

/** Case- and accent-insensitive "contains": "maria" finds "María" and "MARIA", "μαρια" finds "Μαρία". */
fun matches(text: String, query: String): Boolean {
    if (query.isBlank()) return false
    fun fold(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    return fold(text).contains(fold(query.trim()))
}

// ---------------------------------------------------------------- accountant export

/** One line of the ledger: a dated money event, signed from your point of view. */
data class LedgerRow(val day: Long, val type: String, val who: String, val what: String, val cents: Long, val currency: String, val tags: String, val note: String)

/** Quotes a CSV field when needed (RFC 4180). */
fun csvField(s: String): String = if (s.any { it == ',' || it == '"' || it == '\n' || it == ';' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

/** Plain amount for spreadsheets: "-1234.50" (dot decimal, no grouping), whatever the language. */
fun csvAmount(cents: Long, currency: String): String {
    val d = Money.digits(currency)
    if (d == 0) return cents.toString()
    val p = Math.pow(10.0, d.toDouble()).toLong()
    val sign = if (cents < 0) "-" else ""
    return sign + (abs(cents) / p).toString() + "." + (abs(cents) % p).toString().padStart(d, '0')
}

fun ledgerCsv(header: List<String>, rows: List<LedgerRow>): String = buildString {
    append(header.joinToString(",") { csvField(it) }).append("\r\n")
    rows.sortedBy { it.day }.forEach { r ->
        append(listOf(LocalDate.ofEpochDay(r.day).toString(), r.type, r.who, r.what, csvAmount(r.cents, r.currency), r.currency, r.tags, r.note)
            .joinToString(",") { csvField(it) }).append("\r\n")
    }
}
