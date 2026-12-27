package app.owed.security

import android.app.NotificationManager
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import app.owed.Contacts
import app.owed.Photos
import app.owed.Receipts
import app.owed.Reminders
import java.io.File
import java.security.KeyStore

/**
 * "Erase all data": only ever runs after the user confirmed twice in Settings.
 * Removes the database (with its WAL files), every setting, the passcode and its key in the secure hardware,
 * scheduled reminders and cached files. Then the app restarts empty.
 */
object Erase {
    fun everything(ctx: Context) {
        val app = ctx.applicationContext
        Reminders.cancelAll(app)
        Contacts.giveBack(app)
        runCatching { app.getSystemService(NotificationManager::class.java).cancelAll() }

        // database files (an open connection keeps working on the deleted file until the restart a moment later)
        val db = DbFile.file(app)
        for (f in listOf(db, File(db.path + ".old"), File(db.path + ".tmp"))) DbFile.deleteWithSidecars(f)
        app.deleteDatabase(DbFile.NAME)

        // settings, passcode, wrapped keys
        val prefsDir = File(app.applicationInfo.dataDir, "shared_prefs")
        prefsDir.listFiles()?.forEach { f ->
            val name = f.name.removeSuffix(".xml")
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
            app.deleteSharedPreferences(name)
        }
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(Passcode.ALIAS)) ks.deleteEntry(Passcode.ALIAS)
        }
        DbFile.forgetOldKey(app)
        app.cacheDir.deleteRecursively()
        Photos.clear(app)
        Receipts.clear(app)
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        AppLock.locked = false
    }
}
