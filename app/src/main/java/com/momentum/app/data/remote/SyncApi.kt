package com.momentum.app.data.remote

import com.google.gson.JsonObject
import retrofit2.http.Body
import retrofit2.http.POST

data class SyncMutationRequest(
    val mutationId: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val baseVersion: Long?,
    val payload: JsonObject,
)

data class SyncRequest(
    val cursor: Long,
    val changes: List<SyncMutationRequest>,
    val pageSize: Int = 200,
)

data class SyncUploadResult(
    val mutationId: String,
    val entityType: String,
    val entityId: String,
    val status: String,
    val serverVersion: Long?,
    val code: String?,
    val message: String?,
    val replayed: Boolean,
)

data class SyncRemoteChange(
    val cursor: Long,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val version: Long,
    val updatedAt: String,
    val payload: JsonObject,
)

data class SyncResponse(
    val uploads: List<SyncUploadResult>,
    val changes: List<SyncRemoteChange>,
    val nextCursor: Long,
    val hasMore: Boolean,
    val synchronizedAt: String,
)

interface SyncApi {
    @POST("api/v1/sync")
    suspend fun synchronize(@Body request: SyncRequest): SyncResponse
}
