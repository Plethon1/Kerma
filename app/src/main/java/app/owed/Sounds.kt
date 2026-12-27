package app.owed

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool

/** Short UI sounds (synthesized for this app, no samples). Needs no permission. */
enum class Sound(val res: Int) {
    INCOME(R.raw.snd_income),     // coins pouring onto a pile
    EXPENSE(R.raw.snd_expense),   // cash register "ka-ching"
    LEND(R.raw.snd_lend),         // soft tick + two wooden notes stepping down
    BORROW(R.raw.snd_borrow),     // two wooden notes stepping up + soft tick
    REPAID(R.raw.snd_repaid),     // a warm fifth with one muted coin
    PAYOUT(R.raw.snd_payout),     // coins slid across the counter
    SUCCESS(R.raw.snd_success),   // paid in full: victory fanfare
    SOFT(R.raw.snd_soft),         // scheduled / just a note, no money moved
    TAP(R.raw.snd_tap),           // undo, delete
    COIN(R.raw.snd_coin),         // tapping the logo coin: two bright strikes
}

class Sounds(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val audio = context.getSystemService(AudioManager::class.java)

    // Media volume (the one the volume keys change), like payment apps use.
    // The "system sounds" channel is muted by Do Not Disturb and often set very low.
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val ids: Map<Sound, Int> = Sound.entries.associateWith { pool.load(context, it.res, 1) }

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_SOUNDS, true)
        set(value) = prefs.edit().putBoolean(KEY_SOUNDS, value).apply()

    /** Optional: stay quiet when the phone is on silent or vibrate (off by default). */
    var respectSilent: Boolean
        get() = prefs.getBoolean(KEY_RESPECT_SILENT, false)
        set(value) = prefs.edit().putBoolean(KEY_RESPECT_SILENT, value).apply()

    /** True when the phone is on silent or vibrate. */
    val phoneIsQuiet: Boolean
        get() = audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL

    /** True when the media volume is all the way down. */
    val mediaMuted: Boolean
        get() = audio != null && audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    /** Plays at media volume, unless sounds are off (or the user asked for quiet on silent). */
    fun play(sound: Sound) {
        if (!enabled) return
        if (respectSilent && phoneIsQuiet) return
        playNow(sound)
    }

    /** For the "Test sound" button: plays even on silent, because the user asked for it. */
    fun preview(sound: Sound) = playNow(sound)

    private fun playNow(sound: Sound) {
        val id = ids[sound] ?: return
        pool.play(id, 1f, 1f, 1, 0, 1f)
    }

    companion object {
        const val PREFS = "ui"
        const val KEY_SOUNDS = "sounds"
        const val KEY_HAPTICS = "haptics"
        const val KEY_RESPECT_SILENT = "sounds_respect_silent"
    }
}
