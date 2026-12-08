package com.momentum.app.domain.repository

import kotlinx.coroutines.flow.StateFlow

interface AccountRepository {
    val currentAccount: StateFlow<RemoteAccount?>

    suspend fun restoreSession()
    suspend fun signIn(email: String, password: String): RemoteAccount
    suspend fun register(email: String, password: String, displayName: String): RemoteAccount
    suspend fun signOut(): String?
}

data class RemoteAccount(
    val id: String,
    val email: String,
    val displayName: String,
)

class AccountOperationException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
