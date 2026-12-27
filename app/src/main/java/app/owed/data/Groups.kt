package app.owed.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// Added in DB v4: split bills with a group (a trip, a dinner, a shared flat).
// All amounts are integer cents in the group's currency.

@Entity(tableName = "groups")
data class Group(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val currency: String = "EUR",
    val createdAt: Long = System.currentTimeMillis(),
    /** Added in DB v6. [Book.PERSONAL] or [Book.BUSINESS]. */
    @ColumnInfo(defaultValue = "0") val book: Int = Book.PERSONAL,
    /** Added in DB v6. Settled groups can be tucked away. */
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
)

@Entity(
    tableName = "group_members",
    foreignKeys = [ForeignKey(entity = Group::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("groupId")],
)
data class GroupMember(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val name: String,
    /** The phone's owner. Exactly one per group. */
    val isMe: Boolean = false,
)

@Entity(
    tableName = "group_expenses",
    foreignKeys = [ForeignKey(entity = Group::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("groupId")],
)
data class GroupExpense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val title: String,
    val amountCents: Long,
    val paidBy: Long,
    /** LocalDate.toEpochDay(). */
    val date: Long,
    /** [Split.EQUAL], [Split.EXACT] or [Split.SHARES]. */
    val split: Int = Split.EQUAL,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Who takes part in an expense: for EQUAL value is 1, for EXACT it is cents, for SHARES a weight. */
@Entity(
    tableName = "group_shares",
    foreignKeys = [ForeignKey(entity = GroupExpense::class, parentColumns = ["id"], childColumns = ["expenseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("expenseId")],
)
data class GroupShare(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val expenseId: Long,
    val memberId: Long,
    val value: Long,
)

/** Money paid back inside the group: [fromMember] paid [toMember]. */
@Entity(
    tableName = "group_settlements",
    foreignKeys = [ForeignKey(entity = Group::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("groupId")],
)
data class GroupSettlement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val fromMember: Long,
    val toMember: Long,
    val amountCents: Long,
    val date: Long,
    /**
     * Added in DB v6. Set when this amount was moved out of the group into Who Owes Me / I Owe:
     * the id of the debt it became. The group counts it as paid; the debt carries it on.
     */
    val debtId: Long? = null,
)

/**
 * Added in DB v5: when several people paid one expense, how much each of them paid.
 * The rows add up to the expense amount; with no rows, [GroupExpense.paidBy] paid it all.
 */
@Entity(
    tableName = "group_payers",
    foreignKeys = [ForeignKey(entity = GroupExpense::class, parentColumns = ["id"], childColumns = ["expenseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("expenseId")],
)
data class GroupPayer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val expenseId: Long,
    val memberId: Long,
    val amountCents: Long,
)

object Split {
    const val EQUAL = 0
    const val EXACT = 1
    const val SHARES = 2
}
