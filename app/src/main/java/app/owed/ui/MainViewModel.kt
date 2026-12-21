package app.owed.ui

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.owed.OwedApp
import app.owed.R
import app.owed.Sound
import app.owed.data.Backup
import app.owed.data.BackupCrypto
import app.owed.data.DEFAULT_CURRENCY
import app.owed.data.Debt
import app.owed.data.FeedItem
import app.owed.data.Payment
import app.owed.data.Person
import app.owed.data.PersonUi
import app.owed.data.Setting
import app.owed.data.Summary
import app.owed.data.Txn
import app.owed.data.buildFeed
import app.owed.data.buildPeople
import app.owed.data.customCategories
import app.owed.data.summarize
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

    /** null = still loading. */
    val state: StateFlow<AppState?> =
        combine(debtSide, cashSide) { (people, debts, payments), (txns, settings, day) ->
            val opening = settings.firstOrNull { it.key == Setting.OPENING_CENTS }?.value?.toLongOrNull() ?: 0L
            val main = settings.firstOrNull { it.key == Setting.MAIN_CURRENCY }?.value ?: DEFAULT_CURRENCY
            AppState(
                people = people,
                debts = debts,
                payments = payments,
                txns = txns,
                openingCents = opening,
                owedToMe = buildPeople(people, debts, payments, day, theyOweMe = true),
                iOwe = buildPeople(people, debts, payments, day, theyOweMe = false),
                summary = summarize(opening, debts, payments, txns, day.toEpochDay(), main),
                feed = buildFeed(people, debts, payments, txns, day.toEpochDay()),
                today = day.toEpochDay(),
                customIncome = customCategories(txns, Txn.INCOME),
                customExpense = customCategories(txns, Txn.EXPENSE),
                mainCurrency = main,
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Repeating salary / rent: create entries whose day has come (also after midnight).
        viewModelScope.launch { today.collect { dao.rollForward(it.toEpochDay()) } }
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

    fun addDebt(name: String, personId: Long?, debt: Debt) {
        if (!firstTime("debt|$name|$personId|${debt.amountCents}|${debt.title}|${debt.theyOweMe}")) return
        viewModelScope.launch {
            dao.addDebt(name, personId, debt)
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
            dao.deleteDebt(debt)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_debt_deleted) { dao.restore(null, listOf(debt), pays) }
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
            dao.deletePerson(person)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_person_deleted) { dao.restore(person, debts, pays) }
        }
    }

    /** Swipe-left on a list row: remove only this side (owed-to-me or I-owe) of the person. */
    fun deleteSide(p: PersonUi) {
        val debts = p.debts.map { it.debt }
        val pays = p.debts.flatMap { it.payments }
        viewModelScope.launch {
            dao.deleteSide(p.person.id, p.theyOweMe)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_person_deleted) { dao.restore(p.person, debts, pays) }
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

    fun saveTxn(txn: Txn) {
        if (txn.amountCents <= 0) return
        val clean = txn.copy(note = txn.note.trim())
        if (txn.id == 0L) {
            if (!firstTime("txn|${txn.kind}|${txn.amountCents}|${txn.category}|${txn.date}|${txn.note}")) return
            viewModelScope.launch {
                dao.insertTxn(clean)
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
            viewModelScope.launch { dao.updateTxn(clean) }
        }
    }

    fun deleteTxn(txn: Txn) {
        viewModelScope.launch {
            dao.deleteTxn(txn)
            sounds.play(Sound.TAP)
            offerUndo(R.string.undo_txn_deleted) { dao.insertTxn(txn) }
        }
    }

    fun setOpening(cents: Long) {
        viewModelScope.launch { dao.putSetting(Setting(Setting.OPENING_CENTS, cents.toString())) }
    }

    /** Writes a backup; with a [password] the file is encrypted (AES-256-GCM). The password array is wiped afterwards. */
    fun export(uri: Uri, password: CharArray?, done: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = java.io.ByteArrayOutputStream().also { Backup.write(dao, it) }.toByteArray()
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
                    Backup.read(dao, java.io.ByteArrayInputStream(json))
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
