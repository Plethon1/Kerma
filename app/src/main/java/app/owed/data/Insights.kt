package app.owed.data

import kotlin.math.max

// ---------------------------------------------------------------- one person, both directions

/** Everything you have done with one person, both ways, all time. Amounts are per currency. */
data class PersonStats(
    val lent: Amounts,
    val borrowed: Amounts,
    val repaidToMe: Amounts,
    val repaidByMe: Amounts,
    /** Still open right now. */
    val owedToMe: Amounts,
    val iOwe: Amounts,
    /** owedToMe − iOwe; positive = they owe you overall. Zero currencies are left out. */
    val net: Amounts,
    val loans: Int,
    val settledCount: Int,
    /** Average days from a debt to its last repayment, over settled debts. */
    val avgDaysToRepay: Int?,
    /** Debts with a deadline, and how many of them were (or still are) on time. */
    val withDeadline: Int,
    val onTime: Int,
    /** The longest a debt went past its deadline, in days. */
    val longestDelay: Int?,
    val lastActivity: Long?,
    /** In [chartCurrency]: what they owed you minus what you owed them, after each event (millis, cents). */
    val chart: List<Pair<Long, Long>>,
    val chartCurrency: String?,
) {
    /** Both directions are open with the same currency, so they can cancel out. */
    val canOffset: Boolean get() = owedToMe.keys.any { (owedToMe[it] ?: 0) > 0 && (iOwe[it] ?: 0) > 0 }
}

fun personStats(personId: Long, debts: List<Debt>, payments: List<Payment>, today: Long): PersonStats {
    val mine = debts.filter { it.personId == personId }
    val byDebt = payments.groupBy { it.debtId }
    fun sum(list: List<Debt>, f: (Debt) -> Long) = list.groupBy { it.currency }.mapValues { (_, v) -> v.sumOf(f) }.filterValues { it > 0 }
    fun paid(d: Debt) = byDebt[d.id].orEmpty().sumOf { it.amountCents }
    val give = mine.filter { it.theyOweMe }
    val take = mine.filter { !it.theyOweMe }
    val owedToMe = sum(give) { max(0, it.amountCents - paid(it)) }
    val iOwe = sum(take) { max(0, it.amountCents - paid(it)) }
    val net = (owedToMe.keys + iOwe.keys).associateWith { (owedToMe[it] ?: 0) - (iOwe[it] ?: 0) }.filterValues { it != 0L }

    val settled = mine.filter { paid(it) >= it.amountCents }
    val repayDays = settled.mapNotNull { d ->
        val last = byDebt[d.id]?.maxOfOrNull { it.paidAt } ?: return@mapNotNull null
        max(0L, millisToEpochDay(last) - millisToEpochDay(d.createdAt)).toInt()
    }
    var onTime = 0
    var longest: Int? = null
    val dated = mine.filter { it.dueDate != null }
    dated.forEach { d ->
        val due = d.dueDate!!
        val end = if (paid(d) >= d.amountCents) byDebt[d.id]?.maxOfOrNull { millisToEpochDay(it.paidAt) } ?: today else today
        val late = (end - due).toInt()
        if (late <= 0) onTime++ else longest = max(longest ?: 0, late)
    }
    val last = (mine.map { it.createdAt } + mine.flatMap { byDebt[it.id].orEmpty() }.map { it.paidAt }).maxOrNull()

    // Chart in the currency used most with this person
    val cur = mine.groupBy { it.currency }.maxByOrNull { it.value.size }?.key
    val events = ArrayList<Pair<Long, Long>>()
    mine.filter { it.currency == cur }.forEach { d ->
        val sign = if (d.theyOweMe) 1 else -1
        events += d.createdAt to sign * d.amountCents
        byDebt[d.id].orEmpty().forEach { events += it.paidAt to -sign * it.amountCents }
    }
    var run = 0L
    val chart = events.sortedBy { it.first }.map { (t, c) -> run += c; t to run }

    return PersonStats(
        lent = sum(give) { it.amountCents },
        borrowed = sum(take) { it.amountCents },
        repaidToMe = sum(give) { minOf(paid(it), it.amountCents) },
        repaidByMe = sum(take) { minOf(paid(it), it.amountCents) },
        owedToMe = owedToMe,
        iOwe = iOwe,
        net = net,
        loans = mine.size,
        settledCount = settled.size,
        avgDaysToRepay = repayDays.takeIf { it.isNotEmpty() }?.average()?.toInt(),
        withDeadline = dated.size,
        onTime = onTime,
        longestDelay = longest,
        lastActivity = last,
        chart = chart,
        chartCurrency = cur,
    )
}

/**
 * Offsetting: when you owe each other in the same currency, the smaller side is paid off on both
 * sides at once (two repayments of the same amount, oldest debts first). Returns the payments to add.
 */
fun offsetPayments(personId: Long, debts: List<Debt>, payments: List<Payment>, currency: String, now: Long): List<Payment> {
    val paid = payments.groupBy { it.debtId }.mapValues { (_, v) -> v.sumOf { it.amountCents } }
    fun open(theyOweMe: Boolean) = debts
        .filter { it.personId == personId && it.theyOweMe == theyOweMe && it.currency == currency }
        .map { it to (it.amountCents - (paid[it.id] ?: 0L)) }
        .filter { it.second > 0 }
        .sortedBy { it.first.createdAt }
    val mineToGet = open(true)
    val mineToPay = open(false)
    val amount = minOf(mineToGet.sumOf { it.second }, mineToPay.sumOf { it.second })
    if (amount <= 0) return emptyList()
    fun spread(list: List<Pair<Debt, Long>>): List<Payment> {
        var left = amount
        return list.mapNotNull { (d, open) ->
            if (left <= 0) return@mapNotNull null
            val x = minOf(open, left)
            left -= x
            Payment(debtId = d.id, amountCents = x, paidAt = now, note = OFFSET_NOTE)
        }
    }
    return spread(mineToGet) + spread(mineToPay)
}

/** Marks offset repayments, so they are not mistaken for cash changing hands. */
const val OFFSET_NOTE = "⇄"

// ---------------------------------------------------------------- repeating debts

data class RollDebts(val newDebts: List<Debt>, val clearRepeatIds: List<Long>)

/**
 * A repeating debt (e.g. rent you owe a friend every month) makes its next entry on the day it
 * comes due, never earlier, so totals never count money that isn't owed yet. The newest entry
 * carries the repeat; its deadline moves along with it.
 */
fun rollForwardDebts(debts: List<Debt>, today: Long, now: Long = System.currentTimeMillis()): RollDebts {
    val created = ArrayList<Debt>()
    val cleared = ArrayList<Long>()
    debts.filter { it.repeat != Repeat.NONE }.forEach { d ->
        val start = millisToEpochDay(d.createdAt)
        var day = start
        var next = Repeat.next(day, d.repeat)
        if (next > today) return@forEach
        val dueOffset = d.dueDate?.let { it - start }
        val made = ArrayList<Debt>()
        var guard = 0
        while (next <= today && guard < 400) {
            day = next
            made += d.copy(id = 0, createdAt = epochDayToMillis(day) + guard, dueDate = dueOffset?.let { day + it }, repeat = Repeat.NONE)
            next = Repeat.next(day, d.repeat)
            guard++
        }
        made[made.lastIndex] = made.last().copy(repeat = d.repeat)
        created += made
        cleared += d.id
    }
    return RollDebts(created, cleared)
}

/** "Remind me until it's paid": today is a reminder day for this open debt. */
fun nagToday(d: Debt, today: Long): Boolean {
    if (d.remindEvery <= 0) return false
    val start = d.dueDate ?: millisToEpochDay(d.createdAt)
    val since = today - start
    return since > 0 && since % d.remindEvery == 0L
}

// ---------------------------------------------------------------- groups

/**
 * Integer parts in proportion to [weights] that always add up to exactly [total]
 * (largest remainder first; ties go to the earlier member, so the result never changes).
 */
fun allocate(total: Long, weights: List<Long>): List<Long> {
    val w = weights.sum()
    require(w > 0 && weights.all { it >= 0 }) { "Weights must be positive" }
    val base = weights.map { Math.multiplyExact(total, it) / w }.toMutableList()
    var rest = total - base.sum()
    val order = weights.indices.sortedWith(compareByDescending<Int> { Math.multiplyExact(total, weights[it]) % w }.thenBy { it })
    var k = 0
    while (rest > 0) { base[order[k % order.size]]++; rest--; k++ }
    return base
}

/** Each member's part of one expense, in cents; always adds up to the amount. */
fun shareOf(e: GroupExpense, shares: List<GroupShare>): Map<Long, Long> {
    val parts = shares.filter { it.expenseId == e.id && it.value > 0 }.sortedBy { it.memberId }
    if (parts.isEmpty()) return mapOf(e.paidBy to e.amountCents)
    if (e.split == Split.EXACT && parts.sumOf { it.value } == e.amountCents) return parts.associate { it.memberId to it.value }
    val weights = if (e.split == Split.SHARES) parts.map { it.value } else parts.map { 1L }
    val cents = allocate(e.amountCents, weights)
    return parts.indices.associate { parts[it].memberId to cents[it] }
}

/** Who paid one expense, in cents; always adds up to the amount (several payers, or [GroupExpense.paidBy] alone). */
fun payersOf(e: GroupExpense, payers: List<GroupPayer>): Map<Long, Long> {
    val rows = payers.filter { it.expenseId == e.id && it.amountCents > 0 }
    if (rows.isEmpty() || rows.sumOf { it.amountCents } != e.amountCents) return mapOf(e.paidBy to e.amountCents)
    val m = LinkedHashMap<Long, Long>()
    rows.sortedByDescending { it.amountCents }.forEach { m.merge(it.memberId, it.amountCents, Long::plus) }
    return m
}

/** Positive = the group owes this member; negative = this member owes the group. Always sums to 0. */
fun groupBalances(
    members: List<GroupMember>,
    expenses: List<GroupExpense>,
    shares: List<GroupShare>,
    settlements: List<GroupSettlement>,
    payers: List<GroupPayer> = emptyList(),
): Map<Long, Long> {
    val b = LinkedHashMap<Long, Long>()
    members.forEach { b[it.id] = 0L }
    expenses.forEach { e ->
        payersOf(e, payers).forEach { (m, c) -> b.merge(m, c, Long::plus) }
        shareOf(e, shares).forEach { (m, c) -> b.merge(m, -c, Long::plus) }
    }
    settlements.forEach { s ->
        b.merge(s.fromMember, s.amountCents, Long::plus)
        b.merge(s.toMember, -s.amountCents, Long::plus)
    }
    return b
}

data class Transfer(val from: Long, val to: Long, val cents: Long)

/**
 * Who pays whom to settle everything, in as few payments as practical: equal amounts are paired
 * first, then the biggest debtor pays the biggest creditor, and so on.
 */
fun settleUp(balances: Map<Long, Long>): List<Transfer> {
    val debt = balances.filter { it.value < 0 }.map { it.key to -it.value }.toMutableList()
    val cred = balances.filter { it.value > 0 }.map { it.key to it.value }.toMutableList()
    val out = ArrayList<Transfer>()
    // exact matches settle in one payment each
    debt.toList().forEach { d ->
        val i = cred.indexOfFirst { it.second == d.second }
        if (i >= 0) { out += Transfer(d.first, cred[i].first, d.second); cred.removeAt(i); debt.remove(d) }
    }
    val byAmount = compareByDescending<Pair<Long, Long>> { it.second }.thenBy { it.first }
    while (debt.isNotEmpty() && cred.isNotEmpty()) {
        debt.sortWith(byAmount); cred.sortWith(byAmount)
        val (d, dv) = debt[0]
        val (c, cv) = cred[0]
        val x = minOf(dv, cv)
        out += Transfer(d, c, x)
        if (dv == x) debt.removeAt(0) else debt[0] = d to dv - x
        if (cv == x) cred.removeAt(0) else cred[0] = c to cv - x
    }
    return out
}

/** One group with everything worked out, for the screens. */
data class GroupUi(
    val group: Group,
    val members: List<GroupMember>,
    val expenses: List<GroupExpense>,
    val shares: List<GroupShare>,
    val settlements: List<GroupSettlement>,
    val payers: List<GroupPayer> = emptyList(),
) {
    val balances: Map<Long, Long> = groupBalances(members, expenses, shares, settlements, payers)
    val transfers: List<Transfer> = settleUp(balances)
    val total: Long = expenses.sumOf { it.amountCents }
    val me: GroupMember? = members.firstOrNull { it.isMe }
    /** Positive = the group owes you. */
    val myBalance: Long = me?.let { balances[it.id] } ?: 0L
    val settled: Boolean = balances.values.all { it == 0L }
    val lastActivity: Long = (expenses.map { it.createdAt } + listOf(group.createdAt)).max()
    fun name(id: Long): String = members.firstOrNull { it.id == id }?.name.orEmpty()
    fun myShareOf(e: GroupExpense): Long = me?.let { shareOf(e, shares)[it.id] } ?: 0L
    fun payersOf(e: GroupExpense): Map<Long, Long> = payersOf(e, payers)
}

fun buildGroups(
    groups: List<Group>,
    members: List<GroupMember>,
    expenses: List<GroupExpense>,
    shares: List<GroupShare>,
    settlements: List<GroupSettlement>,
    payers: List<GroupPayer> = emptyList(),
): List<GroupUi> {
    val m = members.groupBy { it.groupId }
    val e = expenses.groupBy { it.groupId }
    val s = settlements.groupBy { it.groupId }
    val sh = shares.groupBy { it.expenseId }
    val py = payers.groupBy { it.expenseId }
    return groups.map { g ->
        val ex = e[g.id].orEmpty().sortedByDescending { it.date * 100_000_000L + it.createdAt % 100_000_000L }
        GroupUi(
            g,
            m[g.id].orEmpty().sortedWith(compareByDescending<GroupMember> { it.isMe }.thenBy { it.id }),
            ex,
            ex.flatMap { sh[it.id].orEmpty() },
            s[g.id].orEmpty(),
            ex.flatMap { py[it.id].orEmpty() },
        )
    }
}
