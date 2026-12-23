package io.github.kail3.fhemgo.core.data.transfer

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The encrypted export file (docs/04-security.md, 4.5, "Export file"):
 * `FHEMGO`, format version, PBKDF2 iteration count, salt and nonce, then the
 * AES-256-GCM ciphertext. The header is the associated data, so a changed
 * byte anywhere fails the tag check.
 */
internal object TransferFile {

    /** OWASP's recommendation for PBKDF2-HMAC-SHA256. */
    const val DEFAULT_ITERATIONS = 600_000

    /** Larger files are refused before anything is decrypted. */
    const val MAX_SIZE = 5 * 1024 * 1024

    /** Iteration counts outside this range are refused, so a crafted file cannot keep the phone busy. */
    val ITERATION_RANGE = 100_000..10_000_000

    private val MAGIC = "FHEMGO".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    private const val SALT_SIZE = 16
    private const val NONCE_SIZE = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256
    private val HEADER_SIZE = MAGIC.size + 1 + Int.SIZE_BYTES + SALT_SIZE + NONCE_SIZE

    fun encrypt(
        plaintext: ByteArray,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom(),
    ): ByteArray {
        require(iterations in ITERATION_RANGE) { "Iteration count $iterations outside $ITERATION_RANGE" }
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val nonce = ByteArray(NONCE_SIZE).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_SIZE)
            .put(MAGIC)
            .put(VERSION)
            .putInt(iterations)
            .put(salt)
            .put(nonce)
            .array()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(header)
        return header + cipher.doFinal(plaintext)
    }

    /** @throws TransferException if the file is no export, too new, too large, or the password or the file is wrong. */
    fun decrypt(file: ByteArray, password: CharArray): ByteArray {
        if (file.size > MAX_SIZE) throw TransferException(TransferException.Reason.TooLarge)
        if (file.size < MAGIC.size || !file.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw TransferException(TransferException.Reason.NotAnExport)
        }
        if (file.size < HEADER_SIZE + TAG_BITS / 8) throw TransferException(TransferException.Reason.Damaged)
        val buffer = ByteBuffer.wrap(file, MAGIC.size, HEADER_SIZE - MAGIC.size)
        val version = buffer.get()
        if (version > VERSION) throw TransferException(TransferException.Reason.NewerVersion)
        if (version != VERSION) throw TransferException(TransferException.Reason.Damaged)
        val iterations = buffer.getInt()
        if (iterations !in ITERATION_RANGE) throw TransferException(TransferException.Reason.Damaged)
        val salt = ByteArray(SALT_SIZE).also { buffer.get(it) }
        val nonce = ByteArray(NONCE_SIZE).also { buffer.get(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(file, 0, HEADER_SIZE)
        return try {
            cipher.doFinal(file, HEADER_SIZE, file.size - HEADER_SIZE)
        } catch (_: AEADBadTagException) {
            // A wrong password and a changed byte look the same here.
            throw TransferException(TransferException.Reason.WrongPasswordOrDamaged)
        } catch (_: GeneralSecurityException) {
            throw TransferException(TransferException.Reason.WrongPasswordOrDamaged)
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val encoded = SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
            return SecretKeySpec(encoded, "AES").also { encoded.fill(0) }
        } finally {
            spec.clearPassword()
        }
    }

    private const val KDF = "PBKDF2WithHmacSHA256"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
}

/** Why an export file could not be read; the UI shows one message per reason. */
class TransferException(val reason: Reason) : Exception(reason.name) {

    enum class Reason {
        /** Not written by FHEM Go: the file does not start with `FHEMGO`. */
        NotAnExport,

        /** Written by a newer version of the app. */
        NewerVersion,

        /** Larger than [TransferFile.MAX_SIZE]. */
        TooLarge,

        /** The password does not fit, or the file was changed. */
        WrongPasswordOrDamaged,

        /** Decrypted, or with a readable header, but not in the expected form. */
        Damaged,
    }
}
