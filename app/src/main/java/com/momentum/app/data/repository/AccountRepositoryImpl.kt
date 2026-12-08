package com.momentum.app.data.repository

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.momentum.app.data.auth.RefreshTokenStorageException
import com.momentum.app.data.auth.RefreshTokenStore
import com.momentum.app.data.remote.AccessTokenHolder
import com.momentum.app.data.remote.AccountResponse
import com.momentum.app.data.remote.AuthApi
import com.momentum.app.data.remote.AuthTokenResponse
import com.momentum.app.data.remote.BackendErrorResponse
import com.momentum.app.data.remote.LoginRequest
import com.momentum.app.data.remote.LogoutRequest
import com.momentum.app.data.remote.RefreshRequest
import com.momentum.app.data.remote.RegisterRequest
import com.momentum.app.domain.repository.AccountOperationException
import com.momentum.app.domain.repository.AccountRepository
import com.momentum.app.domain.repository.RemoteAccount
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

@Singleton
class AccountRepositoryImpl @Inject constructor(
    private val api: AuthApi,
    private val tokenStore: RefreshTokenStore,
    private val accessTokenHolder: AccessTokenHolder,
    private val gson: Gson,
) : AccountRepository {
    private val mutableAccount = MutableStateFlow<RemoteAccount?>(null)
    private val restoreMutex = Mutex()
    override val currentAccount = mutableAccount.asStateFlow()

    override suspend fun restoreSession() {
        restoreMutex.withLock {
        if (mutableAccount.value != null) return@withLock
        val refreshToken = try {
            tokenStore.read()
        } catch (exception: IOException) {
            throw AccountOperationException("Could not read the saved sign-in session.", exception)
        } catch (exception: RefreshTokenStorageException) {
            throw AccountOperationException(exception.message ?: "Sign in again to reconnect.", exception)
        } ?: return

        val response = try {
            api.refresh(RefreshRequest(refreshToken))
        } catch (exception: HttpException) {
            if (exception.code() == 401) {
                try {
                    tokenStore.clear()
                } catch (clearException: IOException) {
                    throw AccountOperationException(
                        "The session expired, but its saved token could not be cleared.",
                        clearException,
                    )
                }
                accessTokenHolder.update(null)
                mutableAccount.value = null
            }
            throw httpException(exception)
        } catch (exception: IOException) {
            throw AccountOperationException(
                "Could not reach Momentum. Your local data is still available; retry when online.",
                exception,
            )
        } catch (exception: JsonParseException) {
            throw AccountOperationException("Momentum returned an unreadable authentication response.", exception)
        }
        accept(response)
        }
    }

    override suspend fun signIn(email: String, password: String): RemoteAccount =
        authenticate { api.login(LoginRequest(email.trim(), password)) }

    override suspend fun register(
        email: String,
        password: String,
        displayName: String,
    ): RemoteAccount = authenticate {
        api.register(RegisterRequest(email.trim(), password, displayName.trim()))
    }

    override suspend fun signOut(): String? {
        var warning: String? = null
        val refreshToken = try {
            tokenStore.read()
        } catch (exception: IOException) {
            warning = "The saved session could not be read; signing out on this device."
            null
        } catch (exception: RefreshTokenStorageException) {
            warning = "The saved session was invalid; signing out on this device."
            null
        }

        if (refreshToken != null) {
            try {
                api.logout(LogoutRequest(refreshToken))
            } catch (exception: HttpException) {
                warning = "Signed out on this device, but the server could not revoke the session."
            } catch (exception: IOException) {
                warning = "Signed out on this device. Server revocation will require a connection."
            }
        }

        try {
            tokenStore.clear()
        } catch (exception: IOException) {
            accessTokenHolder.update(null)
            mutableAccount.value = null
            throw AccountOperationException("Could not clear the saved sign-in session.", exception)
        } finally {
            accessTokenHolder.update(null)
            mutableAccount.value = null
        }
        return warning
    }

    private suspend fun authenticate(call: suspend () -> AuthTokenResponse): RemoteAccount {
        val response = try {
            call()
        } catch (exception: HttpException) {
            throw httpException(exception)
        } catch (exception: IOException) {
            throw AccountOperationException(
                "Could not reach Momentum. Check your connection and backend URL.",
                exception,
            )
        } catch (exception: JsonParseException) {
            throw AccountOperationException("Momentum returned an unreadable authentication response.", exception)
        }
        return accept(response)
    }

    private suspend fun accept(response: AuthTokenResponse): RemoteAccount {
        try {
            tokenStore.write(response.refreshToken)
        } catch (exception: IOException) {
            throw AccountOperationException("Could not save the sign-in session securely.", exception)
        } catch (exception: RefreshTokenStorageException) {
            throw AccountOperationException(exception.message ?: "Could not protect the sign-in session.", exception)
        }

        accessTokenHolder.update(response.accessToken)
        return response.user.toDomain().also { mutableAccount.value = it }
    }

    private fun httpException(exception: HttpException): AccountOperationException {
        val body = try {
            exception.response()?.errorBody()?.string()
        } catch (_: IOException) {
            null
        }
        val backendMessage = body?.let {
            try {
                gson.fromJson(it, BackendErrorResponse::class.java)?.message
            } catch (_: JsonParseException) {
                null
            }
        }?.takeIf(String::isNotBlank)

        val message = backendMessage ?: when (exception.code()) {
            401 -> "Email/password is incorrect or the saved session has expired."
            409 -> "An account with this email already exists."
            else -> "Momentum backend returned HTTP ${exception.code()}."
        }
        return AccountOperationException(message, exception)
    }

    private fun AccountResponse.toDomain() = RemoteAccount(
        id = id,
        email = email,
        displayName = displayName,
    )
}
