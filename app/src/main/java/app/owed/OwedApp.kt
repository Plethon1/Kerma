package app.owed

import android.app.Application
import app.owed.data.OwedDatabase
import app.owed.security.AppLock
import app.owed.security.DbFile

class OwedApp : Application() {
    /** Opened on first use (MainActivity touches it from a background thread). */
    private val dbLazy = lazy {
        DbFile.tidy(this)
        // A file encrypted by a 2.5.0–2.5.1 test build can't be read any more: MainActivity offers to erase it.
        check(!DbFile.isUnreadable(this)) { "unreadable database" }
        OwedDatabase.build(this)
    }
    val db: OwedDatabase by dbLazy
    /** True once the database is open (then screens can show it straight away, e.g. after rotating). */
    val dbOpened: Boolean get() = dbLazy.isInitialized()
    val sounds: Sounds by lazy { Sounds(this) }

    override fun onCreate() {
        super.onCreate()
        AppLock.init(this)
        Reminders.schedule(this) // keeps the optional daily reminder planned (no-op when off)
        Shortcuts.publish(this)  // long-press shortcuts in the current language
    }
}
