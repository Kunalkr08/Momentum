package com.momentum.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.ThemeMode
import com.momentum.app.domain.model.UserPreferences
import com.momentum.app.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PreferencesUiState(
    val preferences: UserPreferences = UserPreferences(),
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class PreferencesViewModel @Inject constructor(
    private val repository: UserPreferencesRepository,
) : ViewModel() {
    private val actionError = MutableStateFlow<String?>(null)

    val state: StateFlow<PreferencesUiState> = repository.observePreferences()
        .combine(actionError) { preferences, error ->
            PreferencesUiState(preferences = preferences, isLoading = false, error = error)
        }
        .catch { exception ->
            if (exception is IOException) {
                emit(PreferencesUiState(isLoading = false, error = "Could not load preferences."))
            } else {
                throw exception
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PreferencesUiState())

    fun completeOnboarding(displayName: String, interestAreas: Set<String>) {
        persist { repository.completeOnboarding(displayName, interestAreas) }
    }

    fun updateProfile(displayName: String, interestAreas: Set<String>) {
        if (displayName.isBlank()) {
            actionError.value = "Display name cannot be blank."
            return
        }
        persist { repository.updateProfile(displayName, interestAreas) }
    }

    fun updateThemeMode(themeMode: ThemeMode) {
        persist { repository.updateThemeMode(themeMode) }
    }

    private fun persist(action: suspend () -> Unit) {
        actionError.value = null
        viewModelScope.launch {
            try {
                action()
            } catch (exception: IOException) {
                actionError.value = "Could not save your preferences."
            }
        }
    }
}
