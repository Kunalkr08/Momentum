package com.momentum.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.momentum.app.data.local.entity.SyncIdentityEntity
import com.momentum.app.data.local.entity.SyncMetadataEntity
import com.momentum.app.data.local.entity.SyncOutboxEntity

@Dao
interface SyncIdentityDao {
    @Query("SELECT * FROM sync_identities WHERE entityType = :entityType AND localKey = :localKey LIMIT 1")
    suspend fun get(entityType: String, localKey: String): SyncIdentityEntity?

    @Query("SELECT * FROM sync_identities WHERE entityType = :entityType AND remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(entityType: String, remoteId: String): SyncIdentityEntity?

    @Query("SELECT * FROM sync_identities")
    suspend fun getAll(): List<SyncIdentityEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(identity: SyncIdentityEntity)

    @Query(
        "UPDATE sync_identities SET serverVersion = :serverVersion, " +
            "lastSyncedPayloadJson = :payloadJson, tombstone = :tombstone " +
            "WHERE entityType = :entityType AND localKey = :localKey",
    )
    suspend fun markSynchronized(
        entityType: String,
        localKey: String,
        serverVersion: Long,
        payloadJson: String?,
        tombstone: Boolean,
    )
}

@Dao
interface SyncOutboxDao {
    @Query("SELECT * FROM sync_outbox WHERE mutationId = :mutationId LIMIT 1")
    suspend fun getById(mutationId: String): SyncOutboxEntity?

    @Query(
        "SELECT * FROM sync_outbox WHERE state = 'PENDING' " +
            "ORDER BY createdAtEpochMillis LIMIT :limit",
    )
    suspend fun getPending(limit: Int): List<SyncOutboxEntity>

    @Query("SELECT * FROM sync_outbox WHERE entityType = :entityType AND localKey = :localKey")
    suspend fun getForEntity(entityType: String, localKey: String): List<SyncOutboxEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(mutation: SyncOutboxEntity)

    @Delete
    suspend fun delete(mutation: SyncOutboxEntity)

    @Query("DELETE FROM sync_outbox WHERE mutationId = :mutationId")
    suspend fun deleteById(mutationId: String)

    @Query(
        "UPDATE sync_outbox SET state = :state, errorCode = :errorCode, errorMessage = :errorMessage " +
            "WHERE mutationId = :mutationId",
    )
    suspend fun markResult(
        mutationId: String,
        state: String,
        errorCode: String?,
        errorMessage: String?,
    )

    @Query("DELETE FROM sync_outbox WHERE entityType = :entityType AND localKey = :localKey")
    suspend fun deleteForEntity(entityType: String, localKey: String)
}

@Dao
interface SyncMetadataDao {
    @Query("SELECT * FROM sync_metadata WHERE id = 1 LIMIT 1")
    suspend fun get(): SyncMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metadata: SyncMetadataEntity)
}
