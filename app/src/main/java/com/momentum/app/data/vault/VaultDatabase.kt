package com.momentum.app.data.vault

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Saved logins, in their own database file so they stay out of Android backups.
 *
 * [ciphertext] is the password encrypted for this phone (needs a face or PIN check to read).
 * [sealed] is the whole entry sealed with the vault key; it is what sync uploads, so the
 * server never sees a plain password.
 */
@Entity(
    tableName = "vault_entries",
    indices = [Index(value = ["source", "username"], unique = true)],
)
data class VaultEntryEntity(
    @PrimaryKey val id: String,
    val label: String,
    val source: String,
    val kind: String,
    val username: String,
    val ciphertext: String,
    val strength: Int,
    val savedAutomatically: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val sealed: String? = null,
    val sealedNonce: String? = null,
    val sealedKeyVersion: Int? = null,
)

/**
 * The latest unsynced change for each entry, written in the same transaction as the entry.
 * A newer change to the same entry replaces the older one.
 */
@Entity(tableName = "vault_outbox")
data class VaultOutboxEntity(
    @PrimaryKey val entryId: String,
    val deleted: Boolean,
    val sealed: String?,
    val nonce: String?,
    val keyVersion: Int?,
    val updatedAt: Long,
    val attempts: Int = 0,
    val lastError: String? = null,
)

@Entity(tableName = "vault_sync_state")
data class VaultSyncStateEntity(
    @PrimaryKey val id: Int = 1,
    val cursor: Long = 0,
    val lastSyncedAt: Long? = null,
    val lastError: String? = null,
)

@Dao
abstract class VaultDao {
    @Query("SELECT * FROM vault_entries ORDER BY label COLLATE NOCASE, username COLLATE NOCASE")
    abstract fun observeAll(): Flow<List<VaultEntryEntity>>

    @Query("SELECT * FROM vault_entries WHERE id = :id")
    abstract fun observe(id: String): Flow<VaultEntryEntity?>

    @Query("SELECT * FROM vault_entries")
    abstract suspend fun getAll(): List<VaultEntryEntity>

    @Query("SELECT * FROM vault_entries WHERE id = :id")
    abstract suspend fun get(id: String): VaultEntryEntity?

    @Query("SELECT * FROM vault_entries WHERE source = :source AND username = :username LIMIT 1")
    abstract suspend fun find(source: String, username: String): VaultEntryEntity?

    @Query("SELECT * FROM vault_entries WHERE source = :source ORDER BY updatedAt DESC LIMIT 5")
    abstract suspend fun findBySource(source: String): List<VaultEntryEntity>

    @Upsert
    abstract suspend fun upsert(entry: VaultEntryEntity)

    @Query("DELETE FROM vault_entries WHERE id = :id")
    abstract suspend fun delete(id: String)

    @Upsert
    abstract suspend fun upsertOutbox(change: VaultOutboxEntity)

    @Query("SELECT * FROM vault_outbox WHERE entryId = :entryId")
    abstract suspend fun outboxFor(entryId: String): VaultOutboxEntity?

    /** Changes still to upload. Ones the server rejected stay out until edited again. */
    @Query("SELECT * FROM vault_outbox WHERE lastError IS NULL ORDER BY updatedAt LIMIT :limit")
    abstract suspend fun pendingOutbox(limit: Int): List<VaultOutboxEntity>

    @Query("SELECT COUNT(*) FROM vault_outbox WHERE lastError IS NULL")
    abstract fun observePendingCount(): Flow<Int>

    /** Removes an uploaded change, unless a newer edit replaced it while uploading. */
    @Query("DELETE FROM vault_outbox WHERE entryId = :entryId AND updatedAt = :updatedAt")
    abstract suspend fun removeUploaded(entryId: String, updatedAt: Long)

    @Query("DELETE FROM vault_outbox WHERE entryId = :entryId AND updatedAt <= :updatedAt")
    abstract suspend fun removeOutboxUpTo(entryId: String, updatedAt: Long)

    @Query(
        "UPDATE vault_outbox SET attempts = attempts + 1, lastError = :error " +
            "WHERE entryId = :entryId AND updatedAt = :updatedAt",
    )
    abstract suspend fun markRejected(entryId: String, updatedAt: Long, error: String)

    @Query("SELECT * FROM vault_sync_state WHERE id = 1")
    abstract suspend fun syncState(): VaultSyncStateEntity?

    @Query("SELECT * FROM vault_sync_state WHERE id = 1")
    abstract fun observeSyncState(): Flow<VaultSyncStateEntity?>

    @Upsert
    abstract suspend fun saveSyncState(state: VaultSyncStateEntity)

    /** Saves an entry and queues it for sync in one transaction. */
    @Transaction
    open suspend fun saveAndQueue(entry: VaultEntryEntity, change: VaultOutboxEntity) {
        upsert(entry)
        upsertOutbox(change)
    }

    /** Deletes an entry and queues the delete for sync in one transaction. */
    @Transaction
    open suspend fun deleteAndQueue(entryId: String, change: VaultOutboxEntity) {
        delete(entryId)
        upsertOutbox(change)
    }
}

@Database(
    entities = [VaultEntryEntity::class, VaultOutboxEntity::class, VaultSyncStateEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao

    companion object {
        const val FILE_NAME = "momentum_vault.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE vault_entries ADD COLUMN sealed TEXT")
                db.execSQL("ALTER TABLE vault_entries ADD COLUMN sealedNonce TEXT")
                db.execSQL("ALTER TABLE vault_entries ADD COLUMN sealedKeyVersion INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS vault_outbox (entryId TEXT NOT NULL, deleted INTEGER NOT NULL, " +
                        "sealed TEXT, nonce TEXT, keyVersion INTEGER, updatedAt INTEGER NOT NULL, " +
                        "attempts INTEGER NOT NULL, lastError TEXT, PRIMARY KEY(entryId))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS vault_sync_state (id INTEGER NOT NULL, cursor INTEGER NOT NULL, " +
                        "lastSyncedAt INTEGER, lastError TEXT, PRIMARY KEY(id))",
                )
            }
        }

        fun create(context: Context): VaultDatabase =
            Room.databaseBuilder(context, VaultDatabase::class.java, FILE_NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
