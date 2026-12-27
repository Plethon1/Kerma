package app.owed.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExtrasTest {
    private val today = LocalDate.of(2026, 12, 26).toEpochDay()

    @Test fun keypadSumsAddUp() {
        assertEquals(5750L, Money.parse("45+12,5", "EUR"))
        assertEquals(4200L, Money.parse("45-3", "EUR"))
        assertEquals(6500L, Money.parse("45 + 12 + 8", "EUR"))
        assertNull(Money.parse("3-5", "EUR"))                   // can't be zero or less
        assertEquals(-200L, Money.parse("3-5", "EUR", allowZeroOrNegative = true))
        assertEquals(1234L, Money.parse("12,34", "EUR"))         // plain numbers still work
        assertEquals(-500L, Money.parse("-5", "EUR", allowZeroOrNegative = true))
        // typing
        var s = ""
        "45+12,5".forEach { s = keypadInput(s, it, ',') }
        assertEquals("45+12,5", s)
        s = keypadInput(s, '-', ','); s = keypadInput(s, '+', ',')     // a second operator replaces the first
        assertEquals("45+12,5+", s)
        s = keypadInput(s, '8', ','); s = keypadInput(s, '=', ',')
        assertEquals("65,5", s)
        assertEquals("", keypadInput("", '+', ','))                    // never starts with an operator
        assertEquals("1,2+3,45", "1,2+3,456".fold("") { acc, c -> keypadInput(acc, c, ',') }) // 2 decimals per number
    }

    @Test fun groupAmountsCountInYourTotals() {
        val members = listOf(GroupMember(1, 1, "Me", true), GroupMember(2, 1, "Anna"), GroupMember(3, 1, "Nikos"))
        val dinner = GroupExpense(10, 1, "Dinner", 90_00, paidBy = 1, date = today)
        val g = GroupUi(Group(1, "Naxos"), members, listOf(dinner), members.map { GroupShare(0, 10, it.id, 1) }, emptyList())
        val owes = groupOwes(listOf(g))
        assertEquals(2, owes.size)
        assertTrue(owes.all { it.theyOweMe && it.cents == 30_00L && it.groupName == "Naxos" })
        val base = summarize(0, emptyList(), emptyList(), emptyList(), today, "EUR")
        val s = base.withGroups(owes)
        assertEquals(60_00L, s.receivable["EUR"])
        assertEquals(60_00L, s.net["EUR"])
        // once moved (a settlement with a debt id), the group no longer shows it
        val moved = g.copy(settlements = listOf(GroupSettlement(1, 1, 2, 1, 30_00, today, debtId = 99)))
        assertEquals(1, groupOwes(listOf(moved)).size)
    }

    @Test fun anyMemberOrTwoCanPayAndTheOthersOweThem() {
        val members = listOf(GroupMember(1, 1, "Me", true), GroupMember(2, 1, "Anna"), GroupMember(3, 1, "Nikos"))
        val everyone = members.map { GroupShare(0, 10, it.id, 1) }
        // Anna paid alone: I owe Anna my third, and it shows in "I owe"
        val annaPaid = GroupExpense(10, 1, "Taxi", 30_00, paidBy = 2, date = today)
        val g1 = GroupUi(Group(1, "Trip"), members, listOf(annaPaid), everyone, emptyList())
        val o1 = groupOwes(listOf(g1))
        assertEquals(1, o1.size)
        assertFalse(o1[0].theyOweMe); assertEquals(10_00L, o1[0].cents); assertEquals("Anna", o1[0].name)
        assertEquals(10_00L, summarize(0, emptyList(), emptyList(), emptyList(), today, "EUR").withGroups(o1).payable["EUR"])
        // Anna and I paid half each (I'm the second payer): Nikos owes each of us 15, and mine shows in "Who owes me"
        val shared = GroupExpense(10, 1, "Dinner", 90_00, paidBy = 2, date = today)
        val payers = listOf(GroupPayer(0, 10, 2, 45_00), GroupPayer(0, 10, 1, 45_00))
        val g2 = GroupUi(Group(1, "Trip"), members, listOf(shared), everyone, emptyList(), payers)
        assertEquals(mapOf(1L to 15_00L, 2L to 15_00L, 3L to -30_00L), g2.balances)
        val o2 = groupOwes(listOf(g2))
        assertEquals(1, o2.size)
        assertTrue(o2[0].theyOweMe); assertEquals(15_00L, o2[0].cents); assertEquals("Nikos", o2[0].name)
        assertEquals(15_00L, summarize(0, emptyList(), emptyList(), emptyList(), today, "EUR").withGroups(o2).receivable["EUR"])
        // two payers who aren't me, split three ways: I owe my third to them
        val them = GroupUi(Group(1, "Trip"), members, listOf(shared), everyone, emptyList(),
            listOf(GroupPayer(0, 10, 2, 45_00), GroupPayer(0, 10, 3, 45_00)))
        assertEquals(30_00L, groupOwes(listOf(them)).filter { !it.theyOweMe }.sumOf { it.cents })
    }

    @Test fun forecastFollowsWhatIsPlanned() {
        val txns = listOf(
            Txn(1, Txn.INCOME, 1000_00, "EUR", "salary", today + 5, repeat = Repeat.encode(Repeat.MONTHLY, 31)),
            Txn(2, Txn.EXPENSE, 400_00, "EUR", "housing", today + 10),
            Txn(3, Txn.EXPENSE, 50_00, "EUR", "food", today - 1),          // past: already in today's balance
        )
        val debts = listOf(Debt(1, 1, "Loan", 200_00, "EUR", theyOweMe = true, dueDate = today + 20))
        val pays = listOf(Payment(1, 1, 50_00))
        val f = forecast(500_00, txns, debts, pays, today, 30, "EUR")
        assertEquals(500_00L, f.start)
        assertEquals(500_00L + 1000_00 - 400_00 + 150_00, f.end)  // salary on Dec 31 (Jan 31 is past the window), rent, the rest of the loan
        assertEquals(1150_00L, f.incoming); assertEquals(400_00L, f.outgoing)
    }

    @Test fun budgetLinesAndUnusualAmounts() {
        assertEquals(80, budgetCrossed(100_00, 70_00, 15_00))
        assertEquals(100, budgetCrossed(100_00, 90_00, 15_00))
        assertEquals(0, budgetCrossed(100_00, 85_00, 5_00))
        assertEquals(0, budgetCrossed(0, 0, 50_00))
        assertTrue(isUnusual(5000_00, listOf(20_00, 35_00, 50_00, 12_00)))
        assertFalse(isUnusual(80_00, listOf(20_00, 35_00, 50_00, 12_00)))
        assertFalse(isUnusual(900_00, emptyList()))
        assertTrue(isUnusual(20000_00, emptyList()))
    }

    @Test fun csvIsSpreadsheetSafe() {
        assertEquals("\"Dinner, drinks\"", csvField("Dinner, drinks"))
        assertEquals("\"say \"\"hi\"\"\"", csvField("say \"hi\""))
        assertEquals("-1234.50", csvAmount(-123450, "EUR"))
        assertEquals("1500", csvAmount(1500, "JPY"))
        val csv = ledgerCsv(listOf("Date", "Type", "Who", "What", "Amount", "Currency", "Tags", "Note"),
            listOf(LedgerRow(today, "Expense", "Food", "Lunch", -12_50, "EUR", "work", "")))
        assertEquals("Date,Type,Who,What,Amount,Currency,Tags,Note\r\n2026-12-26,Expense,Food,Lunch,-12.50,EUR,work,\r\n", csv)
        assertEquals(listOf("trip", "Client A"), parseTags("trip, Client A ,TRIP,"))
        assertTrue(matches("María", "maria")); assertTrue(matches("Μαρία", "μαρια")); assertFalse(matches("Nikos", ""))
    }
}
