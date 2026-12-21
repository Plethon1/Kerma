package app.owed.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "people")
data class Person(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "debts",
    foreignKeys = [ForeignKey(
        entity = Person::class,
        parentColumns = ["id"],
        childColumns = ["personId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("personId")],
)
data class Debt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personId: Long,
    val title: String,
    /** Amount in minor units (cents). Never a float. */
    val amountCents: Long,
    val currency: String = "EUR",
    /** true = they owe me (receivable), false = I owe them (liability). */
    val theyOweMe: Boolean = true,
    /** The date of the debt (millis). Editable. */
    val createdAt: Long = System.currentTimeMillis(),
    /** LocalDate.toEpochDay(), or null for no deadline. */
    val dueDate: Long? = null,
    val note: String = "",
    /**
     * Added in DB v2. true = cash actually changed hands when the debt was created
     * (I lent cash from my balance / I borrowed cash into my balance).
     * false = no cash moved (e.g. they owe me for a service), so the balance is untouched.
     */
    @ColumnInfo(defaultValue = "0") val cashMoved: Boolean = false,
)

@Entity(
    tableName = "payments",
    foreignKeys = [ForeignKey(
        entity = Debt::class,
        parentColumns = ["id"],
        childColumns = ["debtId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("debtId")],
)
data class Payment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long,
    val amountCents: Long,
    val paidAt: Long = System.currentTimeMillis(),
    val note: String = "",
)

/** Income or expense. Added in DB v2. Debt repayments are NOT stored here (no double counting). */
@Entity(tableName = "transactions")
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** [Txn.INCOME] or [Txn.EXPENSE]. */
    val kind: String,
    val amountCents: Long,
    val currency: String = "EUR",
    /** Category key, see [Categories]. */
    val category: String,
    /** LocalDate.toEpochDay(). */
    val date: Long,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /**
     * Added in DB v3. 0 = once. Otherwise [Repeat.encode]: kind (1 weekly, 2 monthly, 3 yearly)
     * plus the anchor day of month × 10, so "every 31st" stays on the last day in short months.
     * Only the newest entry of a series carries it; older ones are plain history.
     */
    @ColumnInfo(defaultValue = "0") val repeat: Int = 0,
) {
    val isIncome: Boolean get() = kind == INCOME

    companion object {
        const val INCOME = "IN"
        const val EXPENSE = "OUT"
    }
}

/** Simple key/value settings (e.g. starting balance). Added in DB v2. */
@Entity(tableName = "settings")
data class Setting(
    @PrimaryKey val key: String,
    val value: String,
) {
    companion object {
        const val OPENING_CENTS = "opening_cents"
        const val MAIN_CURRENCY = "main_currency"
    }
}
