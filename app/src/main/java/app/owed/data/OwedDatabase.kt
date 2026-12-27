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
    @Query("SELECT * FROM people WHERE name = :name COLLATE NOCASE AND book = :book LIMIT 1")
    abstract suspend fun personByName(name: String, book: Int = Book.PERSONAL): Person?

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
    open suspend fun addDebt(name: String, personId: Long?, debt: Debt, book: Int = Book.PERSONAL): Long {
        val clean = name.trim()
        val pid = personId
            ?: personByName(clean, book)?.id
            ?: insertPerson(Person(name = clean, book = book))
        return insertDebt(debt.copy(personId = pid))
    }

    /**
     * Moves an amount out of a group into Who Owes Me / I Owe, in one step: a normal debt named
     * after the group, and a matching group payment that points at it (so it counts only once).
     * Returns the new debt id.
     */
    @Transaction
    open suspend fun moveGroupOwe(o: GroupOwe, book: Int, now: Long, today: Long): Long {
        val debtId = addDebt(
            o.name, null,
            Debt(personId = 0, title = o.groupName, amountCents = o.cents, currency = o.currency,
                theyOweMe = o.theyOweMe, createdAt = now, cashMoved = false),
            book,
        )
        insertSettlement(GroupSettlement(groupId = o.groupId, fromMember = o.transfer.from, toMember = o.transfer.to,
            amountCents = o.cents, date = today, debtId = debtId))
        return debtId
    }

    @Query("SELECT * FROM group_settlements WHERE debtId IN (:ids)") abstract suspend fun settlementsForDebts(ids: List<Long>): List<GroupSettlement>
    @Query("DELETE FROM group_settlements WHERE debtId IN (:ids)") abstract suspend fun deleteSettlementsForDebts(ids: List<Long>)
    @Query("UPDATE `groups` SET archived = :archived WHERE id = :id") abstract suspend fun setGroupArchived(id: Long, archived: Boolean)
    @Query("DELETE FROM settings WHERE `key` = :key") abstract suspend fun deleteSetting(key: String)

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

    // ---- repeating debts
    @Query("SELECT * FROM debts WHERE `repeat` != 0")
    abstract suspend fun repeatingDebts(): List<Debt>

    @Query("UPDATE debts SET `repeat` = 0 WHERE id IN (:ids)")
    abstract suspend fun clearDebtRepeat(ids: List<Long>)

    @Transaction
    open suspend fun rollForwardDebts(today: Long): Int {
        val r = app.owed.data.rollForwardDebts(repeatingDebts(), today)
        if (r.newDebts.isEmpty()) return 0
        clearDebtRepeat(r.clearRepeatIds)
        insertDebts(r.newDebts)
        return r.newDebts.size
    }

    @Transaction
    open suspend fun addPayments(items: List<Payment>) { insertPayments(items) }

    // ---- groups
    @Query("SELECT * FROM `groups`") abstract fun groups(): Flow<List<Group>>
    @Query("SELECT * FROM group_members") abstract fun groupMembers(): Flow<List<GroupMember>>
    @Query("SELECT * FROM group_expenses") abstract fun groupExpenses(): Flow<List<GroupExpense>>
    @Query("SELECT * FROM group_shares") abstract fun groupShares(): Flow<List<GroupShare>>
    @Query("SELECT * FROM group_settlements") abstract fun groupSettlements(): Flow<List<GroupSettlement>>
    @Query("SELECT * FROM group_payers") abstract fun groupPayers(): Flow<List<GroupPayer>>

    @Insert abstract suspend fun insertGroup(g: Group): Long
    @Insert abstract suspend fun insertMembers(items: List<GroupMember>): List<Long>
    @Insert abstract suspend fun insertGroupExpense(e: GroupExpense): Long
    @Insert abstract suspend fun insertShares(items: List<GroupShare>)
    @Insert abstract suspend fun insertPayers(items: List<GroupPayer>)
    @Query("DELETE FROM group_payers WHERE expenseId = :expenseId") abstract suspend fun clearPayers(expenseId: Long)
    @Insert abstract suspend fun insertSettlement(s: GroupSettlement): Long
    @Update abstract suspend fun updateGroup(g: Group)
    @Update abstract suspend fun updateGroupExpense(e: GroupExpense)
    @Delete abstract suspend fun deleteGroup(g: Group)
    @Delete abstract suspend fun deleteGroupExpense(e: GroupExpense)
    @Delete abstract suspend fun deleteSettlement(s: GroupSettlement)
    @Query("DELETE FROM group_shares WHERE expenseId = :expenseId") abstract suspend fun clearShares(expenseId: Long)
    @Query("DELETE FROM group_members WHERE id = :id") abstract suspend fun deleteMember(id: Long)

    @Transaction
    open suspend fun createGroup(group: Group, me: String, others: List<String>): Long {
        val id = insertGroup(group)
        insertMembers(listOf(GroupMember(groupId = id, name = me, isMe = true)) + others.map { GroupMember(groupId = id, name = it) })
        return id
    }

    /** Saves an expense, who shares it and (when several) who paid it, as one step. */
    @Transaction
    open suspend fun saveGroupExpense(e: GroupExpense, shares: List<GroupShare>, payers: List<GroupPayer> = emptyList()): Long {
        val id = if (e.id == 0L) insertGroupExpense(e) else { updateGroupExpense(e); clearShares(e.id); clearPayers(e.id); e.id }
        insertShares(shares.map { it.copy(id = 0, expenseId = id) })
        insertPayers(payers.map { it.copy(id = 0, expenseId = id) })
        return id
    }

    /** Undo for a deleted expense: back with its own id, so its receipt photo comes back too. */
    @Transaction
    open suspend fun restoreGroupExpense(e: GroupExpense, shares: List<GroupShare>, payers: List<GroupPayer>) {
        insertGroupExpenses(listOf(e))
        insertShares(shares)
        insertPayers(payers)
    }

    @Query("DELETE FROM group_settlements WHERE id = :id") abstract suspend fun deleteSettlementById(id: Long)

    /** Undo for a deleted group: puts it back exactly as it was. */
    @Transaction
    open suspend fun replaceGroup(g: GroupUi) {
        insertGroups(listOf(g.group))
        insertMembers(g.members)
        insertGroupExpenses(g.expenses)
        insertShares(g.shares)
        insertPayers(g.payers)
        insertSettlements(g.settlements)
    }

    @Query("SELECT * FROM `groups`") abstract suspend fun allGroups(): List<Group>
    @Query("SELECT * FROM group_payers") abstract suspend fun allPayers(): List<GroupPayer>
    @Query("SELECT * FROM group_members") abstract suspend fun allMembers(): List<GroupMember>
    @Query("SELECT * FROM group_expenses") abstract suspend fun allGroupExpenses(): List<GroupExpense>
    @Query("SELECT * FROM group_shares") abstract suspend fun allShares(): List<GroupShare>
    @Query("SELECT * FROM group_settlements") abstract suspend fun allSettlements(): List<GroupSettlement>
    @Query("DELETE FROM `groups`") abstract suspend fun clearGroups() // cascades to members, expenses, shares, settlements
    @Insert abstract suspend fun insertGroups(items: List<Group>)
    @Insert abstract suspend fun insertGroupExpenses(items: List<GroupExpense>)
    @Insert abstract suspend fun insertSettlements(items: List<GroupSettlement>)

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
        groups: GroupData = GroupData(),
    ) {
        clearPeople(); clearTxns(); clearSettings(); clearGroups()
        insertPeople(people)
        insertDebts(debts)
        insertPayments(payments)
        insertTxns(txns)
        insertSettings(settings)
        insertGroups(groups.groups)
        insertMembers(groups.members)
        insertGroupExpenses(groups.expenses)
        insertShares(groups.shares)
        insertPayers(groups.payers)
        insertSettlements(groups.settlements)
    }
}

@Database(
    entities = [
        Person::class, Debt::class, Payment::class, Txn::class, Setting::class,
        Group::class, GroupMember::class, GroupExpense::class, GroupShare::class, GroupSettlement::class,
        GroupPayer::class,
    ],
    version = 6,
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

        /** v3 → v4: repeating debts, "remind until paid", and groups. Additive only. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `repeat` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `remindEvery` INTEGER NOT NULL DEFAULT 0")
                V4_TABLES.forEach { db.execSQL(it) }
            }
        }

        /** v4 → v5: several people can pay one group expense; each debt can have its own deadline reminder. Additive only. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `remindLead` INTEGER NOT NULL DEFAULT -1")
                V5_TABLES.forEach { db.execSQL(it) }
            }
        }

        /** v5 → v6: personal / business books, tags, archived groups, group debts moved to your lists. Additive only. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `people` ADD COLUMN `book` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `book` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `debts` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `groups` ADD COLUMN `book` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `groups` ADD COLUMN `archived` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `group_settlements` ADD COLUMN `debtId` INTEGER")
            }
        }

        // No fallbackToDestructiveMigration(): a missing migration crashes loudly
        // instead of silently wiping the user's financial records.
        fun build(context: Context): OwedDatabase =
            Room.databaseBuilder(context, OwedDatabase::class.java, "owed.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()
    }
}

/** Everything in the groups tables, for backups. */
data class GroupData(
    val groups: List<Group> = emptyList(),
    val members: List<GroupMember> = emptyList(),
    val expenses: List<GroupExpense> = emptyList(),
    val shares: List<GroupShare> = emptyList(),
    val settlements: List<GroupSettlement> = emptyList(),
    val payers: List<GroupPayer> = emptyList(),
)

/** Filled in from Room's own schema (schemas/…/4.json) so the migration matches it exactly. */
internal val V4_TABLES: List<String> = listOf(
    "CREATE TABLE IF NOT EXISTS `groups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `currency` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
    "CREATE TABLE IF NOT EXISTS `group_members` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `groupId` INTEGER NOT NULL, `name` TEXT NOT NULL, `isMe` INTEGER NOT NULL, FOREIGN KEY(`groupId`) REFERENCES `groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_group_members_groupId` ON `group_members` (`groupId`)",
    "CREATE TABLE IF NOT EXISTS `group_expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `groupId` INTEGER NOT NULL, `title` TEXT NOT NULL, `amountCents` INTEGER NOT NULL, `paidBy` INTEGER NOT NULL, `date` INTEGER NOT NULL, `split` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`groupId`) REFERENCES `groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_group_expenses_groupId` ON `group_expenses` (`groupId`)",
    "CREATE TABLE IF NOT EXISTS `group_shares` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `expenseId` INTEGER NOT NULL, `memberId` INTEGER NOT NULL, `value` INTEGER NOT NULL, FOREIGN KEY(`expenseId`) REFERENCES `group_expenses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_group_shares_expenseId` ON `group_shares` (`expenseId`)",
    "CREATE TABLE IF NOT EXISTS `group_settlements` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `groupId` INTEGER NOT NULL, `fromMember` INTEGER NOT NULL, `toMember` INTEGER NOT NULL, `amountCents` INTEGER NOT NULL, `date` INTEGER NOT NULL, FOREIGN KEY(`groupId`) REFERENCES `groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_group_settlements_groupId` ON `group_settlements` (`groupId`)",
)

/** Filled in from Room's own schema (schemas/…/5.json) so the migration matches it exactly. */
internal val V5_TABLES: List<String> = listOf(
    "CREATE TABLE IF NOT EXISTS `group_payers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `expenseId` INTEGER NOT NULL, `memberId` INTEGER NOT NULL, `amountCents` INTEGER NOT NULL, FOREIGN KEY(`expenseId`) REFERENCES `group_expenses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_group_payers_expenseId` ON `group_payers` (`expenseId`)",
)
