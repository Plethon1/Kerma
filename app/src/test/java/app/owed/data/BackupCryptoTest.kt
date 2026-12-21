package app.owed.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCryptoTest {
    private val json = """{"app":"owed","version":3,"people":[{"name":"Μαρία"}]}""".toByteArray()

    @Test fun roundTrip() {
        val enc = BackupCrypto.encrypt(json, "correct horse".toCharArray())
        assertTrue(BackupCrypto.isEncrypted(enc))
        assertFalse(BackupCrypto.isEncrypted(json))
        assertFalse(String(enc, Charsets.ISO_8859_1).contains("Μαρία"))
        assertArrayEquals(json, BackupCrypto.decrypt(enc, "correct horse".toCharArray()))
    }

    @Test fun wrongPasswordIsRejected() {
        val enc = BackupCrypto.encrypt(json, "correct horse".toCharArray(), iterations = 20_000)
        try {
            BackupCrypto.decrypt(enc, "Correct horse".toCharArray())
            fail("wrong password accepted")
        } catch (e: BackupCrypto.WrongPasswordException) { /* expected */ }
    }

    @Test fun anyChangeToTheFileIsDetected() {
        val enc = BackupCrypto.encrypt(json, "pw".toCharArray(), iterations = 20_000)
        // flip one bit in the body, then in the authenticated header (salt)
        for (pos in listOf(enc.size - 5, 30)) {
            val bad = enc.copyOf()
            bad[pos] = (bad[pos].toInt() xor 1).toByte()
            try {
                BackupCrypto.decrypt(bad, "pw".toCharArray())
                fail("tampered file accepted at $pos")
            } catch (e: BackupCrypto.WrongPasswordException) { /* expected */ }
        }
    }

    @Test fun sameInputGivesDifferentFiles() {
        val a = BackupCrypto.encrypt(json, "pw".toCharArray(), iterations = 20_000)
        val b = BackupCrypto.encrypt(json, "pw".toCharArray(), iterations = 20_000)
        assertFalse(a.contentEquals(b)) // random salt and IV
    }
}
