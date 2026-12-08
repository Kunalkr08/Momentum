package com.momentum.app.core.di

import com.google.gson.Gson
import com.momentum.app.BuildConfig
import com.momentum.app.data.auth.EncryptedRefreshTokenStore
import com.momentum.app.data.auth.RefreshTokenStore
import com.momentum.app.data.remote.AccessTokenHolder
import com.momentum.app.data.remote.AuthApi
import com.momentum.app.data.remote.SyncApi
import com.momentum.app.data.repository.AccountRepositoryImpl
import com.momentum.app.domain.repository.AccountRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

@Module
@InstallIn(SingletonComponent::class)
object NetworkProviders {
    @Provides
    @Singleton
    fun provideGson(): Gson = Gson()

    @Provides
    @Singleton
    fun provideOkHttpClient(tokenHolder: AccessTokenHolder): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder().apply {
                    tokenHolder.token?.let { token -> header("Authorization", "Bearer $token") }
                }.build()
                chain.proceed(request)
            }
            .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, gson: Gson): Retrofit =
        Retrofit.Builder()
            .baseUrl(BuildConfig.BACKEND_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()

    @Provides
    @Singleton
    fun provideAuthApi(retrofit: Retrofit): AuthApi = retrofit.create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideSyncApi(retrofit: Retrofit): SyncApi = retrofit.create(SyncApi::class.java)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkBindings {
    @Binds
    @Singleton
    abstract fun bindRefreshTokenStore(implementation: EncryptedRefreshTokenStore): RefreshTokenStore

    @Binds
    @Singleton
    abstract fun bindAccountRepository(implementation: AccountRepositoryImpl): AccountRepository
}
