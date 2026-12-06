package com.momentum.app.data.remote

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

data class LoginRequest(
    val email: String,
    val password: String,
)

data class RegisterRequest(
    val email: String,
    val password: String,
    val displayName: String,
)

data class RefreshRequest(
    val refreshToken: String,
)

data class LogoutRequest(
    val refreshToken: String,
)

data class AccountResponse(
    val id: String,
    val email: String,
    val displayName: String,
)

data class AuthTokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val user: AccountResponse,
)

data class BackendErrorResponse(
    val code: String? = null,
    val message: String? = null,
)

interface AuthApi {
    @POST("api/v1/auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthTokenResponse

    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): AuthTokenResponse

    @POST("api/v1/auth/refresh")
    suspend fun refresh(@Body request: RefreshRequest): AuthTokenResponse

    @POST("api/v1/auth/logout")
    suspend fun logout(@Body request: LogoutRequest)

    @GET("api/v1/auth/me")
    suspend fun profile(): AccountResponse
}
