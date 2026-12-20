package com.momentum.app.data.vault.sync

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT

data class VaultItemChange(
    val id: String,
    val ciphertext: String?,
    val nonce: String?,
    val keyVersion: Int?,
    /** ISO-8601 instant; the last-write-wins clock. */
    val updatedAt: String,
    val deleted: Boolean,
)

data class VaultSyncRequest(val cursor: Long, val changes: List<VaultItemChange>, val pageSize: Int = 200)

data class VaultItemResult(val id: String, val status: String, val code: String?)

data class VaultRemoteItem(
    val id: String,
    val ciphertext: String,
    val nonce: String,
    val keyVersion: Int,
    val updatedAt: String,
    val deleted: Boolean,
    val cursor: Long,
)

data class VaultSyncResponse(
    val results: List<VaultItemResult>,
    val changes: List<VaultRemoteItem>,
    val nextCursor: Long,
    val hasMore: Boolean,
)

data class VaultKeyBody(
    val wrappedKey: String,
    val nonce: String,
    val salt: String,
    val kdf: String,
    val iterations: Int,
    val keyVersion: Int,
)

/** The backend's end-to-end encrypted vault API. Nothing sent here can be read by the server. */
interface VaultSyncApi {
    @POST("api/v1/vault/sync")
    suspend fun sync(@Body request: VaultSyncRequest): VaultSyncResponse

    @GET("api/v1/vault/key")
    suspend fun getKey(): VaultKeyBody

    @PUT("api/v1/vault/key")
    suspend fun saveKey(@Body body: VaultKeyBody): VaultKeyBody
}
