package com.momentum.app.core.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.momentum.app.data.preferences.UserPreferencesRepositoryImpl
import com.momentum.app.domain.repository.UserPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.momentumPreferences by preferencesDataStore(name = "momentum_preferences")

@Module
@InstallIn(SingletonComponent::class)
object PreferencesProviders {
    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.momentumPreferences
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PreferencesBindings {
    @Binds
    abstract fun bindUserPreferencesRepository(
        implementation: UserPreferencesRepositoryImpl,
    ): UserPreferencesRepository
}
