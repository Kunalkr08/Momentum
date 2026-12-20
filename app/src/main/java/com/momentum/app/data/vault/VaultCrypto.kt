package com.momentum.app.data.vault

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.inject.Inject
import javax.inject.Singleton

class VaultCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Encrypts a password for this phone only (no user check needed to encrypt). */
interface DevicePasswordCipher {
    fun encrypt(password: String): String
}

/**
 * Encrypts saved passwords with an RSA key pair kept in the Android Keystore.
 *
 * The public key encrypts without any user check, so the autofill service can save a
 * password in the background. The private key can only decrypt right after the user
 * passes a face, fingerprint or screen lock check, once per reveal.
 */
@Singleton
class VaultCrypto @Inject constructor(
    @ApplicationContext private val context: Context,
) : DevicePasswordCipher {
    fun isDeviceSecure(): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun hasKey(): Boolean = runCatching { keyStore().containsAlias(KEY_ALIAS) }.getOrDefault(false)

    /** Creates the key pair if it does not exist yet. Needs a secure screen lock. */
    fun ensureKey() {
        if (hasKey()) return
        if (!isDeviceSecure()) throw VaultCryptoException("Set up a screen lock to use Passwords.")
        try {
            val builder = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                .setUserAuthenticationRequired(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(
                    0,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setUserAuthenticationValidityDurationSeconds(-1)
            }
            // Adding a new fingerprint must not make every saved password unreadable.
            builder.setInvalidatedByBiometricEnrollment(false)
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE).apply {
                initialize(builder.build())
                generateKeyPair()
            }
        } catch (exception: Exception) {
            throw VaultCryptoException("Could not create the password key.", exception)
        }
    }

    override fun encrypt(password: String): String {
        ensureKey()
        val bytes = password.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > MAX_PASSWORD_BYTES) throw VaultCryptoException("This password is too long to save.")
        try {
            val stored = keyStore().getCertificate(KEY_ALIAS).publicKey
            val publicKey = KeyFactory.getInstance(stored.algorithm).generatePublic(X509EncodedKeySpec(stored.encoded))
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, publicKey, OAEP_SPEC)
            return Base64.encodeToString(cipher.doFinal(bytes), Base64.NO_WRAP)
        } catch (exception: Exception) {
            throw VaultCryptoException("Could not encrypt the password.", exception)
        }
    }

    /** A decrypt cipher to hand to BiometricPrompt as its CryptoObject. */
    fun decryptCipher(): Cipher {
        try {
            val privateKey = keyStore().getKey(KEY_ALIAS, null) as? PrivateKey
                ?: throw VaultCryptoException("No password key on this phone.")
            return Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, privateKey, OAEP_SPEC) }
        } catch (exception: VaultCryptoException) {
            throw exception
        } catch (exception: Exception) {
            throw VaultCryptoException("Could not prepare to show the password.", exception)
        }
    }

    /** Decrypts with a cipher the user has just unlocked. */
    fun decrypt(authenticatedCipher: Cipher, ciphertext: String): String = try {
        String(authenticatedCipher.doFinal(Base64.decode(ciphertext, Base64.NO_WRAP)), StandardCharsets.UTF_8)
    } catch (exception: Exception) {
        throw VaultCryptoException("Could not show the password.", exception)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "momentum_password_vault"
        const val TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"
        const val MAX_PASSWORD_BYTES = 190
        val OAEP_SPEC = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
    }
}
