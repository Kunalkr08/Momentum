package com.momentum.app.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

private val Context.authTokenDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "momentum_auth",
)

interface RefreshTokenStore {
    suspend fun read(): String?
    suspend fun write(token: String)
    suspend fun clear()
}

class RefreshTokenStorageException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

@Singleton
class EncryptedRefreshTokenStore @Inject constructor(
    @ApplicationContext context: Context,
) : RefreshTokenStore {
    private val dataStore = context.authTokenDataStore

    override suspend fun read(): String? {
        val encrypted = dataStore.data.first()[EncryptedRefreshToken] ?: return null
        return decrypt(encrypted)
    }

    override suspend fun write(token: String) {
        val encrypted = encrypt(token)
        dataStore.edit { preferences -> preferences[EncryptedRefreshToken] = encrypted }
    }

    override suspend fun clear() {
        dataStore.edit { preferences -> preferences.remove(EncryptedRefreshToken) }
    }

    private fun encrypt(value: String): String {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val ciphertext = cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
            return listOf(
                Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
                Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            ).joinToString(".")
        } catch (exception: GeneralSecurityException) {
            throw RefreshTokenStorageException("Could not encrypt the refresh token.", exception)
        }
    }

    private fun decrypt(value: String): String {
        try {
            val parts = value.split('.', limit = 2)
            require(parts.size == 2) { "Invalid encrypted token format." }
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            require(iv.size == GCM_IV_BYTES && ciphertext.size >= GCM_TAG_BYTES) {
                "Invalid encrypted token data."
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            return String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (exception: GeneralSecurityException) {
            throw RefreshTokenStorageException(
                "Saved sign-in credentials cannot be decrypted. Sign in again.",
                exception,
            )
        } catch (exception: IllegalArgumentException) {
            throw RefreshTokenStorageException(
                "Saved sign-in credentials are invalid. Sign in again.",
                exception,
            )
        }
    }

    @Synchronized
    @Throws(GeneralSecurityException::class)
    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "momentum_refresh_token_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_BYTES = 12
        const val GCM_TAG_BITS = 128
        const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
        val EncryptedRefreshToken = stringPreferencesKey("refresh_token_encrypted")
    }
}
