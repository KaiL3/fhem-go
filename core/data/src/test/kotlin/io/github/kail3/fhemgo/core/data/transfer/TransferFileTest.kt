package io.github.kail3.fhemgo.core.data.transfer

import io.github.kail3.fhemgo.core.data.transfer.TransferException.Reason
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.ByteBuffer

class TransferFileTest {

    // The lowest accepted count keeps the tests fast; the app uses the default.
    private val iterations = TransferFile.ITERATION_RANGE.first
    private val password = "correct horse battery".toCharArray()
    private val plaintext = """{"format":1,"instances":[]}""".toByteArray()

    private fun encrypted() = TransferFile.encrypt(plaintext, password.copyOf(), iterations)

    private fun reasonOf(file: ByteArray, secret: CharArray = password.copyOf()) =
        assertThrows(TransferException::class.java) { TransferFile.decrypt(file, secret) }.reason

    @Test
    fun `decrypts what it encrypted`() {
        assertArrayEquals(plaintext, TransferFile.decrypt(encrypted(), password.copyOf()))
    }

    @Test
    fun `writes the magic, the version and the iteration count in front`() {
        val file = encrypted()

        assertEquals("FHEMGO", String(file.copyOfRange(0, 6), Charsets.US_ASCII))
        assertEquals(1.toByte(), file[6])
        assertEquals(iterations, ByteBuffer.wrap(file, 7, 4).int)
    }

    @Test
    fun `uses a new salt and nonce for every file`() {
        assertFalse(encrypted().contentEquals(encrypted()))
    }

    @Test
    fun `does not contain the plaintext`() {
        val text = String(encrypted(), Charsets.ISO_8859_1)

        assertFalse(text.contains("instances"))
    }

    @Test
    fun `refuses a wrong password`() {
        assertEquals(Reason.WrongPasswordOrDamaged, reasonOf(encrypted(), "wrong password!".toCharArray()))
    }

    @Test
    fun `refuses a changed byte in the ciphertext`() {
        val file = encrypted()
        file[file.size - 20] = (file[file.size - 20] + 1).toByte()

        assertEquals(Reason.WrongPasswordOrDamaged, reasonOf(file))
    }

    @Test
    fun `refuses a changed byte in the header`() {
        val file = encrypted()
        // The last byte of the nonce: part of the associated data.
        file[6 + 1 + 4 + 16 + 11] = (file[6 + 1 + 4 + 16 + 11] + 1).toByte()

        assertEquals(Reason.WrongPasswordOrDamaged, reasonOf(file))
    }

    @Test
    fun `refuses a file that is no export`() {
        assertEquals(Reason.NotAnExport, reasonOf("PK\u0003\u0004 a zip file".toByteArray()))
        assertEquals(Reason.NotAnExport, reasonOf(ByteArray(0)))
    }

    @Test
    fun `refuses a file of a newer version`() {
        val file = encrypted()
        file[6] = 2

        assertEquals(Reason.NewerVersion, reasonOf(file))
    }

    @Test
    fun `refuses an iteration count outside the range`() {
        val file = encrypted()
        ByteBuffer.wrap(file, 7, 4).putInt(Int.MAX_VALUE)

        assertEquals(Reason.Damaged, reasonOf(file))
    }

    @Test
    fun `refuses a truncated file`() {
        assertEquals(Reason.Damaged, reasonOf(encrypted().copyOfRange(0, 30)))
    }

    @Test
    fun `refuses a file that is too large`() {
        val file = encrypted().copyOf(TransferFile.MAX_SIZE + 1)

        assertEquals(Reason.TooLarge, reasonOf(file))
    }

    @Test
    fun `refuses to write with an iteration count outside the range`() {
        assertThrows(IllegalArgumentException::class.java) {
            TransferFile.encrypt(plaintext, password.copyOf(), iterations = 1_000)
        }
    }
}
