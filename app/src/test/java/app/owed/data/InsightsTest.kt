package app.owed.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class InsightsTest {
    private val today = LocalDate.of(2026, 12, 26).toEpochDay()
    private fun ms(day: Long) = epochDayToMillis(day)

    @Test fun allocateAlwaysAddsUpExactly() {
        assertEquals(listOf(334L, 333L, 333L), allocate(1000, listOf(1, 1, 1)))
        assertEquals(listOf(667L, 333L), allocate(1000, listOf(2, 1)))
        for (total in listOf(1L, 7L, 99L, 100_001L)) for (n in 1..7) {
            val parts = allocate(total, List(n) { (it % 3 + 1).toLong() })
            assertEquals(total, parts.sum())
            assertTrue(parts.all { it >= 0 })
        }
    }

    @Test fun groupBalancesSumToZeroAndSettleUpClearsThem() {
        val me = GroupMember(1, 1, "Me", true)
        val a = GroupMember(2, 1, "Alex")
        val b = GroupMember(3, 1, "Maria")
        val members = listOf(me, a, b)
        val dinner = GroupExpense(10, 1, "Dinner", 9_000, paidBy = 1, date = today)            // equal 3 ways
        val taxi = GroupExpense(11, 1, "Taxi", 2_000, paidBy = 2, date = today, split = Split.EXACT)
        val hotel = GroupExpense(12, 1, "Hotel", 10_001, paidBy = 3, date = today, split = Split.SHARES)
        val shares = listOf(
            GroupShare(0, 10, 1, 1), GroupShare(0, 10, 2, 1), GroupShare(0, 10, 3, 1),
            GroupShare(0, 11, 1, 500), GroupShare(0, 11, 2, 1_500),
            GroupShare(0, 12, 1, 2), GroupShare(0, 12, 2, 1), GroupShare(0, 12, 3, 1),
        )
        val bal = groupBalances(members, listOf(dinner, taxi, hotel), shares, emptyList())
        assertEquals(0L, bal.values.sum())
        // me: paid 9000, owes 3000 + 500 + 5001 = 8501 → +499
        assertEquals(499L, bal[1])
        val transfers = settleUp(bal)
        assertTrue(transfers.size <= members.size - 1)
        val after = groupBalances(members, listOf(dinner, taxi, hotel), shares,
            transfers.map { GroupSettlement(0, 1, it.from, it.to, it.cents, today) })
        assertTrue(after.values.all { it == 0L })
    }

    @Test fun equalDebtsSettleInOnePayment() {
        val t = settleUp(mapOf(1L to 500L, 2L to -500L, 3L to 200L, 4L to -200L))
        assertEquals(2, t.size)
        assertTrue(Transfer(2, 1, 500) in t && Transfer(4, 3, 200) in t)
    }

    @Test fun personStatsCoverBothDirections() {
        val lent = Debt(1, 7, "Loan", 10_000, "EUR", true, ms(today - 30), dueDate = today - 10)
        val borrowed = Debt(2, 7, "Tickets", 3_000, "EUR", false, ms(today - 5))
        val old = Debt(3, 7, "Old", 2_000, "EUR", true, ms(today - 60), dueDate = today - 50)
        val pays = listOf(Payment(1, 1, 4_000, ms(today - 2)), Payment(2, 3, 2_000, ms(today - 55)))
        val s = personStats(7, listOf(lent, borrowed, old), pays, today)
        assertEquals(mapOf("EUR" to 6_000L), s.owedToMe)
        assertEquals(mapOf("EUR" to 3_000L), s.iOwe)
        assertEquals(mapOf("EUR" to 3_000L), s.net)
        assertEquals(1, s.settledCount)
        assertEquals(5, s.avgDaysToRepay)      // the old one, repaid after 5 days
        assertEquals(2, s.withDeadline)
        assertEquals(1, s.onTime)              // the loan is 10 days late and still open
        assertEquals(10, s.longestDelay)
        assertTrue(s.canOffset)
        assertEquals(3_000L, s.chart.last().second)
    }

    @Test fun offsettingPaysTheSmallerSideOnBoth() {
        val lent = Debt(1, 7, "Loan", 10_000, "EUR", true, ms(today - 30))
        val borrowed = Debt(2, 7, "Tickets", 3_000, "EUR", false, ms(today - 5))
        val pays = offsetPayments(7, listOf(lent, borrowed), emptyList(), "EUR", 1L)
        assertEquals(listOf(Payment(0, 1, 3_000, 1L, OFFSET_NOTE), Payment(0, 2, 3_000, 1L, OFFSET_NOTE)), pays)
        val after = personStats(7, listOf(lent, borrowed), pays, today)
        assertEquals(mapOf("EUR" to 7_000L), after.net)
        assertTrue(after.iOwe.isEmpty())
    }

    @Test fun repeatingDebtsOnlyAppearOnTheirDay() {
        val start = LocalDate.of(2026, 10, 31).toEpochDay()
        val rent = Debt(5, 1, "Rent", 50_000, "EUR", false, ms(start), dueDate = start + 5, repeat = Repeat.encode(Repeat.MONTHLY, 31))
        val r = rollForwardDebts(listOf(rent), today)
        // Nov 30 and Dec … (31st doesn't exist in Nov → last day); Dec 31 is still in the future
        assertEquals(listOf(LocalDate.of(2026, 11, 30).toEpochDay()), r.newDebts.map { millisToEpochDay(it.createdAt) })
        assertEquals(r.newDebts.last().repeat, rent.repeat)
        assertEquals(LocalDate.of(2026, 11, 30).toEpochDay() + 5, r.newDebts.last().dueDate)
        assertEquals(listOf(5L), r.clearRepeatIds)
        assertTrue(rollForwardDebts(r.newDebts, today).newDebts.isEmpty())
    }

    @Test fun remindUntilPaidFollowsItsRhythm() {
        val d = Debt(1, 1, "x", 100, "EUR", true, ms(today - 14), remindEvery = 7)
        assertTrue(nagToday(d, today))
        assertTrue(!nagToday(d, today - 1))
        assertTrue(!nagToday(d.copy(remindEvery = 0), today))
        val items = reminderItems(listOf(Person(1, "Alex")), listOf(d), emptyList(), emptyList(), today)
        assertEquals(ReminderKind.OWED_NAG, items.single().kind)
    }

    @Test fun severalPayersCountForEachOfThem() {
        val members = listOf(GroupMember(1, 1, "Me", true), GroupMember(2, 1, "Marie"), GroupMember(3, 1, "Susan"), GroupMember(4, 1, "Mike"))
        // breakfast 135.00: Marie paid 90, Susan 45; split equally between all four (33.75 each)
        val breakfast = GroupExpense(20, 1, "Breakfast", 135_00, paidBy = 2, date = today)
        val shares = members.map { GroupShare(0, 20, it.id, 1) }
        val payers = listOf(GroupPayer(0, 20, 2, 90_00), GroupPayer(0, 20, 3, 45_00))
        assertEquals(mapOf(2L to 90_00L, 3L to 45_00L), payersOf(breakfast, payers))
        val bal = groupBalances(members, listOf(breakfast), shares, emptyList(), payers)
        assertEquals(0L, bal.values.sum())
        assertEquals(mapOf(1L to -33_75L, 2L to 56_25L, 3L to 11_25L, 4L to -33_75L), bal)
        // payer rows that don't add up are ignored: the main payer paid it all (never a wrong balance)
        val broken = listOf(GroupPayer(0, 20, 2, 90_00))
        assertEquals(mapOf(2L to 135_00L), payersOf(breakfast, broken))
        assertEquals(0L, groupBalances(members, listOf(breakfast), shares, emptyList(), broken).values.sum())
    }

    @Test fun eachDebtCanHaveItsOwnDeadlineReminder() {
        val p = listOf(Person(1, "Nikos"))
        fun debt(id: Long, lead: Int) = Debt(id = id, personId = 1, title = "Loan", amountCents = 50_00, dueDate = today + 3, createdAt = ms(today - 10), remindLead = lead)
        val opts = ReminderOptions(leadDays = setOf(0, 1))  // Settings: on the day and 1 day before
        // 3 days before the deadline
        assertTrue(reminderItems(p, listOf(debt(1, RemindLead.SETTINGS)), emptyList(), emptyList(), today, opts).isEmpty())
        assertEquals(1, reminderItems(p, listOf(debt(2, 3)), emptyList(), emptyList(), today, opts).size)
        assertTrue(reminderItems(p, listOf(debt(3, RemindLead.OFF)), emptyList(), emptyList(), today, opts).isEmpty())
        // on the day: its own reminder rings even if Settings has deadlines off; "off" stays quiet
        val quiet = opts.copy(deadlines = false, latePayments = false)
        assertEquals(1, reminderItems(p, listOf(debt(4, 3)), emptyList(), emptyList(), today + 3, quiet).size)
        assertTrue(reminderItems(p, listOf(debt(5, RemindLead.OFF)), emptyList(), emptyList(), today + 3, opts).isEmpty())
        // a day late: own reminder keeps going, "off" never does
        assertEquals(ReminderKind.OWED_OVERDUE, reminderItems(p, listOf(debt(6, 3)), emptyList(), emptyList(), today + 4, quiet).single().kind)
        assertTrue(reminderItems(p, listOf(debt(7, RemindLead.OFF)), emptyList(), emptyList(), today + 4, opts).isEmpty())
    }
}
