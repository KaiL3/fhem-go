package io.github.kail3.fhemgo.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** AES-256-GCM with a hardware-backed Keystore key (StrongBox when available). */
@Singleton
class KeystoreCredentialVault @Inject constructor() : CredentialVault {

    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): EncryptedSecret {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(associatedData)
        return EncryptedSecret(ciphertext = cipher.doFinal(plaintext), iv = cipher.iv, keyAlias = KEY_ALIAS)
    }

    override fun decrypt(secret: EncryptedSecret, associatedData: ByteArray): ByteArray {
        // A missing key is not created here: a new key could not decrypt the old secret anyway.
        val key = loadKey(secret.keyAlias)
            ?: throw SecretUnavailableException("Keystore key ${secret.keyAlias} does not exist")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, secret.iv))
            cipher.updateAAD(associatedData)
            return cipher.doFinal(secret.ciphertext)
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw SecretUnavailableException("Keystore key ${secret.keyAlias} was invalidated", e)
        } catch (e: AEADBadTagException) {
            throw SecretUnavailableException("Secret was altered or belongs to another record", e)
        }
    }

    private fun loadKey(alias: String): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(alias, null) as? SecretKey
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        loadKey(KEY_ALIAS)?.let { return it }

        return try {
            generateKey(strongBox = true)
        } catch (e: ProviderException) {
            // StrongBoxUnavailableException: no secure element. The TEE-backed
            // key is still hardware-protected.
            generateKey(strongBox = false)
        }
    }

    private fun generateKey(strongBox: Boolean): SecretKey {
        val builder = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            // Secrets are only needed while the app is in the foreground, i.e. unlocked.
            .setUnlockedDeviceRequired(true)
            .setIsStrongBoxBacked(strongBox)

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            .apply { init(builder.build()) }
            .generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "fhem_credentials_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SIZE_BITS = 256
        const val TAG_LENGTH_BITS = 128
    }
}
