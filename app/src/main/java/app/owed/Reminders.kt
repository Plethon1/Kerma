package app.owed

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.owed.data.Money
import app.owed.data.ReminderItem
import app.owed.data.ReminderKind
import app.owed.data.ReminderOptions
import app.owed.data.reminderItems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Optional daily reminders (off by default). One quiet check per day at the chosen hour:
 * debts due today/tomorrow, late payments (not every day) and scheduled money arriving today.
 * Uses an inexact alarm (no alarm permission) and posts nothing when there is nothing to say.
 */
object Reminders {
    private const val KEY_ON = "reminders"
    private const val KEY_HOUR = "reminder_hour"
    private const val KEY_MINUTE = "reminder_minute"
    private const val KEY_LEAD = "reminder_lead"
    private const val KEY_DEADLINES = "reminder_deadlines"
    private const val KEY_MONEY = "reminder_money"
    private const val KEY_LATE = "reminder_late"
    private const val KEY_SOUND = "reminder_sound"
    private const val CHANNEL = "reminders"              // the phone's default notification sound
    private const val CHANNEL_COIN = "reminders_coin"    // Kerma's coin chime
    private const val CHANNEL_SILENT = "reminders_silent"

    /** Reminder sounds: Kerma's coin chime (default), the phone's own sound, or silent. */
    const val SOUND_COIN = 0
    const val SOUND_PHONE = 1
    const val SOUND_SILENT = 2
    private const val NOTIFICATION_ID = 7
    private const val ACTION_CHECK = "app.owed.action.REMINDER_CHECK"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(Sounds.PREFS, Context.MODE_PRIVATE)

    fun isOn(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ON, false)
    fun sound(ctx: Context): Int = prefs(ctx).getInt(KEY_SOUND, SOUND_COIN)
    fun setSound(ctx: Context, v: Int) { prefs(ctx).edit().putInt(KEY_SOUND, v).apply() }

    private fun coinUri(ctx: Context): android.net.Uri =
        android.net.Uri.parse("android.resource://${ctx.packageName}/${R.raw.snd_coin}")

    /**
     * The channel for the chosen sound (Android fixes a channel's sound once it exists, so each
     * sound has its own channel). Made on first use; the phone's settings can still change it.
     */
    private fun channel(ctx: Context): String {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val attrs = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        return when (sound(ctx)) {
            SOUND_PHONE -> CHANNEL.also {
                nm?.createNotificationChannel(NotificationChannel(it, ctx.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_DEFAULT))
            }
            SOUND_SILENT -> CHANNEL_SILENT.also {
                nm?.createNotificationChannel(
                    NotificationChannel(it, ctx.getString(R.string.notif_channel_silent), NotificationManager.IMPORTANCE_LOW).apply {
                        setSound(null, null); enableVibration(false)
                    }
                )
            }
            else -> CHANNEL_COIN.also {
                nm?.createNotificationChannel(
                    NotificationChannel(it, ctx.getString(R.string.notif_channel_coin), NotificationManager.IMPORTANCE_DEFAULT).apply {
                        setSound(coinUri(ctx), attrs); enableVibration(true)
                    }
                )
            }
        }
    }

    /** Plays the chosen reminder sound once, so you hear what you picked. */
    fun preview(ctx: Context) {
        val uri = when (sound(ctx)) {
            SOUND_PHONE -> android.provider.Settings.System.DEFAULT_NOTIFICATION_URI
            SOUND_SILENT -> return
            else -> coinUri(ctx)
        }
        runCatching { android.media.RingtoneManager.getRingtone(ctx, uri)?.play() }
    }
    fun hour(ctx: Context): Int = prefs(ctx).getInt(KEY_HOUR, 9)
    fun minute(ctx: Context): Int = prefs(ctx).getInt(KEY_MINUTE, 0)

    /** What to remind about and how far ahead (saved as e.g. "0,1"). */
    fun options(ctx: Context): ReminderOptions {
        val p = prefs(ctx)
        val lead = p.getString(KEY_LEAD, "0,1").orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
        return ReminderOptions(
            leadDays = lead.ifEmpty { setOf(0) },
            deadlines = p.getBoolean(KEY_DEADLINES, true),
            scheduledMoney = p.getBoolean(KEY_MONEY, true),
            latePayments = p.getBoolean(KEY_LATE, true),
        )
    }

    fun setOptions(ctx: Context, o: ReminderOptions) {
        prefs(ctx).edit()
            .putString(KEY_LEAD, o.leadDays.sorted().joinToString(","))
            .putBoolean(KEY_DEADLINES, o.deadlines)
            .putBoolean(KEY_MONEY, o.scheduledMoney)
            .putBoolean(KEY_LATE, o.latePayments)
            .apply()
    }

    fun setOn(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ON, on).apply()
        schedule(ctx)
    }

    fun setTime(ctx: Context, hour: Int, minute: Int) {
        prefs(ctx).edit().putInt(KEY_HOUR, hour).putInt(KEY_MINUTE, minute).apply()
        schedule(ctx)
    }

    /** Android 13+ needs the user's OK to show notifications. */
    fun needsPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    fun blocked(ctx: Context): Boolean = !NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 1,
        Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_CHECK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** (Re)plans the next daily check, or cancels it when reminders are off. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        if (!isOn(ctx)) {
            am.cancel(pending(ctx))
            return
        }
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        var next = now.toLocalDate().atTime(hour(ctx), minute(ctx)).atZone(ZoneId.systemDefault())
        if (!next.isAfter(now)) next = next.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending(ctx))
    }

    /** Used by "Erase all data". */
    fun cancelAll(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pending(ctx))
        NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID)
    }

    suspend fun check(ctx: Context) {
        if (!isOn(ctx)) return
        val dao = (ctx.applicationContext as OwedApp).db.dao()
        val today = LocalDate.now().toEpochDay()
        dao.rollForward(today) // repeating salary / rent becomes real on its day
        dao.rollForwardDebts(today) // and so do repeating debts
        val items = reminderItems(dao.allPeople(), dao.allDebts(), dao.allPayments(), dao.allTxns(), today, options(ctx))
        if (items.isNotEmpty()) post(ctx, items)
    }

    /** "Send a test reminder" in Settings: shows today's real reminders, or a friendly sample. */
    fun sendTest(ctx: Context) {
        CoroutineScope(Dispatchers.IO).launch { runCatching {
            val dao = (ctx.applicationContext as OwedApp).db.dao()
            val today = LocalDate.now().toEpochDay()
            val items = reminderItems(dao.allPeople(), dao.allDebts(), dao.allPayments(), dao.allTxns(), today, options(ctx))
            if (items.isNotEmpty()) {
                post(ctx, items)
            } else {
                val time = java.time.LocalTime.of(hour(ctx), minute(ctx)).format(
                    java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
                        .withLocale(ctx.resources.configuration.locales[0])
                )
                postText(ctx, ctx.getString(R.string.notif_test_title), ctx.getString(R.string.notif_test_body, time))
            }
        } }
    }

    private fun postText(ctx: Context, title: String, text: String) {
        if (needsPermission(ctx) || blocked(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val channelId = channel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_stat_kerma)
            .setColor(0xFF12B886.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, n)
        } catch (_: SecurityException) {
        }
    }

    private fun line(ctx: Context, i: ReminderItem): String {
        val r = ctx.resources
        val amount = Money.format(i.cents, i.currency, r.configuration.locales[0])
        val what = app.owed.ui.categoryRes(i.title)?.let { r.getString(it) } ?: i.title
        val d = i.days
        return when (i.kind) {
            ReminderKind.OWED_DUE ->
                when (d) {
                    0 -> r.getString(R.string.notif_owed_today, i.name, amount)
                    1 -> r.getString(R.string.notif_owed_tomorrow, i.name, amount)
                    else -> r.getQuantityString(R.plurals.notif_owed_in, d, i.name, amount, d)
                }
            ReminderKind.I_OWE_DUE ->
                when (d) {
                    0 -> r.getString(R.string.notif_i_owe_today, i.name, amount)
                    1 -> r.getString(R.string.notif_i_owe_tomorrow, i.name, amount)
                    else -> r.getQuantityString(R.plurals.notif_i_owe_in, d, i.name, amount, d)
                }
            ReminderKind.INCOME_DUE ->
                when (d) {
                    0 -> r.getString(R.string.notif_income_today, what, amount)
                    1 -> r.getString(R.string.notif_income_tomorrow, what, amount)
                    else -> r.getQuantityString(R.plurals.notif_income_in, d, what, amount, d)
                }
            ReminderKind.EXPENSE_DUE ->
                when (d) {
                    0 -> r.getString(R.string.notif_expense_today, what, amount)
                    1 -> r.getString(R.string.notif_expense_tomorrow, what, amount)
                    else -> r.getQuantityString(R.plurals.notif_expense_in, d, what, amount, d)
                }
            ReminderKind.OWED_OVERDUE -> r.getQuantityString(R.plurals.notif_owed_late, d, i.name, amount, d)
            ReminderKind.I_OWE_OVERDUE -> r.getQuantityString(R.plurals.notif_i_owe_late, d, i.name, amount, d)
            ReminderKind.OWED_NAG -> r.getString(R.string.notif_owed_nag, i.name, amount)
            ReminderKind.I_OWE_NAG -> r.getString(R.string.notif_i_owe_nag, i.name, amount)
        }
    }

    private fun post(ctx: Context, items: List<ReminderItem>) {
        if (needsPermission(ctx) || blocked(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val channelId = channel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val lines = items.map { line(ctx, it) }
        val b = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_stat_kerma)
            .setColor(0xFF12B886.toInt())
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        // On the lock screen (and everywhere while the passcode lock is on) only a neutral line is shown:
        // no names, no amounts.
        val neutral = ctx.resources.getQuantityString(R.plurals.notif_private, items.size, items.size)
        val public = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_stat_kerma)
            .setColor(0xFF12B886.toInt())
            .setContentTitle(ctx.getString(R.string.app_name))
            .setContentText(neutral)
            .build()
        b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)

        if (app.owed.security.Passcode.isOn(ctx)) {
            b.setContentTitle(ctx.getString(R.string.app_name)).setContentText(neutral).setNumber(items.size)
        } else if (items.size == 1) {
            val i = items.first()
            b.setContentTitle(lines.first())
            if (i.title.isNotBlank() && i.kind != ReminderKind.INCOME_DUE && i.kind != ReminderKind.EXPENSE_DUE) {
                b.setContentText(i.title)
            }
            // One-tap friendly nudge for money owed to you
            if (i.kind == ReminderKind.OWED_DUE || i.kind == ReminderKind.OWED_OVERDUE || i.kind == ReminderKind.OWED_NAG) {
                val first = i.name.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
                val amount = Money.format(i.cents, i.currency, ctx.resources.configuration.locales[0])
                val text = ctx.getString(R.string.reminder_text, first, amount) +
                    "\n• " + i.title.ifBlank { ctx.getString(R.string.untitled) } + ": " + amount +
                    "\n\n" + ctx.getString(R.string.reminder_thanks)
                val share = Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null,
                )
                b.addAction(
                    0, ctx.getString(R.string.send_reminder),
                    PendingIntent.getActivity(ctx, 2, share, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                )
            }
        } else {
            val title = ctx.resources.getQuantityString(R.plurals.notif_title_many, items.size, items.size)
            val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
            lines.take(6).forEach { style.addLine(it) }
            b.setContentTitle(title).setContentText(lines.first()).setStyle(style).setNumber(items.size)
        }
        try {
            NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, b.build())
        } catch (_: SecurityException) {
            // Permission was revoked between the check and now: stay quiet.
        }
    }
}

/** Fires the daily check; also re-plans it after a reboot, an app update or a clock change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> Reminders.schedule(ctx)
            else -> {
                val done = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        runCatching { Reminders.check(ctx) } // never crash in the background
                    } finally {
                        Reminders.schedule(ctx)
                        done.finish()
                    }
                }
            }
        }
    }
}
