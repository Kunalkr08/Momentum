package com.momentum.app.data.vault.sync

import com.momentum.app.data.vault.DevicePasswordCipher
import com.momentum.app.data.vault.PasswordStrength
import com.momentum.app.data.vault.SealedBlob
import com.momentum.app.data.vault.VaultCipher
import com.momentum.app.data.vault.VaultDao
import com.momentum.app.data.vault.VaultEntryEntity
import com.momentum.app.data.vault.VaultKeys
import com.momentum.app.data.vault.VaultOutboxEntity
import com.momentum.app.data.vault.VaultSyncStateEntity
import com.momentum.app.domain.repository.AccountRepository
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Runs a block in one vault database transaction. */
interface VaultTransactions {
    suspend fun <T> run(block: suspend () -> T): T
}

sealed interface VaultSyncResult {
    data class Synced(val uploaded: Int, val downloaded: Int, val rejected: Int) : VaultSyncResult
    data class Skipped(val reason: String) : VaultSyncResult
}

/**
 * Uploads the vault outbox and pulls newer items from the server.
 *
 * Network and server errors are thrown so the worker can ask WorkManager to retry; the
 * outbox keeps every unsent change until the server has accepted it.
 */
@Singleton
class VaultSyncEngine @Inject constructor(
    private val dao: VaultDao,
    private val api: VaultSyncApi,
    private val keys: VaultKeys,
    private val deviceCipher: DevicePasswordCipher,
    private val accounts: AccountRepository,
    private val transactions: VaultTransactions,
) {
    private val mutex = Mutex()

    suspend fun sync(): VaultSyncResult = mutex.withLock {
        if (!keys.isSyncEnabled) return@withLock VaultSyncResult.Skipped("Sync is off")
        if (accounts.currentAccount.value == null) runCatching { accounts.restoreSession() }
        val account = accounts.currentAccount.value
            ?: return@withLock VaultSyncResult.Skipped("Not signed in")
        if (keys.syncAccountId != null && keys.syncAccountId != account.id) {
            // Another account signed in on this phone: never upload this vault into it.
            keys.setSyncEnabled(false)
            return@withLock VaultSyncResult.Skipped("Signed in to a different account")
        }

        var uploaded = 0
        var downloaded = 0
        var rejected = 0
        while (true) {
            val pending = dao.pendingOutbox(BATCH)
            val cursor = dao.syncState()?.cursor ?: 0L
            val response = api.sync(VaultSyncRequest(cursor, pending.map { it.toChange() }))
            transactions.run {
                response.results.forEach { result ->
                    val change = pending.firstOrNull { it.entryId == result.id } ?: return@forEach
                    when (result.status) {
                        STATUS_APPLIED, STATUS_STALE -> {
                            dao.removeUploaded(change.entryId, change.updatedAt)
                            uploaded++
                        }
                        else -> {
                            dao.markRejected(change.entryId, change.updatedAt, result.code ?: "REJECTED")
                            rejected++
                        }
                    }
                }
                response.changes.forEach { if (applyRemote(it)) downloaded++ }
                dao.saveSyncState(
                    VaultSyncStateEntity(cursor = response.nextCursor, lastSyncedAt = System.currentTimeMillis()),
                )
            }
            if (pending.size < BATCH && !response.hasMore) break
        }
        VaultSyncResult.Synced(uploaded, downloaded, rejected)
    }

    /** Applies one item from the server, last write wins. Returns true if it changed this phone. */
    internal suspend fun applyRemote(item: VaultRemoteItem): Boolean {
        val remoteTime = Instant.parse(item.updatedAt).toEpochMilli()
        val pending = dao.outboxFor(item.id)
        if (pending != null && pending.updatedAt >= remoteTime) return false
        val local = dao.get(item.id)
        if (local != null && local.updatedAt > remoteTime) return false
        if (local != null && local.updatedAt == remoteTime && local.sealed == item.ciphertext) return false

        if (item.deleted) {
            dao.removeOutboxUpTo(item.id, remoteTime)
            if (local == null) return false
            dao.delete(item.id)
            return true
        }

        val payload = VaultCipher.openEntry(
            keys.vaultKey(),
            item.id,
            SealedBlob(item.ciphertext, item.nonce, item.keyVersion),
        )
        // The same login saved separately on two phones: keep this one and remove the duplicate everywhere.
        val duplicate = dao.find(payload.source, payload.username)
        if (duplicate != null && duplicate.id != item.id) {
            dao.deleteAndQueue(
                duplicate.id,
                VaultOutboxEntity(
                    entryId = duplicate.id, deleted = true, sealed = null, nonce = null, keyVersion = null,
                    updatedAt = maxOf(System.currentTimeMillis(), duplicate.updatedAt + 1),
                ),
            )
        }
        dao.upsert(
            VaultEntryEntity(
                id = item.id,
                label = payload.label,
                source = payload.source,
                kind = payload.kind,
                username = payload.username,
                ciphertext = deviceCipher.encrypt(payload.password),
                strength = runCatching { PasswordStrength.valueOf(payload.strength) }
                    .getOrDefault(PasswordStrength.WEAK).ordinal,
                savedAutomatically = payload.savedAutomatically,
                createdAt = payload.createdAt,
                updatedAt = remoteTime,
                sealed = item.ciphertext,
                sealedNonce = item.nonce,
                sealedKeyVersion = item.keyVersion,
            ),
        )
        dao.removeOutboxUpTo(item.id, remoteTime)
        return true
    }

    private fun VaultOutboxEntity.toChange() = VaultItemChange(
        id = entryId,
        ciphertext = sealed,
        nonce = nonce,
        keyVersion = keyVersion,
        updatedAt = Instant.ofEpochMilli(updatedAt).toString(),
        deleted = deleted,
    )

    private companion object {
        const val BATCH = 50
        const val STATUS_APPLIED = "APPLIED"
        const val STATUS_STALE = "STALE"
    }
}
