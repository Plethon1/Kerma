package app.owed.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream

/**
 * Plain JSON backup, written only where the user picks via the system file picker
 * (no storage permission). Not encrypted: keep the file somewhere safe.
 * Reads every earlier backup version (v1 Owed, v2 Economics, v3 Kerma).
 */
object Backup {
    private const val FORMAT = "owed"
    private const val VERSION = 3

    suspend fun write(dao: OwedDao, out: OutputStream) {
        val root = JSONObject()
            .put("app", FORMAT)
            .put("version", VERSION)
            .put("people", JSONArray(dao.allPeople().map {
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("note", it.note)
                    .put("createdAt", it.createdAt)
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
            }))
            .put("settings", JSONArray(dao.allSettings().map {
                JSONObject().put("key", it.key).put("value", it.value)
            }))
        out.bufferedWriter().use { it.write(root.toString(2)) }
    }

    /** Parses everything first; the database is only touched if the whole file is valid. */
    suspend fun read(dao: OwedDao, input: InputStream) {
        val root = JSONObject(input.bufferedReader().use { it.readText() })
        require(root.optString("app") == FORMAT) { "Not an Owed/Economics backup" }

        val people = root.getJSONArray("people").objects().map {
            Person(
                id = it.getLong("id"),
                name = it.getString("name"),
                note = it.optString("note"),
                createdAt = it.optLong("createdAt", System.currentTimeMillis()),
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
            )
        }
        val settings = (root.optJSONArray("settings") ?: JSONArray()).objects().map {
            Setting(it.getString("key"), it.getString("value"))
        }
        require(debts.all { it.amountCents > 0 } && payments.all { it.amountCents > 0 }) { "Invalid amounts" }
        dao.replaceAll(people, debts, payments, txns, settings)
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
