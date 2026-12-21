package app.owed.security

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Optional app passcode: a 4 or 6-digit PIN, or a password typed with the keyboard.
 *
 * Stored as HMAC-SHA256(keystore key, PBKDF2-HMAC-SHA256(passcode, salt, 120k)). The HMAC key lives in the
 * phone's secure hardware and can't be copied out, so the stored value can't be brute-forced on another computer.
 * Every 3 wrong tries in a row, the next try has to wait 2 minutes.
 */
object Passcode {
    const val PREFS = "security"
    private const val K_HASH = "pin_hash"
    private const val K_SALT = "pin_salt"
    private const val K_LEN = "pin_len"
    private const val K_KIND = "pin_text"
    private const val K_HW = "pin_hw"
    private const val K_BIO = "pin_bio"
    private const val K_AFTER = "lock_after"
    private const val K_FAILS = "pin_fails"
    private const val K_UNTIL = "pin_until"
    const val ALIAS = "kerma_pin_hmac"
    private const val ITERATIONS = 120_000
    const val TRIES = 3
    private const val WAIT_MS = 2 * 60_000L
    /** Longest passcode / passphrase. */
    const val MAX_LENGTH = 32

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isOn(ctx: Context) = prefs(ctx).contains(K_HASH)
    fun length(ctx: Context) = prefs(ctx).getInt(K_LEN, 6)

    /** True for a password typed with the keyboard (letters, numbers, symbols) instead of a number PIN. */
    fun isText(ctx: Context) = prefs(ctx).getBoolean(K_KIND, false)

    /** Seconds in the background before the app locks again (0 = immediately). */
    fun lockAfter(ctx: Context) = prefs(ctx).getInt(K_AFTER, 0)
    fun setLockAfter(ctx: Context, seconds: Int) = prefs(ctx).edit().putInt(K_AFTER, seconds).apply()

    fun biometricOn(ctx: Context) = isOn(ctx) && prefs(ctx).getBoolean(K_BIO, false) && biometricAvailable(ctx)
    fun setBiometric(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean(K_BIO, on).apply()

    /** Fingerprint / face unlock that the phone itself rates as secure enough. Android 9+ only. */
    fun biometricAvailable(ctx: Context): Boolean =
        Build.VERSION.SDK_INT >= 28 &&
            BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

    /** Slow (PBKDF2): call from a background thread. [text] = keyboard password instead of a number PIN. */
    fun set(ctx: Context, pin: String, text: Boolean = false) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hw = runCatching { hmacKey(create = true) }.isSuccess
        prefs(ctx).edit()
            .putString(K_HASH, b64(digest(pin, salt, hw)))
            .putString(K_SALT, b64(salt))
            .putInt(K_LEN, pin.length)
            .putBoolean(K_KIND, text)
            .putBoolean(K_HW, hw)
            .remove(K_FAILS).remove(K_UNTIL)
            .commit()
    }

    fun turnOff(ctx: Context) {
        prefs(ctx).edit()
            .remove(K_HASH).remove(K_SALT).remove(K_LEN).remove(K_KIND).remove(K_HW).remove(K_BIO).remove(K_FAILS).remove(K_UNTIL)
            .commit()
        runCatching { keyStore().deleteEntry(ALIAS) }
        AppLock.locked = false
    }

    enum class Result { OK, WRONG, WAIT }

    /** Slow (PBKDF2): call from a background thread. */
    fun check(ctx: Context, pin: String): Result {
        if (waitMillis(ctx) > 0) return Result.WAIT
        val p = prefs(ctx)
        val stored = p.getString(K_HASH, null)?.let(::unb64) ?: return Result.OK
        val salt = p.getString(K_SALT, null)?.let(::unb64) ?: return Result.WRONG
        val ok = runCatching { MessageDigest.isEqual(stored, digest(pin, salt, p.getBoolean(K_HW, false))) }.getOrDefault(false)
        if (ok) {
            p.edit().remove(K_FAILS).remove(K_UNTIL).commit()
            return Result.OK
        }
        val fails = p.getInt(K_FAILS, 0) + 1
        val edit = p.edit().putInt(K_FAILS, fails)
        if (fails % TRIES == 0) edit.putLong(K_UNTIL, System.currentTimeMillis() + WAIT_MS)
        edit.commit()
        return Result.WRONG
    }

    /** How long until the next try is allowed (0 = now). */
    fun waitMillis(ctx: Context): Long {
        val until = prefs(ctx).getLong(K_UNTIL, 0L)
        val left = until - System.currentTimeMillis()
        // a clock set far back must not lock the user out for ever
        return if (left in 1..WAIT_MS) left else 0L
    }

    fun failedTries(ctx: Context) = prefs(ctx).getInt(K_FAILS, 0)

    /** Tries left before the 2-minute wait. */
    fun triesLeft(ctx: Context) = TRIES - failedTries(ctx) % TRIES

    private fun digest(pin: String, salt: ByteArray, hw: Boolean): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)
        val dk = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        if (!hw) return dk
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(hmacKey(create = false))
        return mac.doFinal(dk)
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun hmacKey(create: Boolean): SecretKey {
        val ks = keyStore()
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { if (!create) return it else ks.deleteEntry(ALIAS) }
        check(create) { "passcode key missing" }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build())
        return gen.generateKey()
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}

/** Whether the app is showing its lock screen right now (process-wide). */
object AppLock {
    var locked by mutableStateOf(false)
    private var stoppedAt = 0L
    private var expectingReturn = false
    private var initialised = false

    /** Called once per process: a fresh start is always locked. */
    fun init(ctx: Context) {
        if (initialised) return
        initialised = true
        locked = Passcode.isOn(ctx)
    }

    /** We are about to open the file picker or share sheet: coming back from it shouldn't ask for the passcode. */
    fun expectReturn() { expectingReturn = true }

    /** The picker didn't open after all: the next time the app is left, lock as usual. */
    fun cancelReturn() { expectingReturn = false }

    fun onStop(ctx: Context, changingConfig: Boolean) {
        if (changingConfig || !Passcode.isOn(ctx)) return
        stoppedAt = SystemClock.elapsedRealtime()
        if (Passcode.lockAfter(ctx) == 0 && !expectingReturn) locked = true
    }

    fun onStart(ctx: Context) {
        if (!Passcode.isOn(ctx)) { locked = false; return }
        val away = SystemClock.elapsedRealtime() - stoppedAt
        if (expectingReturn) {
            expectingReturn = false
            if (away < 10 * 60_000L) return
        }
        if (stoppedAt > 0 && away >= Passcode.lockAfter(ctx) * 1000L) locked = true
    }
}
