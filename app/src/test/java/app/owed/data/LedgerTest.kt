package app.owed.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LedgerTest {
    private val eur = "EUR"
    private fun eur(cents: Long): Amounts = if (cents == 0L) emptyMap() else mapOf(eur to cents)

    private val nikos = Person(id = 1, name = "Nikos")
    private val maria = Person(id = 2, name = "Μαρία Π.")

    @Test fun specExample_receivableIsNotCash_andRepaymentIsNotIncome() {
        val debt = Debt(id = 1, personId = 1, title = "Loan", amountCents = 500_00)

        val before = summarize(1_000_00, listOf(debt), emptyList(), emptyList())
        assertEquals(eur(1_000_00), before.cash)
        assertEquals(eur(500_00), before.receivable)
        assertEquals(eur(1_500_00), before.net)

        val repay = Payment(id = 1, debtId = 1, amountCents = 200_00)
        val after = summarize(1_000_00, listOf(debt), listOf(repay), emptyList())
        assertEquals(eur(1_200_00), after.cash)
        assertEquals(eur(300_00), after.receivable)
        assertEquals(eur(1_500_00), after.net)
        assertTrue("repayment must not be income", after.income.isEmpty())
    }

    @Test fun lendingCash_reducesCash_netUnchanged() {
        val debt = Debt(id = 1, personId = 1, title = "Lent", amountCents = 500_00, cashMoved = true)
        val s = summarize(1_000_00, listOf(debt), emptyList(), emptyList())
        assertEquals(eur(500_00), s.cash)
        assertEquals(eur(500_00), s.receivable)
        assertEquals(eur(1_000_00), s.net)

        val full = summarize(1_000_00, listOf(debt), listOf(Payment(1, 1, 500_00)), emptyList())
        assertEquals(eur(1_000_00), full.cash)
        assertTrue(full.receivable.isEmpty())
        assertEquals(eur(1_000_00), full.net)
    }

    @Test fun iOwe_repaymentReducesCashAndLiability() {
        val debt = Debt(id = 1, personId = 1, title = "Dinner", amountCents = 300_00, theyOweMe = false)
        val s = summarize(1_000_00, listOf(debt), listOf(Payment(1, 1, 100_00)), emptyList())
        assertEquals(eur(900_00), s.cash)
        assertEquals(eur(200_00), s.payable)
        assertEquals(eur(700_00), s.net)
        assertTrue(s.expenses.isEmpty())
    }

    @Test fun borrowedCash_increasesCash_netUnchanged() {
        val debt = Debt(id = 1, personId = 1, title = "Borrowed", amountCents = 250_00, theyOweMe = false, cashMoved = true)
        val s = summarize(1_000_00, listOf(debt), emptyList(), emptyList())
        assertEquals(eur(1_250_00), s.cash)
        assertEquals(eur(250_00), s.payable)
        assertEquals(eur(1_000_00), s.net)
    }

    @Test fun incomeAndExpenses() {
        val txns = listOf(
            Txn(id = 1, kind = Txn.INCOME, amountCents = 2_000_00, category = "salary", date = 0),
            Txn(id = 2, kind = Txn.EXPENSE, amountCents = 450_50, category = "food", date = 0),
        )
        val s = summarize(100_00, emptyList(), emptyList(), txns)
        assertEquals(eur(2_000_00), s.income)
        assertEquals(eur(450_50), s.expenses)
        assertEquals(eur(1_649_50), s.cash)
        assertEquals(eur(1_649_50), s.net)
    }

    @Test fun deletingRepayment_restoresReceivable() {
        val debt = Debt(id = 1, personId = 1, title = "x", amountCents = 500_00)
        val with = summarize(0, listOf(debt), listOf(Payment(1, 1, 200_00)), emptyList())
        val without = summarize(0, listOf(debt), emptyList(), emptyList())
        assertEquals(eur(300_00), with.receivable)
        assertEquals(eur(500_00), without.receivable)
        assertEquals(with.net, without.net)
    }

    @Test fun currenciesAreNeverMixed() {
        val debts = listOf(
            Debt(id = 1, personId = 1, title = "a", amountCents = 100_00, currency = "EUR"),
            Debt(id = 2, personId = 1, title = "b", amountCents = 50_00, currency = "USD"),
        )
        val s = summarize(0, debts, emptyList(), emptyList())
        assertEquals(mapOf("EUR" to 100_00L, "USD" to 50_00L), s.receivable)
    }

    @Test fun overpaymentRules() {
        assertTrue(Rules.canAddPayment(500_00, 300_00, 200_00))
        assertFalse(Rules.canAddPayment(500_00, 300_00, 200_01))
        assertFalse(Rules.canAddPayment(500_00, 0, 0))
        assertFalse(Rules.canAddPayment(500_00, 0, -1))
        assertTrue(Rules.canEditPayment(500_00, 300_00, 200_00))
        assertFalse(Rules.canEditPayment(500_00, 300_00, 250_00))
        assertTrue(Rules.canEditDebtAmount(300_00, 300_00))
        assertFalse(Rules.canEditDebtAmount(299_99, 300_00))
    }

    @Test fun multipleDebtsPerPerson_andFilters() {
        val today = LocalDate.of(2026, 12, 20)
        val debts = listOf(
            Debt(id = 1, personId = 1, title = "a", amountCents = 100_00),
            Debt(id = 2, personId = 1, title = "b", amountCents = 50_00),
            Debt(id = 3, personId = 2, title = "c", amountCents = 80_00),
            Debt(id = 4, personId = 2, title = "mine", amountCents = 10_00, theyOweMe = false),
        )
        val payments = listOf(Payment(1, 1, 30_00), Payment(2, 3, 80_00))
        val owedToMe = buildPeople(listOf(nikos, maria), debts, payments, today, theyOweMe = true)

        val n = owedToMe.first { it.person.id == 1L }
        assertEquals(2, n.debts.size)
        assertEquals(eur(150_00), n.original)
        assertEquals(eur(30_00), n.repaid)
        assertEquals(eur(120_00), n.remaining)
        assertTrue(n.matches(PersonFilter.ACTIVE))
        assertTrue(n.matches(PersonFilter.PARTIAL))
        assertFalse(n.matches(PersonFilter.PAID))

        val m = owedToMe.first { it.person.id == 2L }
        assertEquals(1, m.debts.size) // the "I owe" debt is not mixed in
        assertTrue(m.matches(PersonFilter.PAID))
        assertFalse(m.matches(PersonFilter.ACTIVE))

        val iOwe = buildPeople(listOf(nikos, maria), debts, payments, today, theyOweMe = false)
        assertEquals(listOf(2L), iOwe.map { it.person.id })
    }

    @Test fun searchIsCaseInsensitive_includingGreek_andSortWorks() {
        val today = LocalDate.of(2026, 12, 20)
        val debts = listOf(
            Debt(id = 1, personId = 1, title = "a", amountCents = 100_00, createdAt = 1000),
            Debt(id = 2, personId = 2, title = "b", amountCents = 900_00, createdAt = 500),
        )
        val list = buildPeople(listOf(nikos, maria), debts, emptyList(), today, true)
        assertEquals(listOf(2L), list.query("μαρ", PersonFilter.ALL, PersonSort.OUTSTANDING).map { it.person.id })
        assertEquals(listOf(2L, 1L), list.query("", PersonFilter.ALL, PersonSort.AMOUNT).map { it.person.id })
        assertEquals(listOf(1L, 2L), list.query("", PersonFilter.ALL, PersonSort.DATE).map { it.person.id })
    }

    @Test fun dueStatuses() {
        val today = LocalDate.of(2026, 12, 20).toEpochDay()
        fun st(due: Long?) = buildDebt(Debt(id = 1, personId = 1, title = "", amountCents = 10, dueDate = due), emptyList(), today).status
        assertEquals(DebtStatus.OPEN, st(null))
        assertEquals(DebtStatus.OPEN, st(today + 10))
        assertEquals(DebtStatus.DUE_SOON, st(today + 2))
        assertEquals(DebtStatus.DUE_SOON, st(today))
        assertEquals(DebtStatus.OVERDUE, st(today - 1))
        val paid = buildDebt(Debt(id = 1, personId = 1, title = "", amountCents = 10, dueDate = today - 5), listOf(Payment(1, 1, 10)), today)
        assertEquals(DebtStatus.SETTLED, paid.status)
    }

    @Test fun feedClassifiesRepaymentsSeparatelyFromIncome() {
        val debt = Debt(id = 1, personId = 1, title = "Loan", amountCents = 500_00)
        val feed = buildFeed(listOf(nikos), listOf(debt), listOf(Payment(7, 1, 200_00)), emptyList())
        assertEquals(setOf(FeedType.NEW_RECEIVABLE, FeedType.REPAID_TO_ME), feed.map { it.type }.toSet())
        assertTrue(feed.none { it.type == FeedType.INCOME })
        assertEquals("Nikos", feed.first { it.type == FeedType.REPAID_TO_ME }.personName)
    }

    @Test fun monthlyTotals() {
        val dec = LocalDate.of(2026, 12, 5).toEpochDay()
        val nov = LocalDate.of(2026, 11, 30).toEpochDay()
        val txns = listOf(
            Txn(id = 1, kind = Txn.INCOME, amountCents = 1_000_00, category = "salary", date = dec),
            Txn(id = 2, kind = Txn.EXPENSE, amountCents = 200_00, category = "food", date = dec),
            Txn(id = 3, kind = Txn.EXPENSE, amountCents = 999_00, category = "food", date = nov),
        )
        val t = monthTotals(txns, YearMonth.of(2026, 12))
        assertEquals(eur(1_000_00), t.income)
        assertEquals(eur(200_00), t.expenses)
        assertEquals(eur(800_00), t.net)
    }

    @Test fun futureIncomeIsIncoming_notAvailable() {
        val today = LocalDate.of(2026, 12, 20).toEpochDay()
        val txns = listOf(
            Txn(id = 1, kind = Txn.INCOME, amountCents = 1_500_00, category = "salary", date = today + 10),
            Txn(id = 2, kind = Txn.INCOME, amountCents = 100_00, category = "gift", date = today),
            Txn(id = 3, kind = Txn.EXPENSE, amountCents = 700_00, category = "housing", date = today + 5),
        )
        val s = summarize(1_000_00, emptyList(), emptyList(), txns, today)
        assertEquals(eur(1_100_00), s.cash)          // only today's gift is available
        assertEquals(eur(100_00), s.income)
        assertEquals(eur(1_500_00), s.incoming)
        assertEquals(eur(700_00), s.outgoing)
        assertTrue(s.expenses.isEmpty())
        assertEquals(eur(1_900_00), s.net)           // 1100 + 1500 − 700

        // On the scheduled day it becomes available, net unchanged
        val later = summarize(1_000_00, emptyList(), emptyList(), txns, today + 10)
        assertEquals(eur(1_900_00), later.cash)
        assertTrue(later.incoming.isEmpty())
        assertEquals(s.net, later.net)
    }

    @Test fun feedMarksFutureItemsPending() {
        val today = 1000L
        val txns = listOf(
            Txn(id = 1, kind = Txn.INCOME, amountCents = 5, category = "salary", date = today + 1),
            Txn(id = 2, kind = Txn.INCOME, amountCents = 5, category = "salary", date = today),
        )
        val feed = buildFeed(emptyList(), emptyList(), emptyList(), txns, today)
        assertTrue(feed.first { it.txn?.id == 1L }.pending)
        assertFalse(feed.first { it.txn?.id == 2L }.pending)
    }

    @Test fun monthTotalsSplitScheduled() {
        val today = LocalDate.of(2026, 12, 20).toEpochDay()
        val txns = listOf(
            Txn(id = 1, kind = Txn.INCOME, amountCents = 1_000_00, category = "salary", date = today - 5),
            Txn(id = 2, kind = Txn.INCOME, amountCents = 300_00, category = "freelance", date = today + 3),
            Txn(id = 3, kind = Txn.EXPENSE, amountCents = 200_00, category = "food", date = today + 1),
        )
        val t = monthTotals(txns, YearMonth.of(2026, 12), today)
        assertEquals(eur(1_000_00), t.income)
        assertEquals(eur(300_00), t.incoming)
        assertEquals(eur(200_00), t.outgoing)
        assertEquals(eur(1_100_00), t.net)
    }

    @Test fun customCategoriesAndBreakdown() {
        val d = LocalDate.of(2026, 12, 5).toEpochDay()
        val txns = listOf(
            Txn(id = 1, kind = Txn.INCOME, amountCents = 100, category = "YouTube", date = d, createdAt = 1),
            Txn(id = 2, kind = Txn.INCOME, amountCents = 100, category = "salary", date = d, createdAt = 2),
            Txn(id = 3, kind = Txn.INCOME, amountCents = 100, category = "Airbnb", date = d, createdAt = 3),
            Txn(id = 4, kind = Txn.INCOME, amountCents = 100, category = "YouTube", date = d, createdAt = 4),
            Txn(id = 5, kind = Txn.EXPENSE, amountCents = 3_000, category = "food", date = d),
            Txn(id = 6, kind = Txn.EXPENSE, amountCents = 1_000, category = "Gym", date = d),
            Txn(id = 7, kind = Txn.EXPENSE, amountCents = 500, category = "food", date = d),
        )
        assertEquals(listOf("YouTube", "Airbnb"), customCategories(txns, Txn.INCOME))
        assertEquals(listOf("Gym"), customCategories(txns, Txn.EXPENSE))
        val b = categoryBreakdown(txns, YearMonth.of(2026, 12))!!
        assertEquals(4_500L, b.total)
        assertEquals(listOf("food" to 3_500L, "Gym" to 1_000L), b.items)
    }

    @Test fun repeatKeepsTheDayOfMonth() {
        val code = Repeat.encode(Repeat.MONTHLY, 31)
        val jan31 = LocalDate.of(2027, 1, 31).toEpochDay()
        val feb = Repeat.next(jan31, code)
        assertEquals(LocalDate.of(2027, 2, 28).toEpochDay(), feb)
        assertEquals(LocalDate.of(2027, 3, 31).toEpochDay(), Repeat.next(feb, code)) // back to the 31st
        val weekly = Repeat.encode(Repeat.WEEKLY, 1)
        assertEquals(jan31 + 7, Repeat.next(jan31, weekly))
        val leap = Repeat.encode(Repeat.YEARLY, 29)
        assertEquals(LocalDate.of(2029, 2, 28).toEpochDay(), Repeat.next(LocalDate.of(2028, 2, 29).toEpochDay(), leap))
    }

    @Test fun rollForwardCreatesMissedEntriesAndOneUpcoming() {
        val start = LocalDate.of(2026, 10, 15).toEpochDay()
        val today = LocalDate.of(2026, 12, 20).toEpochDay()
        val salary = Txn(id = 9, kind = Txn.INCOME, amountCents = 1_500_00, category = "salary", date = start,
            repeat = Repeat.encode(Repeat.MONTHLY, 15))
        val r = rollForward(listOf(salary), today, now = 0)
        assertEquals(listOf(9L), r.clearRepeatIds)
        assertEquals(
            listOf(LocalDate.of(2026, 11, 15), LocalDate.of(2026, 12, 15), LocalDate.of(2027, 1, 15)).map { it.toEpochDay() },
            r.newTxns.map { it.date },
        )
        assertEquals(listOf(0, 0, salary.repeat), r.newTxns.map { it.repeat }) // only the upcoming one repeats
        // Nothing to do when the only repeating entry is still in the future
        assertTrue(rollForward(r.newTxns.filter { it.repeat != 0 }, today).newTxns.isEmpty())
    }

    @Test fun remindersOnlyWhenSomethingNeedsAttention() {
        val today = LocalDate.of(2026, 12, 20).toEpochDay()
        val nikos = Person(id = 1, name = "Nikos")
        val debts = listOf(
            Debt(id = 1, personId = 1, title = "Dinner", amountCents = 50_00, dueDate = today),            // owed, due today
            Debt(id = 2, personId = 1, title = "Loan", amountCents = 300_00, dueDate = today - 3),        // owed, 3 days late -> nag
            Debt(id = 3, personId = 1, title = "Taxi", amountCents = 20_00, dueDate = today - 2),         // 2 days late -> quiet
            Debt(id = 4, personId = 1, title = "Rent", amountCents = 700_00, dueDate = today + 1, theyOweMe = false), // I owe tomorrow
            Debt(id = 5, personId = 1, title = "Paid", amountCents = 10_00, dueDate = today),             // already paid
            Debt(id = 6, personId = 1, title = "Later", amountCents = 10_00, dueDate = today + 7),        // a week away
        )
        val payments = listOf(Payment(1, 5, 10_00), Payment(2, 2, 100_00))
        val yesterdayMillis = epochDayToMillis(today - 1)
        val txns = listOf(
            Txn(id = 1, kind = Txn.INCOME, amountCents = 1_500_00, category = "salary", date = today, createdAt = yesterdayMillis),
            Txn(id = 2, kind = Txn.EXPENSE, amountCents = 5_00, category = "food", date = today, createdAt = epochDayToMillis(today)),
            Txn(id = 3, kind = Txn.EXPENSE, amountCents = 700_00, category = "housing", date = today + 3, createdAt = yesterdayMillis),
        )
        val items = reminderItems(listOf(nikos), debts, payments, txns, today)  // default: on the day + 1 day before
        assertEquals(
            listOf(ReminderKind.I_OWE_DUE, ReminderKind.OWED_OVERDUE, ReminderKind.OWED_DUE, ReminderKind.INCOME_DUE),
            items.map { it.kind },
        )
        assertEquals(1, items.first { it.kind == ReminderKind.I_OWE_DUE }.days)
        assertEquals(200_00L, items.first { it.kind == ReminderKind.OWED_OVERDUE }.cents) // what is still owed
        assertEquals(3, items.first { it.kind == ReminderKind.OWED_OVERDUE }.days)

        // "3 days before" and "a week before" pick up the rent payment and the later debt
        val ahead = reminderItems(listOf(nikos), debts, payments, txns, today, ReminderOptions(leadDays = setOf(3, 7)))
        assertEquals(setOf(ReminderKind.OWED_DUE to 7, ReminderKind.EXPENSE_DUE to 3, ReminderKind.OWED_OVERDUE to 3),
            ahead.map { it.kind to it.days }.toSet())

        // switches
        val onlyMoney = reminderItems(listOf(nikos), debts, payments, txns, today,
            ReminderOptions(deadlines = false, latePayments = false))
        assertEquals(listOf(ReminderKind.INCOME_DUE), onlyMoney.map { it.kind })
        assertTrue(reminderItems(listOf(nikos), emptyList(), emptyList(), emptyList(), today).isEmpty())
    }

    @Test fun balanceReportAddsUpExactly() {
        val today = LocalDate.of(2026, 12, 20).toEpochDay()
        val nov1 = LocalDate.of(2026, 11, 1).toEpochDay()
        val dec1 = LocalDate.of(2026, 12, 1).toEpochDay()
        val debts = listOf(
            Debt(id = 1, personId = 1, title = "Loan", amountCents = 300_00, cashMoved = true, createdAt = epochDayToMillis(nov1 + 5)),
            Debt(id = 2, personId = 1, title = "Borrowed", amountCents = 100_00, theyOweMe = false, cashMoved = true, createdAt = epochDayToMillis(dec1 + 2)),
            Debt(id = 3, personId = 1, title = "Note only", amountCents = 999_00),                       // no cash moved: not in the report
        )
        val payments = listOf(
            Payment(1, 1, 120_00, paidAt = epochDayToMillis(dec1 + 4)),
            Payment(2, 2, 40_00, paidAt = epochDayToMillis(dec1 + 6)),
        )
        val txns = listOf(
            Txn(id = 1, kind = Txn.INCOME, amountCents = 2_000_00, category = "salary", date = nov1),
            Txn(id = 2, kind = Txn.EXPENSE, amountCents = 50_00, category = "food", date = dec1 + 1),
            Txn(id = 3, kind = Txn.EXPENSE, amountCents = 30_00, category = "food", date = dec1 + 3),
            Txn(id = 4, kind = Txn.EXPENSE, amountCents = 700_00, category = "housing", date = today + 5), // scheduled: excluded
            Txn(id = 5, kind = Txn.INCOME, amountCents = 10_00, category = "gift", date = dec1, currency = "USD"),
        )
        val all = balanceReport(1_000_00, debts, payments, txns, "EUR", today, fromDay = null)
        // 1000 + 2000 - 300 + 100 - 50 - 30 + 120 - 40 = 2800
        assertEquals(1_000_00L, all.start)
        assertEquals(2_800_00L, all.end)
        assertEquals(summarize(1_000_00, debts, payments, txns.filter { it.currency == "EUR" }, today).cash["EUR"], all.end)
        assertTrue(all.otherCurrencies)

        val dec = balanceReport(1_000_00, debts, payments, txns, "EUR", today, fromDay = dec1)
        assertEquals(2_700_00L, dec.start)                         // 1000 + 2000 - 300 before December
        assertEquals(2_800_00L, dec.end)
        assertEquals(mapOf(FlowKind.EXPENSE to 80_00L, FlowKind.BORROWED to 100_00L, FlowKind.REPAID_TO_ME to 120_00L, FlowKind.I_REPAID to 40_00L), dec.flows)
        assertEquals(listOf("food" to 80_00L), dec.expenseByCategory)
        assertEquals(dec.end, dec.series.last().second)
        assertEquals(today - dec1 + 1, dec.series.size.toLong())
        // the curve never jumps by more than the movements of that day
        assertEquals(dec.start + dec.flows.entries.sumOf { (k, v) -> if (k in setOf(FlowKind.EXPENSE, FlowKind.LENT, FlowKind.I_REPAID)) -v else v }, dec.end)
    }

    @Test fun lendingIsShownApartFromSpending() {
        val today = LocalDate.of(2026, 12, 20).toEpochDay()
        val dec = java.time.YearMonth.of(2026, 12)
        val nov5 = LocalDate.of(2026, 11, 5).toEpochDay()
        val dec3 = LocalDate.of(2026, 12, 3).toEpochDay()
        val debts = listOf(
            Debt(id = 1, personId = 1, title = "Loan", amountCents = 120_00, cashMoved = true, createdAt = epochDayToMillis(dec3)),
            Debt(id = 2, personId = 1, title = "Old loan", amountCents = 50_00, cashMoved = true, createdAt = epochDayToMillis(nov5)),
            Debt(id = 3, personId = 1, title = "Borrowed", amountCents = 30_00, theyOweMe = false, cashMoved = true, createdAt = epochDayToMillis(dec3)),
            Debt(id = 4, personId = 1, title = "Dinner, no cash", amountCents = 25_00, createdAt = epochDayToMillis(dec3)),
            Debt(id = 5, personId = 1, title = "Next week", amountCents = 70_00, cashMoved = true, createdAt = epochDayToMillis(today + 7)),
            Debt(id = 6, personId = 1, title = "Dollars", amountCents = 10_00, cashMoved = true, currency = "USD", createdAt = epochDayToMillis(dec3)),
        )
        val payments = listOf(
            Payment(1, 2, 20_00, paidAt = epochDayToMillis(dec3 + 1)),   // the old loan, paid back in December
            Payment(2, 3, 10_00, paidAt = epochDayToMillis(dec3 + 2)),
        )
        val l = monthLending(debts, payments, dec, today)
        assertEquals(mapOf("EUR" to 120_00L, "USD" to 10_00L), l[FlowKind.LENT])
        assertEquals(mapOf("EUR" to 20_00L), l[FlowKind.REPAID_TO_ME])
        assertEquals(mapOf("EUR" to 30_00L), l[FlowKind.BORROWED])
        assertEquals(mapOf("EUR" to 10_00L), l[FlowKind.I_REPAID])

        val txns = listOf(
            Txn(id = 1, kind = Txn.INCOME, amountCents = 1_000_00, category = "salary", date = dec3),
            Txn(id = 2, kind = Txn.EXPENSE, amountCents = 200_00, category = "food", date = dec3),
            Txn(id = 3, kind = Txn.EXPENSE, amountCents = 99_00, category = "food", date = today + 3), // scheduled: not moved yet
        )
        val totals = monthTotals(txns, dec, today)
        assertEquals(mapOf("EUR" to 200_00L), totals.expenses)          // lending is not spending
        // 1000 - 200 - 120 + 20 + 30 - 10 = 720 (EUR), -10 (USD)
        assertEquals(mapOf("EUR" to 720_00L, "USD" to -10_00L), monthBalanceChange(totals, l))
        // matches the balance screen for the same days
        val rep = balanceReport(0, debts, payments, txns, "EUR", today, fromDay = LocalDate.of(2026, 12, 1).toEpochDay())
        assertEquals(rep.change, monthBalanceChange(totals, l)["EUR"])
        assertTrue(monthLending(debts, payments, java.time.YearMonth.of(2026, 10), today).isEmpty())
    }
}
