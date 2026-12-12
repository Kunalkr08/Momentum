package com.momentum.app.data.vault

import android.content.Context
import androidx.room.withTransaction
import com.momentum.app.data.vault.sync.VaultKeyBody
import com.momentum.app.data.vault.sync.VaultSyncApi
import com.momentum.app.data.vault.sync.VaultSyncScheduler
import com.momentum.app.data.vault.sync.VaultTransactions
import com.momentum.app.domain.repository.AccountRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import retrofit2.HttpException
import retrofit2.Retrofit

enum class VaultKind(val label: String) { APP("Apps"), WEBSITE("Websites"), OTHER("Other") }

enum class PasswordStrength(val label: String) { WEAK("Weak"), FAIR("Fair"), STRONG("Strong") }

data class VaultEntry(
    val id: String,
    val label: String,
    val source: String,
    val kind: VaultKind,
    val username: String,
    val strength: PasswordStrength,
    val savedAutomatically: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    internal val ciphertext: String,
)

/** What the list shows about sync. */
data class VaultSyncStatus(
    val enabled: Boolean,
    val pending: Int,
    val lastSyncedAt: Long?,
    val lastError: String?,
)

/** A rough strength rating, shown as Weak / Fair / Strong. */
fun passwordStrength(password: String): PasswordStrength {
    val classes = listOf(
        password.any { it.isLowerCase() },
        password.any { it.isUpperCase() },
        password.any { it.isDigit() },
        password.any { !it.isLetterOrDigit() },
    ).count { it }
    return when {
        password.length >= 16 || (password.length >= 12 && classes >= 3) -> PasswordStrength.STRONG
        password.length >= 8 && classes >= 2 -> PasswordStrength.FAIR
        else -> PasswordStrength.WEAK
    }
}

/** Seals an entry for sync and returns the entity with the sealed blob, plus its outbox change. */
internal fun sealForSync(
    key: SecretKey,
    entry: VaultEntryEntity,
    password: String,
): Pair<VaultEntryEntity, VaultOutboxEntity> {
    val blob = VaultCipher.sealEntry(
        key,
        entry.id,
        VaultEntryPayload(
            label = entry.label,
            source = entry.source,
            kind = entry.kind,
            username = entry.username,
            password = password,
            strength = PasswordStrength.entries.getOrElse(entry.strength) { PasswordStrength.WEAK }.name,
            savedAutomatically = entry.savedAutomatically,
            createdAt = entry.createdAt,
        ),
    )
    val sealed = entry.copy(sealed = blob.ciphertext, sealedNonce = blob.nonce, sealedKeyVersion = blob.keyVersion)
    return sealed to sealed.toOutbox()
}

internal fun VaultEntryEntity.toOutbox() = VaultOutboxEntity(
    entryId = id,
    deleted = false,
    sealed = sealed,
    nonce = sealedNonce,
    keyVersion = sealedKeyVersion,
    updatedAt = updatedAt,
)

class VaultSyncSetupException(message: String, cause: Throwable? = null) : Exception(message, cause)

@Singleton
class VaultRepository @Inject constructor(
    private val dao: VaultDao,
    private val crypto: VaultCrypto,
    private val keys: VaultKeys,
    private val api: VaultSyncApi,
    private val accounts: AccountRepository,
    private val transactions: VaultTransactions,
    private val syncScheduler: VaultSyncScheduler,
) {

    fun observeEntries(): Flow<List<VaultEntry>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

    fun observeEntry(id: String): Flow<VaultEntry?> = dao.observe(id).map { it?.toModel() }

    fun observeSyncStatus(): Flow<VaultSyncStatus> =
        combine(keys.syncEnabledFlow, dao.observePendingCount(), dao.observeSyncState()) { enabled, pending, state ->
            VaultSyncStatus(enabled, pending, state?.lastSyncedAt, state?.lastError)
        }

    /** Saves a login, replacing the password if the same account is already saved, and queues it for sync. */
    suspend fun save(
        label: String,
        source: String,
        kind: VaultKind,
        username: String,
        password: String,
        savedAutomatically: Boolean,
    ) {
        val now = System.currentTimeMillis()
        val cleanSource = source.trim().lowercase().ifBlank { label.trim().lowercase() }
        val cleanUser = username.trim()
        val existing = dao.find(cleanSource, cleanUser)
        val entry = VaultEntryEntity(
            id = existing?.id ?: UUID.randomUUID().toString(),
            label = label.trim(),
            source = cleanSource,
            kind = kind.name,
            username = cleanUser,
            ciphertext = crypto.encrypt(password),
            strength = passwordStrength(password).ordinal,
            savedAutomatically = savedAutomatically,
            createdAt = existing?.createdAt ?: now,
            updatedAt = maxOf(now, (existing?.updatedAt ?: 0L) + 1),
        )
        val (sealed, change) = sealForSync(keys.vaultKey(), entry, password)
        dao.saveAndQueue(sealed, change)
        syncScheduler.enqueueNow()
    }

    suspend fun delete(id: String) {
        val existing = dao.get(id)
        val now = maxOf(System.currentTimeMillis(), (existing?.updatedAt ?: 0L) + 1)
        dao.deleteAndQueue(
            id,
            VaultOutboxEntity(entryId = id, deleted = true, sealed = null, nonce = null, keyVersion = null, updatedAt = now),
        )
        syncScheduler.enqueueNow()
    }

    /** Saved logins for an app or website, for the autofill suggestions. No passwords are read here. */
    suspend fun loginsFor(source: String): List<VaultEntry> = dao.findBySource(source).map { it.toModel() }

    suspend fun entry(id: String): VaultEntry? = dao.get(id)?.toModel()

    fun decryptCipher(): Cipher = crypto.decryptCipher()

    fun reveal(entry: VaultEntry, authenticatedCipher: Cipher): String =
        crypto.decrypt(authenticatedCipher, entry.ciphertext)

    /**
     * Entries saved before sync existed have no sealed copy, and their password can only be
     * read after a face or PIN check. The first time one is shown, seal it so it can sync.
     */
    suspend fun sealIfMissing(entryId: String, password: String) {
        val entry = dao.get(entryId) ?: return
        if (entry.sealed != null) return
        val (sealed, change) = sealForSync(keys.vaultKey(), entry, password)
        dao.saveAndQueue(sealed, change)
        syncScheduler.enqueueNow()
    }

    /** True if this account already has a vault password (set on another phone). */
    suspend fun accountHasVaultPassword(): Boolean {
        requireSignedIn()
        return try {
            api.getKey()
            true
        } catch (exception: HttpException) {
            if (exception.code() == 404) false else throw exception
        }
    }

    /** First phone: wrap this phone's vault key with a new vault password and turn sync on. */
    suspend fun turnOnSyncWithNewPassword(password: CharArray) {
        requireSignedIn()
        val wrapped = VaultCipher.wrapVaultKey(keys.vaultKey(), password)
        api.saveKey(wrapped.toBody())
        enableSync()
    }

    /** Another phone set the vault password: unwrap the account's vault key and use it here too. */
    suspend fun turnOnSyncWithExistingPassword(password: CharArray) {
        requireSignedIn()
        val remote = api.getKey()
        val accountKey = VaultCipher.unwrapVaultKey(remote.toWrapped(), password)
        val localKey = keys.vaultKey()
        if (!accountKey.encoded.contentEquals(localKey.encoded)) {
            // Re-seal this phone's entries with the account's key, so both phones share one key.
            transactions.run {
                dao.getAll().filter { it.sealed != null }.forEach { entry ->
                    val payload = VaultCipher.openEntry(
                        localKey,
                        entry.id,
                        SealedBlob(entry.sealed!!, entry.sealedNonce!!, entry.sealedKeyVersion ?: 1),
                    )
                    val (resealed, change) = sealForSync(accountKey, entry, payload.password)
                    dao.saveAndQueue(resealed, change)
                }
            }
            keys.replaceVaultKey(accountKey)
        }
        dao.saveSyncState(VaultSyncStateEntity(cursor = 0))
        enableSync()
    }

    private suspend fun enableSync() {
        transactions.run {
            // Queue everything already sealed that isn't waiting to upload yet.
            dao.getAll().filter { it.sealed != null }.forEach { entry ->
                if (dao.outboxFor(entry.id) == null) dao.upsertOutbox(entry.toOutbox())
            }
        }
        keys.setSyncEnabled(true, accounts.currentAccount.value?.id)
        syncScheduler.enqueueNow()
    }

    private suspend fun requireSignedIn() {
        if (accounts.currentAccount.value == null) {
            runCatching { accounts.restoreSession() }
        }
        if (accounts.currentAccount.value == null) {
            throw VaultSyncSetupException("Sign in to your Momentum account first.")
        }
    }

    private fun VaultEntryEntity.toModel() = VaultEntry(
        id = id,
        label = label,
        source = source,
        kind = runCatching { VaultKind.valueOf(kind) }.getOrDefault(VaultKind.OTHER),
        username = username,
        strength = PasswordStrength.entries.getOrElse(strength) { PasswordStrength.WEAK },
        savedAutomatically = savedAutomatically,
        createdAt = createdAt,
        updatedAt = updatedAt,
        ciphertext = ciphertext,
    )
}

private fun WrappedVaultKey.toBody() = VaultKeyBody(wrappedKey, nonce, salt, kdf, iterations, keyVersion)

private fun VaultKeyBody.toWrapped() = WrappedVaultKey(wrappedKey, nonce, salt, kdf, iterations, keyVersion)

/** Whether the list is unlocked. It locks again when the app goes to the background. */
@Singleton
class VaultSession @Inject constructor() {
    private val unlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = unlocked.asStateFlow()

    fun unlock() { unlocked.value = true }
    fun lock() { unlocked.value = false }
}

@Module
@InstallIn(SingletonComponent::class)
object VaultModule {
    @Provides
    @Singleton
    fun provideVaultDatabase(@ApplicationContext context: Context): VaultDatabase = VaultDatabase.create(context)

    @Provides
    fun provideVaultDao(database: VaultDatabase): VaultDao = database.vaultDao()

    @Provides
    @Singleton
    fun provideVaultKeys(manager: VaultKeyManager): VaultKeys = manager

    @Provides
    @Singleton
    fun provideDevicePasswordCipher(crypto: VaultCrypto): DevicePasswordCipher = crypto

    @Provides
    @Singleton
    fun provideVaultSyncApi(retrofit: Retrofit): VaultSyncApi = retrofit.create(VaultSyncApi::class.java)

    @Provides
    @Singleton
    fun provideVaultTransactions(database: VaultDatabase): VaultTransactions = object : VaultTransactions {
        override suspend fun <T> run(block: suspend () -> T): T = database.withTransaction { block() }
    }
}
