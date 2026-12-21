package app.owed.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
abstract class OwedDao {
    // ---- observed data
    @Query("SELECT * FROM people ORDER BY name COLLATE NOCASE")
    abstract fun people(): Flow<List<Person>>

    @Query("SELECT * FROM debts")
    abstract fun debts(): Flow<List<Debt>>

    @Query("SELECT * FROM payments ORDER BY paidAt")
    abstract fun payments(): Flow<List<Payment>>

    @Query("SELECT * FROM transactions ORDER BY date DESC, createdAt DESC")
    abstract fun txns(): Flow<List<Txn>>

    @Query("SELECT * FROM settings")
    abstract fun settings(): Flow<List<Setting>>

    // ---- lookups
    @Query("SELECT * FROM people WHERE name = :name COLLATE NOCASE LIMIT 1")
    abstract suspend fun personByName(name: String): Person?

    @Query("SELECT * FROM debts WHERE id = :id")
    abstract suspend fun debt(id: Long): Debt?

    @Query("SELECT * FROM payments WHERE id = :id")
    abstract suspend fun payment(id: Long): Payment?

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM payments WHERE debtId = :debtId")
    abstract suspend fun paidFor(debtId: Long): Long

    @Query("SELECT COALESCE(SUM(amountCents), 0) FROM payments WHERE debtId = :debtId AND id != :exceptId")
    abstract suspend fun paidForExcept(debtId: Long, exceptId: Long): Long

    @Query("SELECT COUNT(*) FROM payments WHERE debtId = :debtId")
    abstract suspend fun paymentCount(debtId: Long): Int

    // ---- raw writes
    @Insert abstract suspend fun insertPerson(person: Person): Long
    @Insert abstract suspend fun insertDebt(debt: Debt): Long
    @Insert abstract suspend fun insertPayment(payment: Payment): Long
    @Insert abstract suspend fun insertTxn(txn: Txn): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun putSetting(setting: Setting)

    @Update abstract suspend fun updatePerson(person: Person)
    @Update abstract suspend fun updateDebt(debt: Debt)
    @Update abstract suspend fun updatePayment(payment: Payment)
    @Update abstract suspend fun updateTxn(txn: Txn)

    @Delete abstract suspend fun deletePerson(person: Person)
    @Delete abstract suspend fun deleteDebt(debt: Debt)
    @Delete abstract suspend fun deletePayment(payment: Payment)
    @Delete abstract suspend fun deleteTxn(txn: Txn)

    // ---- atomic, validated operations (each runs in one SQLite transaction)

    /** Finds or creates the person and inserts the debt in one transaction. */
    @Transaction
    open suspend fun addDebt(name: String, personId: Long?, debt: Debt): Long {
        val clean = name.trim()
        val pid = personId
            ?: personByName(clean)?.id
            ?: insertPerson(Person(name = clean))
        return insertDebt(debt.copy(personId = pid))
    }

    /** Returns false (and writes nothing) if it would overpay the debt. */
    @Transaction
    open suspend fun addPaymentChecked(payment: Payment): Boolean {
        val d = debt(payment.debtId) ?: return false
        if (!Rules.canAddPayment(d.amountCents, paidFor(d.id), payment.amountCents)) return false
        insertPayment(payment)
        return true
    }

    /** Returns false if the edited value would overpay the debt. */
    @Transaction
    open suspend fun updatePaymentChecked(payment: Payment): Boolean {
        val old = payment(payment.id) ?: return false
        val d = debt(old.debtId) ?: return false
        if (!Rules.canEditPayment(d.amountCents, paidForExcept(d.id, old.id), payment.amountCents)) return false
        updatePayment(payment.copy(debtId = old.debtId))
        return true
    }

    /** Returns false if the new amount is below what was already repaid. Direction never changes. */
    @Transaction
    open suspend fun updateDebtChecked(debt: Debt): Boolean {
        val old = debt(debt.id) ?: return false
        if (!Rules.canEditDebtAmount(debt.amountCents, paidFor(old.id))) return false
        // Currency can only change while there are no repayments in the old currency.
        val currency = if (paymentCount(old.id) == 0) debt.currency else old.currency
        updateDebt(debt.copy(personId = old.personId, theyOweMe = old.theyOweMe, currency = currency))
        return true
    }

    // ---- settle & undo support

    @Query("SELECT * FROM payments WHERE debtId = :debtId")
    abstract suspend fun paymentsFor(debtId: Long): List<Payment>

    @Query("DELETE FROM payments WHERE id IN (:ids)")
    abstract suspend fun deletePaymentsByIds(ids: List<Long>)

    @Query("DELETE FROM debts WHERE personId = :personId AND theyOweMe = :theyOweMe")
    abstract suspend fun deleteDebtsSide(personId: Long, theyOweMe: Boolean)

    @Query("SELECT COUNT(*) FROM debts WHERE personId = :personId")
    abstract suspend fun debtCount(personId: Long): Int

    @Query("DELETE FROM people WHERE id = :personId")
    abstract suspend fun deletePersonById(personId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertPersonIfMissing(person: Person): Long

    /** Pays off whatever is left on each debt. Returns the new payment ids (for undo). */
    @Transaction
    open suspend fun settle(debtIds: List<Long>): List<Long> {
        val ids = ArrayList<Long>()
        debtIds.forEach { id ->
            val d = debt(id) ?: return@forEach
            val left = d.amountCents - paidFor(id)
            if (left > 0) ids += insertPayment(Payment(debtId = id, amountCents = left))
        }
        return ids
    }

    /** Removes one side (owed-to-me or I-owe) of a person; the person goes too if nothing is left. */
    @Transaction
    open suspend fun deleteSide(personId: Long, theyOweMe: Boolean) {
        deleteDebtsSide(personId, theyOweMe)
        if (debtCount(personId) == 0) deletePersonById(personId)
    }

    /** Puts deleted rows back exactly as they were (same ids). */
    @Transaction
    open suspend fun restore(person: Person?, debts: List<Debt>, payments: List<Payment>) {
        person?.let { insertPersonIfMissing(it) }
        insertDebts(debts)
        insertPayments(payments)
    }

    // ---- repeating entries

    @Query("SELECT * FROM transactions WHERE `repeat` != 0")
    abstract suspend fun repeatingTxns(): List<Txn>

    @Query("UPDATE transactions SET `repeat` = 0 WHERE id IN (:ids)")
    abstract suspend fun clearRepeat(ids: List<Long>)

    /** Creates the entries of repeating series whose date has come. Returns how many were added. */
    @Transaction
    open suspend fun rollForward(today: Long): Int {
        val r = app.owed.data.rollForward(repeatingTxns(), today)
        if (r.newTxns.isEmpty()) return 0
        clearRepeat(r.clearRepeatIds)
        insertTxns(r.newTxns)
        return r.newTxns.size
    }

    @Query("SELECT value FROM settings WHERE `key` = :key")
    abstract suspend fun setting(key: String): String?

    // ---- backup / restore
    @Query("SELECT * FROM people") abstract suspend fun allPeople(): List<Person>
    @Query("SELECT * FROM debts") abstract suspend fun allDebts(): List<Debt>
    @Query("SELECT * FROM payments") abstract suspend fun allPayments(): List<Payment>
    @Query("SELECT * FROM transactions") abstract suspend fun allTxns(): List<Txn>
    @Query("SELECT * FROM settings") abstract suspend fun allSettings(): List<Setting>
    @Query("DELETE FROM people") abstract suspend fun clearPeople() // cascades to debts + payments
    @Query("DELETE FROM transactions") abstract suspend fun clearTxns()
    @Query("DELETE FROM settings") abstract suspend fun clearSettings()
    @Insert abstract suspend fun insertPeople(items: List<Person>)
    @Insert abstract suspend fun insertDebts(items: List<Debt>)
    @Insert abstract suspend fun insertPayments(items: List<Payment>)
    @Insert abstract suspend fun insertTxns(items: List<Txn>)
    @Insert abstract suspend fun insertSettings(items: List<Setting>)

    /** All-or-nothing: if anything fails, the old data stays untouched. */
    @Transaction
    open suspend fun replaceAll(
        people: List<Person>,
        debts: List<Debt>,
        payments: List<Payment>,
        txns: List<Txn>,
        settings: List<Setting>,
    ) {
        clearPeople(); clearTxns(); clearSettings()
        insertPeople(people)
        insertDebts(debts)
        insertPayments(payments)
        insertTxns(txns)
        insertSettings(settings)
    }
}

@Database(
    entities = [Person::class, Debt::class, Payment::class, Txn::class, Setting::class],
    version = 3,
    exportSchema = true,
)
abstract class OwedDatabase : RoomDatabase() {
    abstract fun dao(): OwedDao

    companion object {
        /** v1 (Owed 1.0) → v2 (Economics 2.0). Additive only: no existing row is changed or lost. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `cashMoved` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `transactions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`amountCents` INTEGER NOT NULL, " +
                        "`currency` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, " +
                        "`date` INTEGER NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `settings` (" +
                        "`key` TEXT NOT NULL, " +
                        "`value` TEXT NOT NULL, " +
                        "PRIMARY KEY(`key`))"
                )
            }
        }

        /** v2 (Economics 2.x) → v3: repeating income / expenses. Additive only. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `repeat` INTEGER NOT NULL DEFAULT 0")
            }
        }

        // No fallbackToDestructiveMigration(): a missing migration crashes loudly
        // instead of silently wiping the user's financial records.
        fun build(context: Context): OwedDatabase =
            Room.databaseBuilder(context, OwedDatabase::class.java, "owed.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
