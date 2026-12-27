package app.owed.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream

/**
 * Plain JSON backup, written only where the user picks via the system file picker
 * (no storage permission). Not encrypted: keep the file somewhere safe.
 * Reads every earlier backup version (v1 Owed, v2 Economics, v3 Kerma, v4 with groups and photos, v5 with several payers and receipt photos, v6 with books, tags and archived groups).
 */
object Backup {
    private const val FORMAT = "owed"
    private const val VERSION = 6

    /** [photos]: person id → JPEG bytes, stored inside the backup so a restore brings faces back. */
    suspend fun write(dao: OwedDao, out: OutputStream, photos: Map<Long, ByteArray> = emptyMap(), receipts: Map<Long, ByteArray> = emptyMap()) {
        val root = JSONObject()
            .put("app", FORMAT)
            .put("version", VERSION)
            .put("people", JSONArray(dao.allPeople().map {
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("note", it.note)
                    .put("createdAt", it.createdAt)
                    .put("book", it.book)
            }))
            .put("debts", JSONArray(dao.allDebts().map {
                JSONObject()
                    .put("id", it.id)
                    .put("personId", it.personId)
                    .put("title", it.title)
                    .put("amountCents", it.amountCents)
                    .put("currency", it.currency)
                    .put("theyOweMe", it.theyOweMe)
                    .put("createdAt", it.createdAt)
                    .put("dueDate", it.dueDate ?: JSONObject.NULL)
                    .put("note", it.note)
                    .put("cashMoved", it.cashMoved)
                    .put("repeat", it.repeat)
                    .put("remindEvery", it.remindEvery)
                    .put("remindLead", it.remindLead)
                    .put("tags", it.tags)
            }))
            .put("payments", JSONArray(dao.allPayments().map {
                JSONObject()
                    .put("id", it.id)
                    .put("debtId", it.debtId)
                    .put("amountCents", it.amountCents)
                    .put("paidAt", it.paidAt)
                    .put("note", it.note)
            }))
            .put("transactions", JSONArray(dao.allTxns().map {
                JSONObject()
                    .put("id", it.id)
                    .put("kind", it.kind)
                    .put("amountCents", it.amountCents)
                    .put("currency", it.currency)
                    .put("category", it.category)
                    .put("date", it.date)
                    .put("note", it.note)
                    .put("createdAt", it.createdAt)
                    .put("repeat", it.repeat)
                    .put("book", it.book)
                    .put("tags", it.tags)
            }))
            .put("settings", JSONArray(dao.allSettings().map {
                JSONObject().put("key", it.key).put("value", it.value)
            }))
            .put("groups", JSONArray(dao.allGroups().map {
                JSONObject().put("id", it.id).put("name", it.name).put("currency", it.currency).put("createdAt", it.createdAt)
                    .put("book", it.book).put("archived", it.archived)
            }))
            .put("groupMembers", JSONArray(dao.allMembers().map {
                JSONObject().put("id", it.id).put("groupId", it.groupId).put("name", it.name).put("isMe", it.isMe)
            }))
            .put("groupExpenses", JSONArray(dao.allGroupExpenses().map {
                JSONObject().put("id", it.id).put("groupId", it.groupId).put("title", it.title).put("amountCents", it.amountCents)
                    .put("paidBy", it.paidBy).put("date", it.date).put("split", it.split).put("createdAt", it.createdAt)
            }))
            .put("groupShares", JSONArray(dao.allShares().map {
                JSONObject().put("id", it.id).put("expenseId", it.expenseId).put("memberId", it.memberId).put("value", it.value)
            }))
            .put("groupPayers", JSONArray(dao.allPayers().map {
                JSONObject().put("id", it.id).put("expenseId", it.expenseId).put("memberId", it.memberId).put("amountCents", it.amountCents)
            }))
            .put("groupSettlements", JSONArray(dao.allSettlements().map {
                JSONObject().put("id", it.id).put("groupId", it.groupId).put("fromMember", it.fromMember)
                    .put("toMember", it.toMember).put("amountCents", it.amountCents).put("date", it.date)
                    .put("debtId", it.debtId ?: JSONObject.NULL)
            }))
            .put("photos", JSONObject().apply {
                photos.forEach { (id, bytes) -> put(id.toString(), java.util.Base64.getEncoder().encodeToString(bytes)) }
            })
            .put("receipts", JSONObject().apply {
                receipts.forEach { (id, bytes) -> put(id.toString(), java.util.Base64.getEncoder().encodeToString(bytes)) }
            })
        out.bufferedWriter().use { it.write(root.toString(2)) }
    }

    /** Parses everything first; the database is only touched if the whole file is valid. */
    /** Pictures inside a backup: photos (person id, or -group id) and receipts (expense id) → JPEG bytes. */
    class Media(val photos: Map<Long, ByteArray>, val receipts: Map<Long, ByteArray>)

    /** Returns the pictures found in the backup for the caller to put back. */
    suspend fun read(dao: OwedDao, input: InputStream): Media {
        val root = JSONObject(input.bufferedReader().use { it.readText() })
        require(root.optString("app") == FORMAT) { "Not an Owed/Economics backup" }

        val people = root.getJSONArray("people").objects().map {
            Person(
                id = it.getLong("id"),
                name = it.getString("name"),
                note = it.optString("note"),
                createdAt = it.optLong("createdAt", System.currentTimeMillis()),
                book = it.optInt("book", Book.PERSONAL),
            )
        }
        val debts = root.getJSONArray("debts").objects().map {
            Debt(
                id = it.getLong("id"),
                personId = it.getLong("personId"),
                title = it.optString("title"),
                amountCents = it.getLong("amountCents"),
                currency = it.optString("currency", DEFAULT_CURRENCY),
                theyOweMe = it.optBoolean("theyOweMe", true),
                createdAt = it.optLong("createdAt", System.currentTimeMillis()),
                dueDate = if (it.isNull("dueDate")) null else it.getLong("dueDate"),
                note = it.optString("note"),
                cashMoved = it.optBoolean("cashMoved", false),
                repeat = it.optInt("repeat", 0),
                remindEvery = it.optInt("remindEvery", 0),
                remindLead = it.optInt("remindLead", RemindLead.SETTINGS),
                tags = it.optString("tags"),
            )
        }
        val payments = root.getJSONArray("payments").objects().map {
            Payment(
                id = it.getLong("id"),
                debtId = it.getLong("debtId"),
                amountCents = it.getLong("amountCents"),
                paidAt = it.optLong("paidAt", System.currentTimeMillis()),
                note = it.optString("note"),
            )
        }
        val txns = (root.optJSONArray("transactions") ?: JSONArray()).objects().map {
            Txn(
                id = it.getLong("id"),
                kind = if (it.optString("kind") == Txn.INCOME) Txn.INCOME else Txn.EXPENSE,
                amountCents = it.getLong("amountCents"),
                currency = it.optString("currency", DEFAULT_CURRENCY),
                category = it.optString("category"),
                date = it.getLong("date"),
                note = it.optString("note"),
                createdAt = it.optLong("createdAt", System.currentTimeMillis()),
                repeat = it.optInt("repeat", 0),
                book = it.optInt("book", Book.PERSONAL),
                tags = it.optString("tags"),
            )
        }
        val settings = (root.optJSONArray("settings") ?: JSONArray()).objects().map {
            Setting(it.getString("key"), it.getString("value"))
        }
        fun arr(k: String) = (root.optJSONArray(k) ?: JSONArray()).objects()
        val groups = GroupData(
            groups = arr("groups").map { Group(it.getLong("id"), it.getString("name"), it.optString("currency", DEFAULT_CURRENCY), it.optLong("createdAt"),
                it.optInt("book", Book.PERSONAL), it.optBoolean("archived")) },
            members = arr("groupMembers").map { GroupMember(it.getLong("id"), it.getLong("groupId"), it.getString("name"), it.optBoolean("isMe")) },
            expenses = arr("groupExpenses").map {
                GroupExpense(it.getLong("id"), it.getLong("groupId"), it.optString("title"), it.getLong("amountCents"),
                    it.getLong("paidBy"), it.getLong("date"), it.optInt("split"), it.optLong("createdAt"))
            },
            shares = arr("groupShares").map { GroupShare(it.getLong("id"), it.getLong("expenseId"), it.getLong("memberId"), it.getLong("value")) },
            payers = arr("groupPayers").map { GroupPayer(it.getLong("id"), it.getLong("expenseId"), it.getLong("memberId"), it.getLong("amountCents")) },
            settlements = arr("groupSettlements").map {
                GroupSettlement(it.getLong("id"), it.getLong("groupId"), it.getLong("fromMember"), it.getLong("toMember"), it.getLong("amountCents"), it.getLong("date"),
                    if (it.isNull("debtId")) null else it.optLong("debtId"))
            },
        )
        fun pictures(k: String) = root.optJSONObject(k)?.let { o ->
            o.keys().asSequence().mapNotNull { key ->
                runCatching { key.toLong() to java.util.Base64.getDecoder().decode(o.getString(key)) }.getOrNull()
            }.toMap()
        }.orEmpty()
        val photos = pictures("photos")
        val receipts = pictures("receipts")
        require(debts.all { it.amountCents > 0 } && payments.all { it.amountCents > 0 }) { "Invalid amounts" }
        require(groups.expenses.all { it.amountCents > 0 } && groups.settlements.all { it.amountCents > 0 } && groups.payers.all { it.amountCents > 0 }) { "Invalid amounts" }
        dao.replaceAll(people, debts, payments, txns, settings, groups)
        return Media(photos, receipts)
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
