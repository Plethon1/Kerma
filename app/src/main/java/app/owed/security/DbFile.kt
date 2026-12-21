package app.owed.security

import android.content.Context
import java.io.File
import java.security.KeyStore

/**
 * Where the database lives, plus a little housekeeping left over from the encryption option that
 * test versions 2.5.0–2.5.1 had (removed in 2.5.2). No encryption code is in the app any more.
 */
object DbFile {
    const val NAME = "owed.db"
    private const val OLD_KEY_ALIAS = "kerma_db_wrap"
    private val OLD_PREFS = listOf("db_encrypt", "db_key", "db_crypto_error", "db_crypto_error_detail")
    private val SIDECARS = listOf("-wal", "-shm", "-journal")

    fun file(ctx: Context): File = ctx.getDatabasePath(NAME)

    /** A normal SQLite file starts with "SQLite format 3". Anything else can't be opened by this version. */
    fun isUnreadable(ctx: Context): Boolean {
        val f = file(ctx)
        if (!f.exists() || f.length() < 16) return false
        val head = ByteArray(16)
        f.inputStream().use { if (it.read(head) != 16) return false }
        return !head.contentEquals("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII))
    }

    fun deleteWithSidecars(f: File) {
        f.delete()
        for (s in SIDECARS) File(f.path + s).delete()
    }

    /** Runs before the database is opened: finishes an interrupted old switch and forgets the old key. */
    fun tidy(ctx: Context) {
        val db = file(ctx)
        val old = File(db.path + ".old")
        val tmp = File(db.path + ".tmp")
        if (old.exists()) { if (db.exists() && db.length() > 0) deleteWithSidecars(old) else old.renameTo(db) }
        if (tmp.exists()) deleteWithSidecars(tmp)
        if (!isUnreadable(ctx)) forgetOldKey(ctx)
    }

    fun forgetOldKey(ctx: Context) {
        val p = ctx.applicationContext.getSharedPreferences(Passcode.PREFS, Context.MODE_PRIVATE)
        if (OLD_PREFS.any { p.contains(it) }) p.edit().apply { OLD_PREFS.forEach { remove(it) } }.apply()
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(OLD_KEY_ALIAS)) ks.deleteEntry(OLD_KEY_ALIAS)
        }
    }
}
