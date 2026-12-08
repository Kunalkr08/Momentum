package com.momentum.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index

/** Maps the app's local key to the UUID used by the backend. */
@Entity(
    tableName = "sync_identities",
    primaryKeys = ["entityType", "localKey"],
    indices = [Index(value = ["entityType", "remoteId"], unique = true)],
)
data class SyncIdentityEntity(
    val entityType: String,
    val localKey: String,
    val remoteId: String,
    val serverVersion: Long? = null,
    val lastSyncedPayloadJson: String? = null,
    val tombstone: Boolean = false,
)

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["state", "createdAtEpochMillis"]),
        Index(value = ["entityType", "localKey"]),
    ],
)
data class SyncOutboxEntity(
    @androidx.room.PrimaryKey
    val mutationId: String,
    val entityType: String,
    val localKey: String,
    val remoteId: String,
    val operation: String,
    val baseVersion: Long?,
    val payloadJson: String,
    val state: String = STATE_PENDING,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val createdAtEpochMillis: Long,
) {
    companion object {
        const val STATE_PENDING = "PENDING"
        const val STATE_CONFLICT = "CONFLICT"
        const val STATE_REJECTED = "REJECTED"
    }
}

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @androidx.room.PrimaryKey
    val id: Int = 1,
    val cursor: Long = 0L,
    val lastSynchronizedAtEpochMillis: Long? = null,
)
