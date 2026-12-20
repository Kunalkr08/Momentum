package com.momentum.app.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.homePromptStore by preferencesDataStore(name = "home_prompts")
private val LOCATION_ASKED = booleanPreferencesKey("location_asked")
private val CALENDAR_ASKED = booleanPreferencesKey("calendar_asked")

data class HomePrompts(val locationAsked: Boolean = false, val calendarAsked: Boolean = false)

/**
 * Remembers whether the person said no to location or calendar access on Home, so they are not asked
 * again: the section is hidden instead.
 */
@Singleton
class HomePromptStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val prompts: Flow<HomePrompts> = context.homePromptStore.data.map {
        HomePrompts(locationAsked = it[LOCATION_ASKED] == true, calendarAsked = it[CALENDAR_ASKED] == true)
    }

    suspend fun markLocationAsked() {
        context.homePromptStore.edit { it[LOCATION_ASKED] = true }
    }

    suspend fun markCalendarAsked() {
        context.homePromptStore.edit { it[CALENDAR_ASKED] = true }
    }
}
