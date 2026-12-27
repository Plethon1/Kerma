package app.owed

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

/**
 * Optional, off by default: suggest people from the phone's contacts while adding someone.
 *
 * - Only display names are read, on this phone, at the moment you type or pick. Nothing else
 *   (numbers, emails, photos) is read, and nothing is copied, cached or sent anywhere.
 * - Only the one name you choose is saved, exactly as if you had typed it.
 * - Turning it off stops all reading at once and, on Android 13+, also hands the permission back.
 * - The "pick from contacts" button uses the system picker, which needs no permission at all:
 *   Android shares only the one contact you tap.
 */
object Contacts {
    private const val PREFS = "contacts"
    private const val KEY_ON = "on"
    const val PERMISSION = Manifest.permission.READ_CONTACTS

    fun granted(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** The user's switch is on and Android still allows it (it can be revoked in system settings). */
    fun isOn(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, false) && granted(ctx)

    fun setOn(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
        if (!on) giveBack(ctx)
    }

    /** Android 13+: return the permission; it is removed the next time the app closes. */
    fun giveBack(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 33 && granted(ctx)) {
            runCatching { ctx.applicationContext.revokeSelfPermissionOnKill(PERMISSION) }
        }
    }

    /** Names that match what was typed (the contacts app's own matching: first names, last names, initials). */
    fun search(ctx: Context, text: String, limit: Int = 8): List<String> {
        val q = text.trim()
        if (q.isEmpty() || !isOn(ctx)) return emptyList()
        val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(q))
        return runCatching {
            ctx.contentResolver.query(
                uri,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                null,
                null,
                ContactsContract.Contacts.SORT_KEY_PRIMARY,
            )?.use { c ->
                val out = LinkedHashSet<String>()
                while (out.size < limit && c.moveToNext()) {
                    c.getString(0)?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it }
                }
                out.toList()
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    /** The name of the one contact chosen in the system picker (its result grants access to that contact only). */
    fun nameOf(ctx: Context, contact: Uri): String? = runCatching {
        ctx.contentResolver.query(
            contact,
            arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
            null,
            null,
            null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0)?.trim()?.takeIf { it.isNotEmpty() } else null }
    }.getOrNull()

    /** The photo of the one contact chosen in the system picker, if it has one. */
    fun photoOf(ctx: Context, contact: Uri): android.graphics.Bitmap? = runCatching {
        ContactsContract.Contacts.openContactPhotoInputStream(ctx.contentResolver, contact, true)?.use {
            android.graphics.BitmapFactory.decodeStream(it)
        }
    }.getOrNull()
}
