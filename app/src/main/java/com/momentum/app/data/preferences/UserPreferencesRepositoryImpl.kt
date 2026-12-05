package com.momentum.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.momentum.app.domain.model.ThemeMode
import com.momentum.app.domain.model.UserPreferences
import com.momentum.app.domain.repository.UserPreferencesRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class UserPreferencesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {
    override fun observePreferences(): Flow<UserPreferences> = dataStore.data.map { preferences ->
        UserPreferences(
            displayName = preferences[DisplayName].orEmpty(),
            interestAreas = preferences[InterestAreas].orEmpty(),
            themeMode = preferences[ThemeModeKey]
                ?.let { value -> ThemeMode.entries.firstOrNull { it.name == value } }
                ?: ThemeMode.SYSTEM,
            onboardingComplete = preferences[OnboardingComplete] ?: false,
        )
    }

    override suspend fun updateProfile(displayName: String, interestAreas: Set<String>) {
        dataStore.edit { preferences ->
            preferences[DisplayName] = displayName.trim()
            preferences[InterestAreas] = interestAreas.toSet()
        }
    }

    override suspend fun updateThemeMode(themeMode: ThemeMode) {
        dataStore.edit { preferences -> preferences[ThemeModeKey] = themeMode.name }
    }

    override suspend fun completeOnboarding(displayName: String, interestAreas: Set<String>) {
        dataStore.edit { preferences ->
            preferences[DisplayName] = displayName.trim()
            preferences[InterestAreas] = interestAreas.toSet()
            preferences[OnboardingComplete] = true
        }
    }

    private companion object {
        val DisplayName = stringPreferencesKey("display_name")
        val InterestAreas = stringSetPreferencesKey("interest_areas")
        val ThemeModeKey = stringPreferencesKey("theme_mode")
        val OnboardingComplete = booleanPreferencesKey("onboarding_complete")
    }
}
