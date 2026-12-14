package de.kail3.fhem.app.core.security

/** Ciphertext plus the IV needed to decrypt it; both may be stored on disk. */
class EncryptedSecret(
    val ciphertext: ByteArray,
    val iv: ByteArray,
)

/**
 * Encrypts secrets (passwords, extra header values) with a key that never
 * leaves the Android Keystore (docs/04-security.md, section 4.2).
 */
interface CredentialVault {
    fun encrypt(plaintext: ByteArray): EncryptedSecret

    fun decrypt(secret: EncryptedSecret): ByteArray
}
