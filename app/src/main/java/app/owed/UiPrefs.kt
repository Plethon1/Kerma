package app.owed

import android.content.Context

/** Small screen preferences: Simple or Business mode, the open book, tips already shown, the intro. */
object UiPrefs {
    const val MODE_SIMPLE = 0
    const val MODE_BUSINESS = 1

    private const val KEY_MODE = "ui_mode"
    private const val KEY_BOOK = "ui_book"
    private const val KEY_TIPS = "ui_tips_seen"

    private fun p(ctx: Context) = ctx.getSharedPreferences(Sounds.PREFS, Context.MODE_PRIVATE)

    /** Existing users keep the full app; new users choose on the welcome screens. */
    fun mode(ctx: Context): Int = p(ctx).getInt(KEY_MODE, MODE_BUSINESS)
    fun setMode(ctx: Context, m: Int) { p(ctx).edit().putInt(KEY_MODE, m).apply() }

    fun book(ctx: Context): Int = p(ctx).getInt(KEY_BOOK, 0)
    fun setBook(ctx: Context, b: Int) { p(ctx).edit().putInt(KEY_BOOK, b).apply() }

    fun tipSeen(ctx: Context, key: String): Boolean = key in p(ctx).getStringSet(KEY_TIPS, emptySet()).orEmpty()
    fun markTip(ctx: Context, key: String) {
        val now = p(ctx).getStringSet(KEY_TIPS, emptySet()).orEmpty() + key
        p(ctx).edit().putStringSet(KEY_TIPS, now).apply()
    }
    fun resetTips(ctx: Context) { p(ctx).edit().remove(KEY_TIPS).apply() }
}
