package com.momentum.app.data.vault

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the phone keeps its vault key and whether sync is on. */
interface VaultKeys {
    /** The vault key, created on first use. */
    fun vaultKey(): SecretKey
    fun replaceVaultKey(key: SecretKey)
    val isSyncEnabled: Boolean
    val syncEnabledFlow: StateFlow<Boolean>
    /** The Momentum account sync was turned on for; sync stops if another account signs in. */
    val syncAccountId: String?
    fun setSyncEnabled(enabled: Boolean, accountId: String? = null)
}

/**
 * Keeps the vault key on this phone, wrapped by a hardware-backed Keystore key.
 *
 * The wrapping key needs no face or PIN check: the autofill service and the background sync
 * worker must be able to seal entries. Showing a password in the app still needs the check,
 * because that goes through the separate per-use RSA key in [VaultCrypto].
 */
@Singleton
class VaultKeyManager @Inject constructor(
    @ApplicationContext context: Context,
) : VaultKeys {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Any()
    @Volatile private var cached: SecretKey? = null

    override fun vaultKey(): SecretKey = synchronized(lock) {
        cached?.let { return it }
        val stored = prefs.getString(KEY_WRAPPED, null)
        val nonce = prefs.getString(KEY_NONCE, null)
        val key = if (stored != null && nonce != null) {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(128, decode(nonce)))
            VaultCipher.keyFromBytes(cipher.doFinal(decode(stored)))
        } else {
            VaultCipher.newVaultKey().also(::store)
        }
        cached = key
        key
    }

    override fun replaceVaultKey(key: SecretKey) = synchronized(lock) {
        store(key)
        cached = key
    }

    private val syncFlag = MutableStateFlow(prefs.getBoolean(KEY_SYNC, false))
    override val syncEnabledFlow: StateFlow<Boolean> = syncFlag.asStateFlow()
    override val isSyncEnabled: Boolean get() = syncFlag.value

    override val syncAccountId: String? get() = prefs.getString(KEY_ACCOUNT, null)

    override fun setSyncEnabled(enabled: Boolean, accountId: String?) {
        prefs.edit().putBoolean(KEY_SYNC, enabled).putString(KEY_ACCOUNT, if (enabled) accountId else null).apply()
        syncFlag.value = enabled
    }

    private fun store(key: SecretKey) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey())
        val wrapped = cipher.doFinal(key.encoded)
        prefs.edit()
            .putString(KEY_WRAPPED, encode(wrapped))
            .putString(KEY_NONCE, encode(cipher.iv))
            .commit()
    }

    private fun wrappingKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(text: String) = Base64.decode(text, Base64.NO_WRAP)

    private companion object {
        const val PREFS = "momentum_vault_keys"
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "momentum_vault_key_wrap"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_WRAPPED = "wrapped_vault_key"
        const val KEY_NONCE = "wrapped_vault_key_nonce"
        const val KEY_SYNC = "sync_enabled"
        const val KEY_ACCOUNT = "sync_account_id"
    }
}
