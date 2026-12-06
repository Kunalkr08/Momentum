package com.momentum.app.data.repository

import com.google.gson.Gson
import com.momentum.app.data.auth.RefreshTokenStore
import com.momentum.app.data.remote.AccessTokenHolder
import com.momentum.app.data.remote.AccountResponse
import com.momentum.app.data.remote.AuthApi
import com.momentum.app.data.remote.AuthTokenResponse
import com.momentum.app.data.remote.LoginRequest
import com.momentum.app.data.remote.LogoutRequest
import com.momentum.app.data.remote.RefreshRequest
import com.momentum.app.data.remote.RegisterRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountRepositoryImplTest {
    @Test
    fun signInKeepsAccessTokenInMemoryAndPersistsRefreshToken() = runBlocking {
        val api = FakeAuthApi().apply { response = tokenResponse("access-1", "refresh-1") }
        val store = FakeRefreshTokenStore()
        val accessTokenHolder = AccessTokenHolder()
        val repository = AccountRepositoryImpl(api, store, accessTokenHolder, Gson())

        val account = repository.signIn("person@example.com", "password")

        assertEquals("person@example.com", account.email)
        assertEquals("access-1", accessTokenHolder.token)
        assertEquals("refresh-1", store.token)
        assertEquals(account, repository.currentAccount.value)
    }

    @Test
    fun restoreSessionRotatesAndPersistsRefreshToken() = runBlocking {
        val api = FakeAuthApi().apply { response = tokenResponse("access-2", "refresh-2") }
        val store = FakeRefreshTokenStore().apply { token = "refresh-old" }
        val accessTokenHolder = AccessTokenHolder()
        val repository = AccountRepositoryImpl(api, store, accessTokenHolder, Gson())

        repository.restoreSession()

        assertEquals(RefreshRequest("refresh-old"), api.refreshRequest)
        assertEquals("refresh-2", store.token)
        assertEquals("access-2", accessTokenHolder.token)
        assertEquals("person@example.com", repository.currentAccount.value?.email)
    }

    @Test
    fun signOutClearsLocalCredentialsAndSession() = runBlocking {
        val api = FakeAuthApi().apply { response = tokenResponse("access-1", "refresh-1") }
        val store = FakeRefreshTokenStore().apply { token = "refresh-1" }
        val accessTokenHolder = AccessTokenHolder()
        val repository = AccountRepositoryImpl(api, store, accessTokenHolder, Gson())
        repository.signIn("person@example.com", "password")

        val warning = repository.signOut()

        assertNull(warning)
        assertNull(store.token)
        assertNull(accessTokenHolder.token)
        assertNull(repository.currentAccount.value)
        assertEquals(LogoutRequest("refresh-1"), api.logoutRequest)
    }

    private class FakeAuthApi : AuthApi {
        var response = tokenResponse("access-default", "refresh-default")
        var refreshRequest: RefreshRequest? = null
        var logoutRequest: LogoutRequest? = null

        override suspend fun register(request: RegisterRequest) = response
        override suspend fun login(request: LoginRequest) = response
        override suspend fun refresh(request: RefreshRequest): AuthTokenResponse {
            refreshRequest = request
            return response
        }

        override suspend fun logout(request: LogoutRequest) {
            logoutRequest = request
        }

        override suspend fun profile() = response.user
    }

    private class FakeRefreshTokenStore : RefreshTokenStore {
        var token: String? = null

        override suspend fun read(): String? = token
        override suspend fun write(token: String) {
            this.token = token
        }

        override suspend fun clear() {
            token = null
        }
    }

    private companion object {
        fun tokenResponse(accessToken: String, refreshToken: String) = AuthTokenResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            user = AccountResponse(
                id = "8a74fd74-4016-44be-bc3f-4f59190eaa6a",
                email = "person@example.com",
                displayName = "Momentum user",
            ),
        )
    }
}
