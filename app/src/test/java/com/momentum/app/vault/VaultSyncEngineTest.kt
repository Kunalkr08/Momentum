package com.momentum.app.vault

import com.momentum.app.data.vault.DevicePasswordCipher
import com.momentum.app.data.vault.VaultCipher
import com.momentum.app.data.vault.VaultDao
import com.momentum.app.data.vault.VaultEntryEntity
import com.momentum.app.data.vault.VaultEntryPayload
import com.momentum.app.data.vault.VaultKeys
import com.momentum.app.data.vault.VaultOutboxEntity
import com.momentum.app.data.vault.VaultSyncStateEntity
import com.momentum.app.data.vault.sync.VaultKeyBody
import com.momentum.app.data.vault.sync.VaultRemoteItem
import com.momentum.app.data.vault.sync.VaultSyncApi
import com.momentum.app.data.vault.sync.VaultSyncEngine
import com.momentum.app.data.vault.sync.VaultSyncRequest
import com.momentum.app.data.vault.sync.VaultSyncResponse
import com.momentum.app.data.vault.sync.VaultSyncResult
import com.momentum.app.data.vault.sync.VaultTransactions
import com.momentum.app.data.vault.sync.VaultItemResult
import com.momentum.app.domain.repository.AccountRepository
import com.momentum.app.domain.repository.RemoteAccount
import java.io.IOException
import java.time.Instant
import javax.crypto.SecretKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultSyncEngineTest {
    private val dao = FakeVaultDao()
    private val api = FakeApi()
    private val keys = FakeKeys()
    private val account = MutableStateFlow<RemoteAccount?>(RemoteAccount("u1", "kunal@example.test", "Kunal"))
    private val engine = VaultSyncEngine(dao, api, keys, FakeDeviceCipher, FakeAccounts(account), DirectTransactions)

    @Test
    fun `saving queues the entry in the outbox in the same step`() = runBlocking {
        dao.saveAndQueue(entry("a", updatedAt = 10), outbox("a", updatedAt = 10))
        assertEquals(1, dao.entries.size)
        assertEquals(10L, dao.outbox["a"]?.updatedAt)
    }

    @Test
    fun `a newer edit replaces the older outbox change for the same entry`() = runBlocking {
        dao.saveAndQueue(entry("a", updatedAt = 10), outbox("a", updatedAt = 10))
        dao.saveAndQueue(entry("a", updatedAt = 20), outbox("a", updatedAt = 20))
        assertEquals(1, dao.outbox.size)
        assertEquals(20L, dao.outbox["a"]?.updatedAt)
    }

    @Test
    fun `accepted uploads leave the outbox and only ciphertext is sent`() = runBlocking {
        dao.saveAndQueue(entry("a", 10), outbox("a", 10))
        dao.deleteAndQueue("b", VaultOutboxEntity("b", true, null, null, null, 11))

        val result = engine.sync()

        assertEquals(VaultSyncResult.Synced(uploaded = 2, downloaded = 0, rejected = 0), result)
        assertTrue(dao.outbox.isEmpty())
        val sent = api.requests.single().changes
        assertEquals("sealed-a", sent.first { it.id == "a" }.ciphertext)
        assertTrue(sent.first { it.id == "b" }.deleted)
        assertNull(sent.first { it.id == "b" }.ciphertext)
    }

    @Test
    fun `a network failure keeps the outbox for the retry`() = runBlocking {
        dao.saveAndQueue(entry("a", 10), outbox("a", 10))
        api.failWith = IOException("offline")

        val failure = runCatching { engine.sync() }.exceptionOrNull()

        assertTrue(failure is IOException)
        assertEquals(10L, dao.outbox["a"]?.updatedAt)

        api.failWith = null
        engine.sync()
        assertTrue(dao.outbox.isEmpty())
    }

    @Test
    fun `an edit made during upload is not lost`() = runBlocking {
        dao.saveAndQueue(entry("a", 10), outbox("a", 10))
        api.beforeRespond = { dao.saveAndQueue(entry("a", 20), outbox("a", 20)) }

        engine.sync()

        assertEquals(20L, dao.outbox["a"]?.updatedAt)
    }

    @Test
    fun `rejected changes are parked instead of blocking the queue`() = runBlocking {
        dao.saveAndQueue(entry("a", 10), outbox("a", 10))
        api.rejectIds += "a"

        val result = engine.sync() as VaultSyncResult.Synced

        assertEquals(1, result.rejected)
        assertEquals("BAD", dao.outbox["a"]?.lastError)
        assertTrue(dao.pendingOutbox(50).isEmpty())
    }

    @Test
    fun `remote items are decrypted and re-encrypted for this phone`() = runBlocking {
        api.remote += remote("r1", "Netflix", "netflix-pass", time = 1_000)

        val result = engine.sync() as VaultSyncResult.Synced

        assertEquals(1, result.downloaded)
        val stored = dao.entries["r1"]!!
        assertEquals("Netflix", stored.label)
        assertEquals("device:netflix-pass", stored.ciphertext)
        assertEquals(1_000L, stored.updatedAt)
        assertEquals(1_000L + 1, dao.state?.cursor)
    }

    @Test
    fun `an older remote copy does not overwrite a newer local edit`() = runBlocking {
        dao.upsert(entry("r1", updatedAt = 5_000))
        assertEquals(false, engine.applyRemote(remote("r1", "Old", "old", time = 1_000)))
        assertEquals("Label r1", dao.entries["r1"]?.label)
    }

    @Test
    fun `a newer remote delete removes the local entry`() = runBlocking {
        dao.upsert(entry("r1", updatedAt = 1_000))
        val tombstone = VaultRemoteItem("r1", "", "", 1, Instant.ofEpochMilli(2_000).toString(), true, 9)
        assertTrue(engine.applyRemote(tombstone))
        assertNull(dao.entries["r1"])
    }

    @Test
    fun `nothing syncs until the vault password is set`() = runBlocking {
        keys.enabled = false
        dao.saveAndQueue(entry("a", 10), outbox("a", 10))
        assertTrue(engine.sync() is VaultSyncResult.Skipped)
        assertTrue(api.requests.isEmpty())
        assertEquals(1, dao.outbox.size)
    }

    @Test
    fun `nothing syncs while signed out`() = runBlocking {
        account.value = null
        assertTrue(engine.sync() is VaultSyncResult.Skipped)
        assertTrue(api.requests.isEmpty())
    }

    @Test
    fun `the vault never syncs into a different account`() = runBlocking {
        dao.saveAndQueue(entry("a", 10), outbox("a", 10))
        account.value = RemoteAccount("someone-else", "other@example.test", "Other")

        assertTrue(engine.sync() is VaultSyncResult.Skipped)

        assertTrue(api.requests.isEmpty())
        assertEquals(false, keys.isSyncEnabled)
    }

    private fun entry(id: String, updatedAt: Long) = VaultEntryEntity(
        id = id, label = "Label $id", source = "src-$id", kind = "APP", username = "user-$id",
        ciphertext = "device-ct", strength = 1, savedAutomatically = false, createdAt = 1, updatedAt = updatedAt,
        sealed = "sealed-$id", sealedNonce = "nonce", sealedKeyVersion = 1,
    )

    private fun outbox(id: String, updatedAt: Long) =
        VaultOutboxEntity(id, false, "sealed-$id", "nonce", 1, updatedAt)

    private fun remote(id: String, label: String, password: String, time: Long): VaultRemoteItem {
        val blob = VaultCipher.sealEntry(
            keys.vaultKey(), id,
            VaultEntryPayload(label, "src-$id", "APP", "user", password, "FAIR", false, 1),
        )
        return VaultRemoteItem(id, blob.ciphertext, blob.nonce, 1, Instant.ofEpochMilli(time).toString(), false, time + 1)
    }

    private object FakeDeviceCipher : DevicePasswordCipher {
        override fun encrypt(password: String) = "device:$password"
    }

    private object DirectTransactions : VaultTransactions {
        override suspend fun <T> run(block: suspend () -> T): T = block()
    }

    private class FakeKeys : VaultKeys {
        private val key: SecretKey = VaultCipher.newVaultKey()
        override fun vaultKey() = key
        override fun replaceVaultKey(key: SecretKey) = Unit
        var enabled = true
        var account: String? = "u1"
        override val isSyncEnabled: Boolean get() = enabled
        override val syncEnabledFlow: StateFlow<Boolean> = MutableStateFlow(true)
        override val syncAccountId: String? get() = account
        override fun setSyncEnabled(enabled: Boolean, accountId: String?) {
            this.enabled = enabled
            this.account = if (enabled) accountId else null
        }
    }

    private class FakeAccounts(override val currentAccount: StateFlow<RemoteAccount?>) : AccountRepository {
        override suspend fun restoreSession() = Unit
        override suspend fun signIn(email: String, password: String) = error("unused")
        override suspend fun register(email: String, password: String, displayName: String) = error("unused")
        override suspend fun signOut(): String? = null
    }

    private class FakeApi : VaultSyncApi {
        val requests = mutableListOf<VaultSyncRequest>()
        val remote = mutableListOf<VaultRemoteItem>()
        val rejectIds = mutableSetOf<String>()
        var failWith: Exception? = null
        var beforeRespond: (suspend () -> Unit)? = null

        override suspend fun sync(request: VaultSyncRequest): VaultSyncResponse {
            failWith?.let { throw it }
            requests += request
            beforeRespond?.invoke()
            beforeRespond = null
            val results = request.changes.map {
                if (it.id in rejectIds) VaultItemResult(it.id, "REJECTED", "BAD") else VaultItemResult(it.id, "APPLIED", null)
            }
            val newer = remote.filter { it.cursor > request.cursor }
            return VaultSyncResponse(results, newer, newer.maxOfOrNull { it.cursor } ?: request.cursor, false)
        }

        override suspend fun getKey(): VaultKeyBody = error("unused")
        override suspend fun saveKey(body: VaultKeyBody): VaultKeyBody = body
    }

    /** In-memory stand-in for the Room DAO; the transaction methods come from [VaultDao] itself. */
    private class FakeVaultDao : VaultDao() {
        val entries = linkedMapOf<String, VaultEntryEntity>()
        val outbox = linkedMapOf<String, VaultOutboxEntity>()
        var state: VaultSyncStateEntity? = null
        private val tick = MutableStateFlow(0)

        override fun observeAll(): Flow<List<VaultEntryEntity>> = tick.map { entries.values.toList() }
        override fun observe(id: String): Flow<VaultEntryEntity?> = tick.map { entries[id] }
        override suspend fun getAll() = entries.values.toList()
        override suspend fun get(id: String) = entries[id]
        override suspend fun find(source: String, username: String) =
            entries.values.firstOrNull { it.source == source && it.username == username }
        override suspend fun findBySource(source: String) =
            entries.values.filter { it.source == source }.sortedByDescending { it.updatedAt }.take(5)
        override suspend fun upsert(entry: VaultEntryEntity) { entries[entry.id] = entry }
        override suspend fun delete(id: String) { entries.remove(id) }
        override suspend fun upsertOutbox(change: VaultOutboxEntity) { outbox[change.entryId] = change }
        override suspend fun outboxFor(entryId: String) = outbox[entryId]
        override suspend fun pendingOutbox(limit: Int) =
            outbox.values.filter { it.lastError == null }.sortedBy { it.updatedAt }.take(limit)
        override fun observePendingCount(): Flow<Int> = tick.map { outbox.size }
        override suspend fun removeUploaded(entryId: String, updatedAt: Long) {
            if (outbox[entryId]?.updatedAt == updatedAt) outbox.remove(entryId)
        }
        override suspend fun removeOutboxUpTo(entryId: String, updatedAt: Long) {
            if ((outbox[entryId]?.updatedAt ?: Long.MAX_VALUE) <= updatedAt) outbox.remove(entryId)
        }
        override suspend fun markRejected(entryId: String, updatedAt: Long, error: String) {
            outbox[entryId]?.takeIf { it.updatedAt == updatedAt }?.let {
                outbox[entryId] = it.copy(attempts = it.attempts + 1, lastError = error)
            }
        }
        override suspend fun syncState() = state
        override fun observeSyncState(): Flow<VaultSyncStateEntity?> = tick.map { state }
        override suspend fun saveSyncState(state: VaultSyncStateEntity) { this.state = state }
    }
}
