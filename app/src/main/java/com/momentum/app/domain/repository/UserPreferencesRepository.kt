package com.momentum.app.domain.repository

import com.momentum.app.domain.model.ThemeMode
import com.momentum.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    fun observePreferences(): Flow<UserPreferences>
    suspend fun updateProfile(displayName: String, interestAreas: Set<String>)
    suspend fun updateThemeMode(themeMode: ThemeMode)
    suspend fun completeOnboarding(displayName: String, interestAreas: Set<String>)
}
