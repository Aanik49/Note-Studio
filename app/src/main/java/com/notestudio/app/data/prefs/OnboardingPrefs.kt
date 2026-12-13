package com.notestudio.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal val Context.dataStore by preferencesDataStore("settings")
private val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")

class OnboardingPrefs(private val context: Context) {
    val isDone: Flow<Boolean> = context.dataStore.data.map { it[ONBOARDING_DONE] == true }

    suspend fun markDone() {
        context.dataStore.edit { it[ONBOARDING_DONE] = true }
    }
}
