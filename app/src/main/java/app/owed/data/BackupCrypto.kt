package app.owed.data

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-protected backups.
 *
 * File layout: MAGIC | iterations (int32) | salt (16) | iv (12) | AES-256-GCM(ciphertext + 128-bit tag)
 * Key = PBKDF2-HMAC-SHA256(password, salt, iterations). The header is authenticated as AAD,
 * so any change to the file (or a wrong password) is detected and nothing is restored.
 */
object BackupCrypto {
    private val MAGIC = "KERMA-ENCRYPTED-BACKUP-1\n".toByteArray(Charsets.US_ASCII)
    const val ITERATIONS = 310_000
    private const val SALT = 16
    private const val IV = 12

    class WrongPasswordException : Exception("Wrong password or damaged file")

    fun isEncrypted(data: ByteArray): Boolean =
        data.size > MAGIC.size && data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    fun encrypt(plain: ByteArray, password: CharArray, iterations: Int = ITERATIONS, random: SecureRandom = SecureRandom()): ByteArray {
        require(password.isNotEmpty())
        val salt = ByteArray(SALT).also(random::nextBytes)
        val iv = ByteArray(IV).also(random::nextBytes)
        val header = ByteBuffer.allocate(MAGIC.size + 4 + SALT + IV).put(MAGIC).putInt(iterations).put(salt).put(iv).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        return header + cipher.doFinal(plain)
    }

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        if (!isEncrypted(data)) throw IllegalArgumentException("Not an encrypted Kerma backup")
        val buf = ByteBuffer.wrap(data)
        buf.position(MAGIC.size)
        val iterations = buf.int
        if (iterations !in 10_000..10_000_000) throw WrongPasswordException()
        val salt = ByteArray(SALT).also { buf.get(it) }
        val iv = ByteArray(IV).also { buf.get(it) }
        val headerSize = buf.position()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv))
        cipher.updateAAD(data, 0, headerSize)
        return try {
            cipher.doFinal(data, headerSize, data.size - headerSize)
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    private fun key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
