package app.owed

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.owed.data.Book
import app.owed.data.DEFAULT_CURRENCY
import app.owed.data.Money
import app.owed.data.Setting
import app.owed.data.buildGroups
import app.owed.data.groupOwes
import app.owed.data.summarize
import app.owed.data.withGroups
import app.owed.security.Passcode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Home-screen widget: what you're owed and what you owe (main currency, open book), plus
 * "+ Owes me" and "+ I owe". With the passcode lock on, the amounts are hidden.
 * It reads the app's own database on the phone; nothing leaves it.
 */
class KermaWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { render(context, manager, ids) } finally { done.finish() }
        }
    }

    companion object {
        const val ACTION_ADD_OWED = "app.owed.action.ADD_OWED"
        const val ACTION_ADD_IOWE = "app.owed.action.ADD_IOWE"
        const val ACTION_ADD_TXN = "app.owed.action.ADD_TXN"

        /** Called when the numbers change in the app. */
        fun refresh(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, KermaWidget::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch { runCatching { render(ctx, mgr, ids) } }
        }

        private fun open(ctx: Context, action: String?, code: Int): PendingIntent =
            PendingIntent.getActivity(
                ctx, code,
                Intent(ctx, MainActivity::class.java).setAction(action ?: Intent.ACTION_MAIN)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        private suspend fun render(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
            val app = ctx.applicationContext as OwedApp
            val locked = Passcode.isOn(ctx)
            var owed = "••••"; var iowe = "••••"
            if (!locked) {
                val dao = app.db.dao()
                val book = if (UiPrefs.mode(ctx) == UiPrefs.MODE_SIMPLE) Book.PERSONAL else UiPrefs.book(ctx)
                val people = dao.allPeople().filter { it.book == book }
                val ids2 = people.map { it.id }.toHashSet()
                val debts = dao.allDebts().filter { it.personId in ids2 }
                val dIds = debts.map { it.id }.toHashSet()
                val payments = dao.allPayments().filter { it.debtId in dIds }
                val settings = dao.allSettings()
                val main = settings.firstOrNull { it.key == Setting.MAIN_CURRENCY }?.value ?: DEFAULT_CURRENCY
                val groups = buildGroups(
                    dao.allGroups().filter { it.book == book }, dao.allMembers(), dao.allGroupExpenses(),
                    dao.allShares(), dao.allSettlements(), dao.allPayers(),
                )
                val s = summarize(0, debts, payments, emptyList(), LocalDate.now().toEpochDay(), main).withGroups(groupOwes(groups))
                val loc = ctx.resources.configuration.locales[0]
                owed = Money.format(s.receivable[main] ?: 0L, main, loc)
                iowe = Money.format(s.payable[main] ?: 0L, main, loc)
            }
            val views = RemoteViews(ctx.packageName, R.layout.widget_kerma).apply {
                setTextViewText(R.id.widget_owed, owed)
                setTextViewText(R.id.widget_iowe, iowe)
                setOnClickPendingIntent(R.id.widget_root, open(ctx, null, 10))
                setOnClickPendingIntent(R.id.widget_add_owed, open(ctx, ACTION_ADD_OWED, 11))
                setOnClickPendingIntent(R.id.widget_add_iowe, open(ctx, ACTION_ADD_IOWE, 12))
            }
            mgr.updateAppWidget(ids, views)
        }
    }
}

/** Long-press on the app icon: Someone owes me · I owe · Income or expense (set on every start, in the current language). */
object Shortcuts {
    fun publish(ctx: Context) = runCatching {
        fun item(id: String, label: Int, icon: Int, action: String) =
            androidx.core.content.pm.ShortcutInfoCompat.Builder(ctx, id)
                .setShortLabel(ctx.getString(label))
                .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(ctx, icon))
                .setIntent(Intent(ctx, MainActivity::class.java).setAction(action))
                .build()
        androidx.core.content.pm.ShortcutManagerCompat.setDynamicShortcuts(
            ctx,
            listOf(
                item("owed", R.string.quick_owes_me, R.drawable.ic_shortcut_in, KermaWidget.ACTION_ADD_OWED),
                item("iowe", R.string.quick_i_owe, R.drawable.ic_shortcut_out, KermaWidget.ACTION_ADD_IOWE),
                item("txn", R.string.quick_txn, R.drawable.ic_shortcut_txn, KermaWidget.ACTION_ADD_TXN),
            ),
        )
    }
}
