package com.example.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.config.AppConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.afterdarkDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "afterdark_preferences"
)

/**
 * Stores strictly non-sensitive client preferences (onboarding flag, preferred model, browse-only state).
 * Raw Gemini API keys are NEVER stored in DataStore or SharedPreferences.
 */
class PreferencesManager(context: Context) {
    private val dataStore = context.applicationContext.afterdarkDataStore

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SELECTED_MODEL = stringPreferencesKey("selected_gemini_model")
        val BROWSE_WITHOUT_KEY = booleanPreferencesKey("browse_without_key")
    }

    val onboardingCompleted: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val selectedModel: Flow<String> = dataStore.data.map { prefs ->
        prefs[Keys.SELECTED_MODEL] ?: AppConfig.DEFAULT_MODEL_ID
    }

    val browseWithoutKey: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.BROWSE_WITHOUT_KEY] ?: false
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setSelectedModel(modelId: String) {
        dataStore.edit { prefs -> prefs[Keys.SELECTED_MODEL] = modelId }
    }

    suspend fun setBrowseWithoutKey(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[Keys.BROWSE_WITHOUT_KEY] = enabled }
    }
}
