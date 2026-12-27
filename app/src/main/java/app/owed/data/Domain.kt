package app.owed.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/*
 * Pure accounting logic: no Android imports, so it is covered by plain JVM unit tests.
 *
 * Ledger rules (all amounts are integer cents, per currency, never floats):
 *   cash        = starting balance + income − expenses
 *                 + repayments received − repayments made
 *                 − cash lent out + cash borrowed in      (only debts with cashMoved = true)
 *   receivable  = what people still owe me (remaining, not yet received)
 *   payable     = what I still owe (remaining)
 *   incoming    = income dated in the future (not available until that day)
 *   outgoing    = expenses dated in the future (not deducted until that day)
 *   net         = cash + receivable + incoming − payable − outgoing
 * Repayments move value from "receivable" to "cash", so net position never changes
 * and they are never counted as income.
 */

/** Ordered by severity: the higher the rank, the more attention it needs. */
enum class DebtStatus(val rank: Int) { SETTLED(0), OPEN(1), DUE_SOON(2), OVERDUE(3) }

enum class Reliability { GOOD, SOMETIMES_LATE, OFTEN_LATE }

enum class PersonFilter { ALL, ACTIVE, PARTIAL, PAID }

enum class PersonSort { OUTSTANDING, AMOUNT, DATE }

/** How many days before the deadline an entry turns orange. */
const val DUE_SOON_DAYS = 3

const val DEFAULT_CURRENCY = "EUR"

typealias Amounts = Map<String, Long>

private fun MutableMap<String, Long>.add(currency: String, cents: Long) {
    this[currency] = (this[currency] ?: 0L) + cents
}

private fun MutableMap<String, Long>.nonZero(): Amounts = filterValues { it != 0L }

fun sumMaps(maps: List<Amounts>): Amounts {
    val out = mutableMapOf<String, Long>()
    maps.forEach { m -> m.forEach { (k, v) -> out.add(k, v) } }
    return out.nonZero()
}

fun millisToEpochDay(millis: Long): Long =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

/** Noon local time of a day: a stable timestamp for a date picked by the user. */
fun epochDayToMillis(day: Long): Long =
    LocalDate.ofEpochDay(day).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

// ---------------------------------------------------------------- validation

object Rules {
    /** A repayment must be positive and may never exceed what is still owed. */
    fun canAddPayment(debtAmount: Long, alreadyPaid: Long, newCents: Long): Boolean =
        newCents > 0 && alreadyPaid + newCents <= debtAmount

    /** Editing a repayment: the other repayments plus the new value may not exceed the debt. */
    fun canEditPayment(debtAmount: Long, paidByOthers: Long, newCents: Long): Boolean =
        newCents > 0 && paidByOthers + newCents <= debtAmount

    /** A debt cannot be edited below what has already been repaid. */
    fun canEditDebtAmount(newAmount: Long, alreadyPaid: Long): Boolean =
        newAmount > 0 && newAmount >= alreadyPaid
}

// ---------------------------------------------------------------- debts & people

data class DebtUi(
    val debt: Debt,
    val payments: List<Payment>,
    val paid: Long,
    val status: DebtStatus,
    /** Days until the due date (negative = overdue), null = no due date. */
    val daysToDue: Long?,
    val settledLate: Boolean,
) {
    val remaining: Long get() = (debt.amountCents - paid).coerceAtLeast(0)
    val isPartial: Boolean get() = paid > 0 && status != DebtStatus.SETTLED
    val progress: Float
        get() = if (debt.amountCents <= 0) 1f else (paid.toFloat() / debt.amountCents).coerceIn(0f, 1f)
}

fun buildDebt(d: Debt, payments: List<Payment>, todayDay: Long): DebtUi {
    val ps = payments.sortedBy { it.paidAt }
    val paid = ps.sumOf { it.amountCents }
    val days = d.dueDate?.let { it - todayDay }
    val settled = paid >= d.amountCents
    val status = when {
        settled -> DebtStatus.SETTLED
        days == null -> DebtStatus.OPEN
        days < 0 -> DebtStatus.OVERDUE
        days <= DUE_SOON_DAYS -> DebtStatus.DUE_SOON
        else -> DebtStatus.OPEN
    }
    val settledLate = settled && d.dueDate != null &&
        (ps.lastOrNull()?.let { millisToEpochDay(it.paidAt) > d.dueDate } == true)
    return DebtUi(d, ps, paid, status, days, settledLate)
}

/** One person seen from one direction (what they owe me, or what I owe them). */
data class PersonUi(val person: Person, val debts: List<DebtUi>, val theyOweMe: Boolean) {
    val open: List<DebtUi> = debts.filter { it.status != DebtStatus.SETTLED }

    /** The worst status among this person's open entries. */
    val status: DebtStatus = open.maxByOrNull { it.status.rank }?.status ?: DebtStatus.SETTLED

    val original: Amounts = debts.groupBy { it.debt.currency }
        .mapValues { (_, v) -> v.sumOf { it.debt.amountCents } }
    val repaid: Amounts = debts.groupBy { it.debt.currency }
        .mapValues { (_, v) -> v.sumOf { it.paid } }.filterValues { it > 0 }
    val remaining: Amounts = open.groupBy { it.debt.currency }
        .mapValues { (_, v) -> v.sumOf { it.remaining } }.filterValues { it > 0 }

    val originalTotal: Long = debts.sumOf { it.debt.amountCents }
    val remainingTotal: Long = open.sumOf { it.remaining }

    /** Most recent activity: a debt date or a repayment. */
    val lastDate: Long = debts.maxOfOrNull { d ->
        maxOf(d.debt.createdAt, d.payments.maxOfOrNull { it.paidAt } ?: 0L)
    } ?: person.createdAt

    val hasPartial: Boolean = open.any { it.isPartial }

    /** The open entry with a deadline that is closest (or most overdue). */
    val nearestDue: DebtUi? = open.filter { it.daysToDue != null }.minByOrNull { it.daysToDue!! }

    /** Only for money owed to me that had a deadline. */
    val reliability: Reliability? = run {
        if (!theyOweMe) return@run null
        val dated = debts.filter { it.debt.dueDate != null }
        if (dated.isEmpty()) return@run null
        when (dated.count { it.status == DebtStatus.OVERDUE || it.settledLate }) {
            0 -> Reliability.GOOD
            1 -> Reliability.SOMETIMES_LATE
            else -> Reliability.OFTEN_LATE
        }
    }

    fun matches(filter: PersonFilter): Boolean = when (filter) {
        PersonFilter.ALL -> true
        PersonFilter.ACTIVE -> open.isNotEmpty()
        PersonFilter.PARTIAL -> hasPartial
        PersonFilter.PAID -> open.isEmpty()
    }
}

/** People that have at least one debt in the given direction. */
fun buildPeople(
    people: List<Person>,
    debts: List<Debt>,
    payments: List<Payment>,
    today: LocalDate,
    theyOweMe: Boolean,
): List<PersonUi> {
    val todayDay = today.toEpochDay()
    val paymentsByDebt = payments.groupBy { it.debtId }
    val debtsByPerson = debts.filter { it.theyOweMe == theyOweMe }.groupBy { it.personId }
    return people.mapNotNull { person ->
        val items = debtsByPerson[person.id] ?: return@mapNotNull null
        val ui = items.map { buildDebt(it, paymentsByDebt[it.id].orEmpty(), todayDay) }
            .sortedWith(
                compareByDescending<DebtUi> { it.status.rank }
                    .thenBy { it.debt.dueDate ?: Long.MAX_VALUE }
                    .thenByDescending { it.debt.createdAt }
            )
        PersonUi(person, ui, theyOweMe)
    }
}

fun List<PersonUi>.query(search: String, filter: PersonFilter, sort: PersonSort): List<PersonUi> {
    val q = search.trim()
    return filter { (q.isEmpty() || it.person.name.contains(q, ignoreCase = true)) && it.matches(filter) }
        .sortedWith(
            when (sort) {
                PersonSort.OUTSTANDING -> compareByDescending<PersonUi> { it.remainingTotal }
                    .thenByDescending { it.status.rank }
                PersonSort.AMOUNT -> compareByDescending { it.originalTotal }
                PersonSort.DATE -> compareByDescending { it.lastDate }
            }.thenBy { it.person.name.lowercase() }
        )
}

// ---------------------------------------------------------------- ledger summary

data class Summary(
    /** Money actually available. */
    val cash: Amounts,
    /** Earned income only (repayments excluded). */
    val income: Amounts,
    val expenses: Amounts,
    /** Still owed to me, not yet received. */
    val receivable: Amounts,
    /** Still owed by me. */
    val payable: Amounts,
    /** Future-dated income: expected, not yet available. */
    val incoming: Amounts,
    /** Future-dated expenses: planned, not yet deducted. */
    val outgoing: Amounts,
    val net: Amounts,
)

fun summarize(
    openingCents: Long,
    debts: List<Debt>,
    payments: List<Payment>,
    txns: List<Txn>,
    /** Epoch day of today. Anything dated after it is pending. Default: everything counts. */
    today: Long = Long.MAX_VALUE,
    openingCurrency: String = DEFAULT_CURRENCY,
): Summary {
    val cash = mutableMapOf<String, Long>()
    val income = mutableMapOf<String, Long>()
    val expenses = mutableMapOf<String, Long>()
    val receivable = mutableMapOf<String, Long>()
    val payable = mutableMapOf<String, Long>()
    val incoming = mutableMapOf<String, Long>()
    val outgoing = mutableMapOf<String, Long>()

    cash.add(openingCurrency, openingCents)

    txns.forEach {
        val future = it.date > today
        when {
            it.isIncome && future -> incoming.add(it.currency, it.amountCents)
            it.isIncome -> { income.add(it.currency, it.amountCents); cash.add(it.currency, it.amountCents) }
            future -> outgoing.add(it.currency, it.amountCents)
            else -> { expenses.add(it.currency, it.amountCents); cash.add(it.currency, -it.amountCents) }
        }
    }

    val debtById = debts.associateBy { it.id }
    val paidByDebt = mutableMapOf<Long, Long>()
    payments.forEach { p ->
        val d = debtById[p.debtId] ?: return@forEach
        paidByDebt[d.id] = (paidByDebt[d.id] ?: 0L) + p.amountCents
        cash.add(d.currency, if (d.theyOweMe) p.amountCents else -p.amountCents)
    }

    debts.forEach { d ->
        if (d.cashMoved) {
            val future = today != Long.MAX_VALUE && millisToEpochDay(d.createdAt) > today
            when {
                future && d.theyOweMe -> outgoing.add(d.currency, d.amountCents)   // will lend later
                future -> incoming.add(d.currency, d.amountCents)                  // will borrow later
                else -> cash.add(d.currency, if (d.theyOweMe) -d.amountCents else d.amountCents)
            }
        }
        val left = (d.amountCents - (paidByDebt[d.id] ?: 0L)).coerceAtLeast(0)
        if (d.theyOweMe) receivable.add(d.currency, left) else payable.add(d.currency, left)
    }

    val net = mutableMapOf<String, Long>()
    cash.forEach { (k, v) -> net.add(k, v) }
    receivable.forEach { (k, v) -> net.add(k, v) }
    incoming.forEach { (k, v) -> net.add(k, v) }
    payable.forEach { (k, v) -> net.add(k, -v) }
    outgoing.forEach { (k, v) -> net.add(k, -v) }

    return Summary(
        cash = cash.nonZero(),
        income = income.nonZero(),
        expenses = expenses.nonZero(),
        receivable = receivable.nonZero(),
        payable = payable.nonZero(),
        incoming = incoming.nonZero(),
        outgoing = outgoing.nonZero(),
        net = net.nonZero(),
    )
}

// ---------------------------------------------------------------- activity feed

enum class FeedType(val cashSign: Int) {
    INCOME(1), EXPENSE(-1),
    REPAID_TO_ME(1), I_REPAID(-1),
    LENT(-1), BORROWED(1),
    NEW_RECEIVABLE(0), NEW_PAYABLE(0),
}

data class FeedItem(
    val key: String,
    val type: FeedType,
    val cents: Long,
    val currency: String,
    /** Epoch day, for grouping by month. */
    val day: Long,
    /** Tie-breaker within a day. */
    val at: Long,
    /** Debt title or transaction note. */
    val title: String,
    val personName: String? = null,
    val personId: Long? = null,
    val txn: Txn? = null,
    /** Dated in the future: shown as scheduled, not yet in the balance. */
    val pending: Boolean = false,
) {
    val movesCash: Boolean get() = type.cashSign != 0
}

/** Everything that happened, newest first. */
fun buildFeed(
    people: List<Person>,
    debts: List<Debt>,
    payments: List<Payment>,
    txns: List<Txn>,
    today: Long = Long.MAX_VALUE,
): List<FeedItem> {
    val names = people.associate { it.id to it.name }
    val debtById = debts.associateBy { it.id }
    val out = ArrayList<FeedItem>(txns.size + debts.size + payments.size)

    txns.forEach {
        out += FeedItem(
            key = "t${it.id}",
            type = if (it.isIncome) FeedType.INCOME else FeedType.EXPENSE,
            cents = it.amountCents, currency = it.currency,
            day = it.date, at = it.createdAt,
            title = it.note, txn = it,
            pending = it.date > today,
        )
    }
    debts.forEach { d ->
        out += FeedItem(
            key = "d${d.id}",
            type = when {
                d.theyOweMe && d.cashMoved -> FeedType.LENT
                d.theyOweMe -> FeedType.NEW_RECEIVABLE
                d.cashMoved -> FeedType.BORROWED
                else -> FeedType.NEW_PAYABLE
            },
            cents = d.amountCents, currency = d.currency,
            day = millisToEpochDay(d.createdAt), at = d.createdAt,
            title = d.title, personName = names[d.personId], personId = d.personId,
            pending = d.cashMoved && millisToEpochDay(d.createdAt) > today,
        )
    }
    payments.forEach { p ->
        val d = debtById[p.debtId] ?: return@forEach
        out += FeedItem(
            key = "p${p.id}",
            type = if (d.theyOweMe) FeedType.REPAID_TO_ME else FeedType.I_REPAID,
            cents = p.amountCents, currency = d.currency,
            day = millisToEpochDay(p.paidAt), at = p.paidAt,
            title = d.title, personName = names[d.personId], personId = d.personId,
        )
    }
    return out.sortedWith(compareByDescending<FeedItem> { it.day }.thenByDescending { it.at })
}

data class MonthTotals(
    val income: Amounts,
    val expenses: Amounts,
    /** Scheduled (future-dated) income in this month. */
    val incoming: Amounts,
    /** Scheduled (future-dated) expenses in this month. */
    val outgoing: Amounts,
    /** Everything in the month, received or scheduled. */
    val net: Amounts,
)

fun monthTotals(txns: List<Txn>, month: YearMonth, today: Long = Long.MAX_VALUE): MonthTotals {
    val inMonth = txns.filter { YearMonth.from(LocalDate.ofEpochDay(it.date)) == month }
    val s = summarize(0, emptyList(), emptyList(), inMonth, today)
    val net = sumMaps(listOf(s.income, s.incoming, s.expenses.mapValues { -it.value }, s.outgoing.mapValues { -it.value }))
    return MonthTotals(s.income, s.expenses, s.incoming, s.outgoing, net)
}

/** Expenses (or income) per category for one month, in the month's main currency. */
data class Breakdown(val currency: String, val total: Long, val items: List<Pair<String, Long>>)

fun categoryBreakdown(txns: List<Txn>, month: YearMonth, kind: String = Txn.EXPENSE): Breakdown? {
    val list = txns.filter { it.kind == kind && YearMonth.from(LocalDate.ofEpochDay(it.date)) == month }
    if (list.isEmpty()) return null
    val currency = list.groupBy { it.currency }.maxBy { (_, v) -> v.sumOf { it.amountCents } }.key
    val inCur = list.filter { it.currency == currency }
    val items = inCur.groupBy { it.category }
        .map { (cat, v) -> cat to v.sumOf { it.amountCents } }
        .sortedByDescending { it.second }
    return Breakdown(currency, items.sumOf { it.second }, items)
}

/** Categories the user typed themselves, most recently used first. */
fun customCategories(txns: List<Txn>, kind: String): List<String> {
    val builtIn = Categories.forKind(kind).toSet() + Categories.income + Categories.expense
    return txns.filter { it.kind == kind && it.category.isNotBlank() && it.category !in builtIn }
        .sortedByDescending { it.createdAt }
        .map { it.category }
        .distinct()
}

fun FeedItem.inMonth(month: YearMonth): Boolean = YearMonth.from(LocalDate.ofEpochDay(day)) == month

// ---------------------------------------------------------------- categories

object Categories {
    val income = listOf("salary", "freelance", "business", "gift", "refund", "other_in")
    val expense = listOf(
        "food", "groceries", "transport", "housing", "bills",
        "shopping", "health", "entertainment", "other_out",
    )
    fun forKind(kind: String) = if (kind == Txn.INCOME) income else expense
}

// ---------------------------------------------------------------- repeating income / expenses

object Repeat {
    const val NONE = 0
    const val WEEKLY = 1
    const val MONTHLY = 2
    const val YEARLY = 3

    fun encode(kind: Int, anchorDay: Int): Int = if (kind == NONE) 0 else kind + 10 * anchorDay
    fun kind(code: Int): Int = code % 10
    fun anchor(code: Int): Int = code / 10

    /** The next date of a series, keeping the original day of month where the month allows it. */
    fun next(day: Long, code: Int): Long {
        val d = LocalDate.ofEpochDay(day)
        val anchor = anchor(code).takeIf { it in 1..31 } ?: d.dayOfMonth
        return when (kind(code)) {
            WEEKLY -> d.plusWeeks(1)
            MONTHLY -> {
                val ym = YearMonth.from(d).plusMonths(1)
                ym.atDay(minOf(anchor, ym.lengthOfMonth()))
            }
            YEARLY -> {
                val ym = YearMonth.of(d.year + 1, d.month)
                ym.atDay(minOf(anchor, ym.lengthOfMonth()))
            }
            else -> d
        }.toEpochDay()
    }
}

data class RollForward(val newTxns: List<Txn>, val clearRepeatIds: List<Long>)

/**
 * For each repeating entry whose date has arrived, creates the following entries up to the
 * first one in the future (which then carries the repeat), so there is always one "Upcoming".
 */
fun rollForward(txns: List<Txn>, today: Long, now: Long = System.currentTimeMillis()): RollForward {
    val created = ArrayList<Txn>()
    val cleared = ArrayList<Long>()
    txns.filter { it.repeat != Repeat.NONE && it.date <= today }.forEach { t ->
        var day = t.date
        var guard = 0
        do {
            day = Repeat.next(day, t.repeat)
            created += t.copy(id = 0, date = day, repeat = if (day > today) t.repeat else Repeat.NONE, createdAt = now + guard)
            guard++
        } while (day <= today && guard < 400)
        cleared += t.id
    }
    return RollForward(created, cleared)
}

// ---------------------------------------------------------------- reminders

enum class ReminderKind { I_OWE_OVERDUE, I_OWE_DUE, OWED_OVERDUE, OWED_DUE, I_OWE_NAG, OWED_NAG, EXPENSE_DUE, INCOME_DUE }

data class ReminderItem(
    val kind: ReminderKind,
    val name: String,
    val title: String,
    val cents: Long,
    val currency: String,
    /** Days until it's due (0 = today), or days late for overdue items. */
    val days: Int = 0,
    val personId: Long? = null,
)

/** What the user wants to hear about. Defaults: on the day and the day before. */
data class ReminderOptions(
    /** How many days ahead to remind: 0 = on the day, 1 = the day before, 3, 7... */
    val leadDays: Set<Int> = setOf(0, 1),
    val deadlines: Boolean = true,
    val scheduledMoney: Boolean = true,
    val latePayments: Boolean = true,
)

/** Overdue reminders don't nag every day: after 1, 3, 7 and 14 days, then monthly. */
private fun nagDay(daysLate: Long) = daysLate in setOf(1L, 3L, 7L, 14L) || (daysLate > 0 && daysLate % 30 == 0L)

/** What deserves a notification today. Empty list = stay quiet. */
fun reminderItems(
    people: List<Person>,
    debts: List<Debt>,
    payments: List<Payment>,
    txns: List<Txn>,
    today: Long,
    options: ReminderOptions = ReminderOptions(),
): List<ReminderItem> {
    val names = people.associate { it.id to it.name }
    val paid = payments.groupBy { it.debtId }.mapValues { (_, v) -> v.sumOf { it.amountCents } }
    val out = ArrayList<ReminderItem>()
    // "Remind me until it's paid" (per debt), on its own rhythm
    val nagged = HashSet<Long>()
    debts.forEach { d ->
        val left = d.amountCents - (paid[d.id] ?: 0L)
        if (left <= 0 || !nagToday(d, today)) return@forEach
        nagged += d.id
        val since = (today - millisToEpochDay(d.createdAt)).toInt()
        out += ReminderItem(if (d.theyOweMe) ReminderKind.OWED_NAG else ReminderKind.I_OWE_NAG, names[d.personId].orEmpty(), d.title, left, d.currency, since, d.personId)
    }
    debts.forEach { d ->
        if (d.id in nagged || d.remindLead == RemindLead.OFF) return@forEach
        val due = d.dueDate ?: return@forEach
        val left = d.amountCents - (paid[d.id] ?: 0L)
        if (left <= 0) return@forEach
        val days = due - today
        // a debt with its own reminder: that many days before, on the day, and late reminders after
        val own = d.remindLead >= 0
        val ahead = if (own) days == 0L || days == d.remindLead.toLong() else options.deadlines && days.toInt() in options.leadDays
        val kind = when {
            days >= 0 && ahead ->
                if (d.theyOweMe) ReminderKind.OWED_DUE else ReminderKind.I_OWE_DUE
            days < 0 && (own || options.latePayments) && nagDay(-days) ->
                if (d.theyOweMe) ReminderKind.OWED_OVERDUE else ReminderKind.I_OWE_OVERDUE
            else -> null
        } ?: return@forEach
        out += ReminderItem(kind, names[d.personId].orEmpty(), d.title, left, d.currency, kotlin.math.abs(days).toInt(), d.personId)
    }
    // Scheduled and repeating income / expenses: ahead of time, and on the day they become real
    // (but not for something you just added for today).
    if (options.scheduledMoney) {
        txns.forEach { t ->
            val days = t.date - today
            if (days < 0 || days.toInt() !in options.leadDays) return@forEach
            if (days == 0L && millisToEpochDay(t.createdAt) >= today) return@forEach
            out += ReminderItem(
                if (t.isIncome) ReminderKind.INCOME_DUE else ReminderKind.EXPENSE_DUE,
                "", t.note.ifBlank { t.category }, t.amountCents, t.currency, days.toInt(),
            )
        }
    }
    return out.sortedWith(compareBy<ReminderItem> { it.kind.ordinal }.thenBy { it.days })
}

// ---------------------------------------------------------------- balance report (tap on the balance)

enum class FlowKind { INCOME, EXPENSE, LENT, BORROWED, REPAID_TO_ME, I_REPAID }

/** One real cash movement in the home currency (scheduled ones are not included until their day). */
data class CashEvent(val day: Long, val cents: Long, val kind: FlowKind, val category: String? = null)

data class BalanceReport(
    val currency: String,
    val fromDay: Long,
    val toDay: Long,
    /** Balance at the start of the period. */
    val start: Long,
    /** Balance today. */
    val end: Long,
    /** Totals per kind in the period (always positive numbers). */
    val flows: Map<FlowKind, Long>,
    /** One point per day: (epoch day, balance at the end of that day). */
    val series: List<Pair<Long, Long>>,
    val incomeByCategory: List<Pair<String, Long>>,
    val expenseByCategory: List<Pair<String, Long>>,
    /** True if some entries are in other currencies (left out of this report). */
    val otherCurrencies: Boolean,
) {
    val change: Long get() = end - start
}

fun cashEvents(debts: List<Debt>, payments: List<Payment>, txns: List<Txn>, currency: String, today: Long): List<CashEvent> {
    val out = ArrayList<CashEvent>()
    txns.filter { it.currency == currency && it.date <= today }.forEach {
        out += if (it.isIncome) CashEvent(it.date, it.amountCents, FlowKind.INCOME, it.category)
        else CashEvent(it.date, -it.amountCents, FlowKind.EXPENSE, it.category)
    }
    val byId = debts.associateBy { it.id }
    debts.filter { it.currency == currency && it.cashMoved }.forEach { d ->
        val day = millisToEpochDay(d.createdAt)
        if (day <= today) {
            out += if (d.theyOweMe) CashEvent(day, -d.amountCents, FlowKind.LENT)
            else CashEvent(day, d.amountCents, FlowKind.BORROWED)
        }
    }
    payments.forEach { p ->
        val d = byId[p.debtId] ?: return@forEach
        if (d.currency != currency) return@forEach
        val day = millisToEpochDay(p.paidAt)
        if (day <= today) {
            out += if (d.theyOweMe) CashEvent(day, p.amountCents, FlowKind.REPAID_TO_ME)
            else CashEvent(day, -p.amountCents, FlowKind.I_REPAID)
        }
    }
    return out.sortedBy { it.day }
}

/**
 * How the balance got where it is. [fromDay] null = since the very first entry.
 * start + Σ(period flows, signed) == end, always.
 */
fun balanceReport(
    openingCents: Long,
    debts: List<Debt>,
    payments: List<Payment>,
    txns: List<Txn>,
    currency: String,
    today: Long,
    fromDay: Long?,
    maxPoints: Int = 400,
): BalanceReport {
    val events = cashEvents(debts, payments, txns, currency, today)
    val first = events.firstOrNull()?.day ?: today
    val from = (fromDay ?: first).coerceAtMost(today)
    val start = openingCents + events.filter { it.day < from }.sumOf { it.cents }
    val inPeriod = events.filter { it.day >= from }
    val end = start + inPeriod.sumOf { it.cents }

    val flows = FlowKind.entries.associateWith { k -> kotlin.math.abs(inPeriod.filter { it.kind == k }.sumOf { it.cents }) }
        .filterValues { it != 0L }

    // Daily balance curve (thinned out evenly for very long periods)
    val perDay = inPeriod.groupBy { it.day }.mapValues { (_, v) -> v.sumOf { it.cents } }
    val days = (today - from + 1).coerceAtLeast(1)
    val step = ((days + maxPoints - 1) / maxPoints).coerceAtLeast(1)
    val series = ArrayList<Pair<Long, Long>>()
    var bal = start
    var d = from
    while (d <= today) {
        bal += perDay[d] ?: 0L
        if ((d - from) % step == 0L || d == today) series += d to bal
        d++
    }

    fun byCat(kind: FlowKind) = inPeriod.filter { it.kind == kind }
        .groupBy { it.category.orEmpty() }
        .map { (cat, v) -> cat to kotlin.math.abs(v.sumOf { it.cents }) }
        .sortedByDescending { it.second }

    val other = txns.any { it.currency != currency } || debts.any { it.currency != currency }
    return BalanceReport(currency, from, today, start, end, flows, series, byCat(FlowKind.INCOME), byCat(FlowKind.EXPENSE), other)
}

/**
 * Money lent, borrowed and paid back in one month, per currency (always positive numbers).
 * Only real movements up to [today]. This moves the balance but is never income or spending.
 */
fun monthLending(debts: List<Debt>, payments: List<Payment>, month: YearMonth, today: Long): Map<FlowKind, Amounts> {
    val out = LinkedHashMap<FlowKind, MutableMap<String, Long>>()
    debts.map { it.currency }.distinct().forEach { cur ->
        cashEvents(debts, payments, emptyList(), cur, today)
            .filter { YearMonth.from(LocalDate.ofEpochDay(it.day)) == month }
            .forEach { e ->
                val m = out.getOrPut(e.kind) { LinkedHashMap() }
                m[cur] = (m[cur] ?: 0L) + kotlin.math.abs(e.cents)
            }
    }
    return out.mapValues { (_, m) -> m.filterValues { it != 0L } }.filterValues { it.isNotEmpty() }
}

/** How much the balance actually moved in a month: income − expenses ± lending (scheduled entries excluded). */
fun monthBalanceChange(totals: MonthTotals, lending: Map<FlowKind, Amounts>): Amounts {
    fun neg(a: Amounts?) = a.orEmpty().mapValues { -it.value }
    return sumMaps(listOf(
        totals.income, neg(totals.expenses),
        neg(lending[FlowKind.LENT]), lending[FlowKind.REPAID_TO_ME].orEmpty(),
        lending[FlowKind.BORROWED].orEmpty(), neg(lending[FlowKind.I_REPAID]),
    ))
}
