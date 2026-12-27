package app.owed.ui

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.filterNotNull
import app.owed.KermaWidget
import app.owed.data.Backup
import app.owed.data.Book
import app.owed.data.GroupOwe
import app.owed.data.groupOwes
import app.owed.data.withGroups
import app.owed.data.allTags
import app.owed.data.budgetKey
import app.owed.data.monthSpent
import app.owed.data.budgetCrossed
import app.owed.data.LedgerRow
import app.owed.data.ledgerCsv
import app.owed.data.millisToEpochDay
import app.owed.UiPrefs
import kotlinx.coroutines.flow.MutableSharedFlow
import app.owed.data.BackupCrypto
import app.owed.data.DEFAULT_CURRENCY
import app.owed.data.Debt
import app.owed.data.FeedItem
import app.owed.data.Group
import app.owed.data.GroupExpense
import app.owed.data.GroupMember
import app.owed.data.GroupPayer
import app.owed.data.GroupSettlement
import app.owed.data.GroupShare
import app.owed.data.GroupUi
import app.owed.data.OFFSET_NOTE
import app.owed.data.Payment
import app.owed.data.Person
import app.owed.data.PersonUi
import app.owed.data.Setting
import app.owed.data.Summary
import app.owed.data.Transfer
import app.owed.data.Txn
import app.owed.data.buildFeed
import app.owed.data.buildGroups
import app.owed.data.buildPeople
import app.owed.data.customCategories
import app.owed.data.offsetPayments
import app.owed.data.summarize
import app.owed.Photos
import app.owed.Receipts
import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.owed.OwedApp
import app.owed.R
import app.owed.Sound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Everything the screens show, recomputed from the database on every change. */
data class AppState(
    val people: List<Person>,
    val debts: List<Debt>,
    val payments: List<Payment>,
    val txns: List<Txn>,
    val openingCents: Long,
    val owedToMe: List<PersonUi>,
    val iOwe: List<PersonUi>,
    val summary: Summary,
    val feed: List<FeedItem>,
    /** Today as epoch day: anything after it is scheduled. */
    val today: Long,
    val customIncome: List<String>,
    val customExpense: List<String>,
    /** The user's home currency: starting balance, defaults, totals when empty. */
    val mainCurrency: String,
    val groups: List<GroupUi> = emptyList(),
    /** Which book is open: [Book.PERSONAL] or [Book.BUSINESS]. */
    val book: Int = Book.PERSONAL,
    /** Money owed between you and people in your groups, not yet moved to your lists. */
    val groupOwes: List<GroupOwe> = emptyList(),
    /** Monthly budgets of this book: category → cents (main currency). */
    val budgets: Map<String, Long> = emptyMap(),
    /** Tags used so far, most used first. */
    val tags: List<String> = emptyList(),
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = (app as OwedApp).db.dao()
    private val sounds = (app as OwedApp).sounds

    /** Re-evaluates deadlines when the date changes (app left open past midnight). */
    private val today = flow {
        while (true) {
            emit(LocalDate.now())
            delay(60_000)
        }
    }.distinctUntilChanged()

    private val debtSide = combine(dao.people(), dao.debts(), dao.payments()) { p, d, pay -> Triple(p, d, pay) }
    private val cashSide = combine(dao.txns(), dao.settings(), today) { t, s, day -> Triple(t, s, day) }
    private val expenseSide = combine(dao.groupExpenses(), dao.groupShares(), dao.groupPayers()) { e, sh, py -> Triple(e, sh, py) }
    private val groupSide = combine(dao.groups(), dao.groupMembers(), expenseSide, dao.groupSettlements()) { g, m, (e, sh, py), st ->
        buildGroups(g, m, e, sh, st, py)
    }

    // ---- Simple / Business mode, and which book is open (Business mode only)
    private val _mode = MutableStateFlow(UiPrefs.mode(app))
    val mode: StateFlow<Int> = _mode.asStateFlow()
    private val _book = MutableStateFlow(if (UiPrefs.mode(app) == UiPrefs.MODE_SIMPLE) Book.PERSONAL else UiPrefs.book(app))
    val book: StateFlow<Int> = _book.asStateFlow()

    fun setMode(m: Int) {
        UiPrefs.setMode(getApplication(), m); _mode.value = m
        if (m == UiPrefs.MODE_SIMPLE) setBook(Book.PERSONAL)
    }

    fun setBook(b: Int) { UiPrefs.setBook(getApplication(), b); _book.value = b }

    /** Short messages for the screen (budget warnings and the like). */
    val notices = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** null = still loading. Everything here belongs to the open book. */
    val state: StateFlow<AppState?> =
        combine(debtSide, cashSide, groupSide, _book) { (allPeople, allDebts, allPayments), (allTxns, settings, day), allGroups, b ->
            val people = allPeople.filter { it.book == b }
            val ids = people.map { it.id }.toHashSet()
            val debts = allDebts.filter { it.personId in ids }
            val debtIds = debts.map { it.id }.toHashSet()
            val payments = allPayments.filter { it.debtId in debtIds }
            val txns = allTxns.filter { it.book == b }
            val groups = allGroups.filter { it.group.book == b }
            val openingKey = if (b == Book.PERSONAL) Setting.OPENING_CENTS else Setting.OPENING_CENTS + "_" + b
            val opening = settings.firstOrNull { it.key == openingKey }?.value?.toLongOrNull() ?: 0L
            val main = settings.firstOrNull { it.key == Setting.MAIN_CURRENCY }?.value ?: DEFAULT_CURRENCY
            val owes = groupOwes(groups)
            val prefix = "budget:$b:"
            AppState(
                people = people,
                debts = debts,
                payments = payments,
                txns = txns,
                openingCents = opening,
                owedToMe = buildPeople(people, debts, payments, day, theyOweMe = true),
                iOwe = buildPeople(people, debts, payments, day, theyOweMe = false),
                summary = summarize(opening, debts, payments, txns, day.toEpochDay(), main).withGroups(owes),
                feed = buildFeed(people, debts, payments, txns, day.toEpochDay()),
                today = day.toEpochDay(),
                customIncome = customCategories(txns, Txn.INCOME),
                customExpense = customCategories(txns, Txn.EXPENSE),
                mainCurrency = main,
                groups = groups,
                book = b,
                groupOwes = owes,
                budgets = settings.filter { it.key.startsWith(prefix) }.mapNotNull { s -> s.value.toLongOrNull()?.let { s.key.removePrefix(prefix) to it } }.toMap(),
                tags = allTags(debts, txns),
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Tidy photos of people deleted in an earlier session (never during the undo window)
        viewModelScope.launch(Dispatchers.IO) {
            delay(15_000)
            // people's photos (id) and group photos (-id); receipts by expense id
            runCatching { Photos.prune(getApplication(), dao.allPeople().map { it.id }.toSet() + dao.allGroups().map { -it.id }) }
            runCatching {
                Receipts.prune(getApplication(), dao.allGroupExpenses().map { it.id }.toSet() +
                    dao.allTxns().map { Receipts.txnKey(it.id) } + dao.allDebts().map { Receipts.debtKey(it.id) })
            }
        }
        // keep the home-screen widget in step with the numbers
        viewModelScope.launch {
            state.filterNotNull().map { Triple(it.summary.receivable, it.summary.payable, it.book) }.distinctUntilChanged()
                .collect { KermaWidget.refresh(getApplication()) }
        }
        // Repeating salary / rent: create entries whose day has come (also after midnight).
        viewModelScope.launch {
            today.collect {
                dao.rollForward(it.toEpochDay())
                dao.rollForwardDebts(it.toEpochDay()) // repeating debts appear on their day
            }
        }
    }

    fun setMainCurrency(code: String) {
        viewModelScope.launch { dao.putSetting(Setting(Setting.MAIN_CURRENCY, code)) }
    }

    /** First-run welcome: currency + current balance in one go. */
    fun finishWelcome(code: String, openingCents: Long) {
        viewModelScope.launch {
            dao.putSetting(Setting(Setting.MAIN_CURRENCY, code))
            dao.putSetting(Setting(Setting.OPENING_CENTS, openingCents.toString()))
        }
    }

    // ---- duplicate protection: the same write within 1.5 s (double tap) is ignored
    private var lastSig: String? = null
    private var lastAt = 0L
    private fun firstTime(sig: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (sig == lastSig && now - lastAt < 1_500) return false
        lastSig = sig; lastAt = now
        return true
    }

    fun addDebt(name: String, personId: Long?, debt: Debt, receipt: ByteArray? = null) {
        if (!firstTime("debt|$name|$personId|${debt.amountCents}|${debt.title}|${debt.theyOweMe}")) return
        viewModelScope.launch {
            val id = dao.addDebt(name, personId, debt, _book.value)
            if (receipt != null) withContext(Dispatchers.IO) { Receipts.write(getApplication(), Receipts.debtKey(id), receipt) }
            sounds.play(
                when {
                    debt.cashMoved && debt.theyOweMe -> Sound.LEND     // lent cash
                    debt.cashMoved -> Sound.BORROW                     // borrowed cash
                    else -> Sound.SOFT                                 // just a note of who owes
                }
            )
        }
    }

    fun updateDebt(debt: Debt, done: (Boolean) -> Unit) {
        viewModelScope.launch { done(dao.updateDebtChecked(debt)) }
    }

    fun addPayment(debtId: Long, cents: Long, note: String, done: (Boolean) -> Unit = {}) {
        if (!firstTime("pay|$debtId|$cents|$note")) return
        viewModelScope.launch {
            val ok = dao.addPaymentChecked(Payment(debtId = debtId, amountCents = cents, note = note.trim()))
            if (ok) {
                val d = dao.debt(debtId)
                val paidOff = d != null && dao.paidFor(debtId) >= d.amountCents
                sounds.play(
                    when {
                        paidOff -> Sound.SUCCESS
                        d?.theyOweMe == true -> Sound.REPAID
                        else -> Sound.PAYOUT
                    }
                )
            }
            done(ok)
        }
    }

    fun updatePayment(payment: Payment, done: (Boolean) -> Unit) {
        viewModelScope.launch { done(dao.updatePaymentChecked(payment.copy(note = payment.note.trim()))) }
    }

    // ---- undo: every delete / settle can be reversed for a few seconds

    data class UndoEvent(val stamp: Long, val message: Int, val undo: suspend () -> Unit)

    private val _undo = MutableStateFlow<UndoEvent?>(null)
    val undo: StateFlow<UndoEvent?> = _undo.asStateFlow()
    private var undoTimer: Job? = null

    private fun offerUndo(message: Int, undo: suspend () -> Unit) {
        val ev = UndoEvent(SystemClock.elapsedRealtime(), message, undo)
        _undo.value = ev
        undoTimer?.cancel()
        undoTimer = viewModelScope.launch {
            delay(5_000)
            if (_undo.value === ev) _undo.value = null
        }
    }

    fun performUndo() {
        val ev = _undo.value ?: return
        _undo.value = null
        sounds.play(Sound.TAP)
        viewModelScope.launch { ev.undo() }
    }

    fun deleteDebt(debt: Debt) {
        viewModelScope.launch {
            val pays = dao.paymentsFor(debt.id)
            val links = dao.settlementsForDebts(listOf(debt.id))
            dao.deleteSettlementsForDebts(listOf(debt.id)) // a debt moved from a group goes back to the group
            dao.deleteDebt(debt)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_debt_deleted) { dao.restore(null, listOf(debt), pays); dao.insertSettlements(links) }
        }
    }

    fun deletePayment(payment: Payment) {
        viewModelScope.launch {
            dao.deletePayment(payment)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_payment_deleted) { dao.addPaymentChecked(payment) }
        }
    }

    /** Deletes the person and everything about them (both sides). */
    fun deletePerson(person: Person) {
        viewModelScope.launch {
            val debts = dao.allDebts().filter { it.personId == person.id }
            val pays = debts.flatMap { dao.paymentsFor(it.id) }
            val links = dao.settlementsForDebts(debts.map { it.id })
            dao.deleteSettlementsForDebts(debts.map { it.id })
            dao.deletePerson(person)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_person_deleted) { dao.restore(person, debts, pays); dao.insertSettlements(links) }
        }
    }

    /** Swipe-left on a list row: remove only this side (owed-to-me or I-owe) of the person. */
    fun deleteSide(p: PersonUi) {
        val debts = p.debts.map { it.debt }
        val pays = p.debts.flatMap { it.payments }
        viewModelScope.launch {
            val links = dao.settlementsForDebts(debts.map { it.id })
            dao.deleteSettlementsForDebts(debts.map { it.id })
            dao.deleteSide(p.person.id, p.theyOweMe)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_person_deleted) { dao.restore(p.person, debts, pays); dao.insertSettlements(links) }
        }
    }

    /** "Paid in full" for one or more debts, with undo. */
    fun settle(debtIds: List<Long>) {
        if (debtIds.isEmpty() || !firstTime("settle|$debtIds")) return
        viewModelScope.launch {
            val ids = dao.settle(debtIds)
            if (ids.isNotEmpty()) {
                sounds.play(Sound.SUCCESS)
                offerUndo(R.string.undo_settled) { dao.deletePaymentsByIds(ids) }
            }
        }
    }

    fun renamePerson(person: Person, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { dao.updatePerson(person.copy(name = clean)) }
    }

    fun saveTxn(txn: Txn, receipt: ByteArray? = null, removeReceipt: Boolean = false) {
        if (txn.amountCents <= 0) return
        val clean = txn.copy(note = txn.note.trim(), tags = app.owed.data.parseTags(txn.tags).joinToString(", "),
            book = if (txn.id == 0L) _book.value else txn.book)
        if (txn.id == 0L) {
            if (!firstTime("txn|${txn.kind}|${txn.amountCents}|${txn.category}|${txn.date}|${txn.note}")) return
            viewModelScope.launch {
                val s = state.value
                val spentBefore = if (!clean.isIncome && s != null && clean.currency == s.mainCurrency) monthSpent(s.txns, clean.category, clean.currency, s.today) else 0L
                val id = dao.insertTxn(clean)
                if (receipt != null) withContext(Dispatchers.IO) { Receipts.write(getApplication(), Receipts.txnKey(id), receipt) }
                // budget lines: a gentle note at 80% and at 100% of this month's budget
                val budget = s?.budgets?.get(clean.category) ?: 0L
                if (s != null && !clean.isIncome && clean.date <= s.today && clean.currency == s.mainCurrency) {
                    when (budgetCrossed(budget, spentBefore, clean.amountCents)) {
                        80 -> notices.tryEmit(getApplication<Application>().getString(R.string.budget_80, app.owed.ui.categoryName(getApplication(), clean.category)))
                        100 -> notices.tryEmit(getApplication<Application>().getString(R.string.budget_100, app.owed.ui.categoryName(getApplication(), clean.category)))
                    }
                }
                val today = java.time.LocalDate.now().toEpochDay()
                sounds.play(
                    when {
                        txn.date > today -> Sound.SOFT          // scheduled: not money yet
                        txn.isIncome -> Sound.INCOME
                        else -> Sound.EXPENSE
                    }
                )
            }
        } else {
            viewModelScope.launch {
                dao.updateTxn(clean)
                withContext(Dispatchers.IO) {
                    when {
                        receipt != null -> Receipts.write(getApplication(), Receipts.txnKey(clean.id), receipt)
                        removeReceipt -> Receipts.delete(getApplication(), Receipts.txnKey(clean.id))
                    }
                }
            }
        }
    }

    /** Receipt photo of a debt, kept on the phone (null takes it away). */
    fun setDebtReceipt(debtId: Long, bytes: ByteArray?) {
        viewModelScope.launch(Dispatchers.IO) {
            if (bytes != null) Receipts.write(getApplication(), Receipts.debtKey(debtId), bytes)
            else Receipts.delete(getApplication(), Receipts.debtKey(debtId))
        }
    }

    /** Monthly budget for a category in the open book (null or 0 removes it). */
    fun setBudget(category: String, cents: Long?) {
        val key = budgetKey(_book.value, category)
        viewModelScope.launch { if (cents == null || cents <= 0) dao.deleteSetting(key) else dao.putSetting(Setting(key, cents.toString())) }
    }

    fun deleteTxn(txn: Txn) {
        viewModelScope.launch {
            dao.deleteTxn(txn)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_txn_deleted) { dao.insertTxn(txn) }
        }
    }

    fun setOpening(cents: Long) {
        val b = _book.value
        val key = if (b == Book.PERSONAL) Setting.OPENING_CENTS else Setting.OPENING_CENTS + "_" + b
        viewModelScope.launch { dao.putSetting(Setting(key, cents.toString())) }
    }

    // ---- both directions with one person

    /** You owe each other in [currency]: cancel the smaller side on both sides at once. */
    fun offset(personId: Long, currency: String) {
        viewModelScope.launch {
            val st = state.value ?: return@launch
            val pays = offsetPayments(personId, st.debts, st.payments, currency, System.currentTimeMillis())
            if (pays.isEmpty()) return@launch
            dao.addPayments(pays)
            sounds.play(Sound.SUCCESS)
            offerUndo(R.string.undo_offset) { dao.deletePaymentsByIds(dao.allPayments().filter { p -> pays.any { it.debtId == p.debtId && it.paidAt == p.paidAt && p.note == OFFSET_NOTE } }.map { it.id }) }
        }
    }

    // ---- groups

    fun createGroup(name: String, currency: String, me: String, others: List<String>, done: (Long) -> Unit = {}) {
        if (!firstTime("group|$name|${others.joinToString()}")) return
        viewModelScope.launch {
            val id = dao.createGroup(Group(name = name.trim(), currency = currency, book = _book.value), me, others.map { it.trim() }.filter { it.isNotEmpty() })
            sounds.play(Sound.SOFT)
            done(id)
        }
    }

    fun renameGroup(g: Group, name: String) = viewModelScope.launch { dao.updateGroup(g.copy(name = name.trim())) }

    fun addMembers(groupId: Long, names: List<String>) = viewModelScope.launch {
        dao.insertMembers(names.map { it.trim() }.filter { it.isNotEmpty() }.map { GroupMember(groupId = groupId, name = it) })
    }

    fun deleteGroup(g: GroupUi) {
        viewModelScope.launch {
            dao.deleteGroup(g.group)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_group_deleted) {
                dao.replaceGroup(g)
            }
        }
    }

    /** [receipt]: new picture bytes, [removeReceipt]: take the old one away; otherwise the receipt stays as it is. */
    fun saveGroupExpense(e: GroupExpense, shares: List<GroupShare>, payers: List<GroupPayer>, receipt: ByteArray? = null, removeReceipt: Boolean = false) {
        if (e.id == 0L && !firstTime("gexp|${e.groupId}|${e.amountCents}|${e.title}")) return
        viewModelScope.launch {
            val id = dao.saveGroupExpense(e, shares, payers)
            withContext(Dispatchers.IO) {
                when {
                    receipt != null -> Receipts.write(getApplication(), id, receipt)
                    removeReceipt -> Receipts.delete(getApplication(), id)
                }
            }
            sounds.play(Sound.EXPENSE)
        }
    }

    fun deleteGroupExpense(g: GroupUi, e: GroupExpense) {
        val shares = g.shares.filter { it.expenseId == e.id }
        val payers = g.payers.filter { it.expenseId == e.id }
        viewModelScope.launch {
            dao.deleteGroupExpense(e)
            sounds.play(Sound.TAP)
            // back with the same id, so its receipt (kept until the next clean-up) shows again
            offerUndo(R.string.undo_expense_deleted) { dao.restoreGroupExpense(e, shares, payers) }
        }
    }

    fun setReceipt(expenseId: Long, bytes: ByteArray?) {
        viewModelScope.launch(Dispatchers.IO) {
            if (bytes != null) Receipts.write(getApplication(), expenseId, bytes) else Receipts.delete(getApplication(), expenseId)
        }
    }

    /** A payment inside the group; [cents] may be less than the whole transfer (a partial payment). */
    fun recordSettlement(groupId: Long, t: Transfer, cents: Long = t.cents) {
        if (cents <= 0 || cents > t.cents) return
        viewModelScope.launch {
            val id = dao.insertSettlement(GroupSettlement(groupId = groupId, fromMember = t.from, toMember = t.to, amountCents = cents, date = LocalDate.now().toEpochDay()))
            sounds.play(Sound.SUCCESS)
            offerUndo(R.string.undo_settled) { dao.deleteSettlementById(id) }
        }
    }

    fun deleteSettlement(s: GroupSettlement) {
        viewModelScope.launch {
            // a "moved to your lists" row: its debt goes too, so the amount is back in the group (counted once)
            val debt = s.debtId?.let { dao.debt(it) }
            val pays = debt?.let { dao.paymentsFor(it.id) }.orEmpty()
            if (debt != null) dao.deleteDebt(debt)
            dao.deleteSettlementById(s.id)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_payment_deleted) {
                if (debt != null) dao.restore(null, listOf(debt), pays)
                dao.insertSettlements(listOf(s))
            }
        }
    }

    /** One tap: this group amount becomes a normal debt in Who Owes Me / I Owe, named after the group. */
    fun moveGroupOwes(owes: List<GroupOwe>) {
        if (owes.isEmpty() || !firstTime("move|" + owes.joinToString { "${it.groupId}:${it.memberId}:${it.cents}" })) return
        viewModelScope.launch {
            val now = System.currentTimeMillis(); val today = LocalDate.now().toEpochDay()
            val made = owes.map { o -> o to dao.moveGroupOwe(o, _book.value, now, today) }
            sounds.play(Sound.SOFT)
            offerUndo(R.string.undo_moved) {
                made.forEach { (_, debtId) ->
                    dao.deleteSettlementsForDebts(listOf(debtId))
                    dao.debt(debtId)?.let { dao.deleteDebt(it) }
                }
            }
        }
    }

    fun archiveGroup(g: Group, archived: Boolean) {
        viewModelScope.launch { dao.setGroupArchived(g.id, archived); sounds.play(Sound.TAP) }
    }

    /** Your accountant's CSV: every dated money event of the open book. */
    fun exportCsv(uri: Uri, done: (Boolean) -> Unit) {
        val s = state.value ?: return done(false)
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val a = getApplication<Application>()
                    val names = s.people.associate { it.id to it.name }
                    val byId = s.debts.associateBy { it.id }
                    val rows = ArrayList<LedgerRow>()
                    s.txns.filter { it.date <= s.today }.forEach { t ->
                        rows += LedgerRow(t.date, a.getString(if (t.isIncome) R.string.csv_income else R.string.csv_expense),
                            app.owed.ui.categoryName(a, t.category), t.note, if (t.isIncome) t.amountCents else -t.amountCents, t.currency, t.tags, "")
                    }
                    s.debts.forEach { d ->
                        val day = millisToEpochDay(d.createdAt)
                        val type = a.getString(when {
                            d.theyOweMe && d.cashMoved -> R.string.csv_lent
                            d.theyOweMe -> R.string.csv_owed_to_me
                            d.cashMoved -> R.string.csv_borrowed
                            else -> R.string.csv_i_owe
                        })
                        // cash that moved changes the balance; a plain "owes me" does not
                        val cents = when { !d.cashMoved -> 0L; d.theyOweMe -> -d.amountCents; else -> d.amountCents }
                        rows += LedgerRow(day, type, names[d.personId].orEmpty(), d.title, cents, d.currency, d.tags,
                            a.getString(R.string.csv_amount_owed, csvAmountText(d.amountCents, d.currency)))
                    }
                    s.payments.forEach { p ->
                        val d = byId[p.debtId] ?: return@forEach
                        rows += LedgerRow(millisToEpochDay(p.paidAt), a.getString(if (d.theyOweMe) R.string.csv_repaid_to_me else R.string.csv_i_repaid),
                            names[d.personId].orEmpty(), d.title, if (d.theyOweMe) p.amountCents else -p.amountCents, d.currency, d.tags, p.note)
                    }
                    val header = listOf(R.string.csv_date, R.string.csv_type, R.string.csv_who, R.string.csv_what, R.string.csv_amount,
                        R.string.csv_currency, R.string.csv_tags, R.string.csv_note).map { a.getString(it) }
                    // a BOM so spreadsheet apps read Greek and other scripts correctly
                    val text = "\uFEFF" + ledgerCsv(header, rows)
                    a.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }.isSuccess
            }
            done(ok)
        }
    }

    private fun csvAmountText(cents: Long, cur: String) = app.owed.data.csvAmount(cents, cur) + " " + cur

    /** Only someone with nothing recorded in the group can be removed, so no total ever changes by itself. */
    fun removeMember(g: GroupUi, memberId: Long) {
        val used = g.expenses.any { it.paidBy == memberId } || g.payers.any { it.memberId == memberId } || g.shares.any { it.memberId == memberId && it.value > 0 } ||
            g.settlements.any { it.fromMember == memberId || it.toMember == memberId }
        if (used || g.members.firstOrNull { it.id == memberId }?.isMe == true) return
        viewModelScope.launch { dao.deleteMember(memberId); sounds.play(Sound.TAP) }
    }

    /** Writes a backup; with a [password] the file is encrypted (AES-256-GCM). The password array is wiped afterwards. */
    fun export(uri: Uri, password: CharArray?, done: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val photos = Photos.all(getApplication())
                    val receipts = Receipts.all(getApplication())
                    val json = java.io.ByteArrayOutputStream().also { Backup.write(dao, it, photos, receipts) }.toByteArray()
                    val bytes = if (password != null && password.isNotEmpty()) BackupCrypto.encrypt(json, password) else json
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
                }.isSuccess
            }
            password?.fill('\u0000')
            done(ok)
        }
    }

    fun restore(uri: Uri, password: CharArray?, done: (RestoreResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val data = getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    val json = if (BackupCrypto.isEncrypted(data)) {
                        if (password == null) return@withContext RestoreResult.NEEDS_PASSWORD
                        BackupCrypto.decrypt(data, password)
                    } else data
                    val media = Backup.read(dao, java.io.ByteArrayInputStream(json))
                    Photos.replaceAll(getApplication(), media.photos)
                    Receipts.replaceAll(getApplication(), media.receipts)
                    RestoreResult.OK
                } catch (e: BackupCrypto.WrongPasswordException) {
                    RestoreResult.WRONG_PASSWORD
                } catch (e: Exception) {
                    RestoreResult.FAILED
                }
            }
            password?.fill('\u0000')
            done(result)
        }
    }
}

enum class RestoreResult { OK, NEEDS_PASSWORD, WRONG_PASSWORD, FAILED }
