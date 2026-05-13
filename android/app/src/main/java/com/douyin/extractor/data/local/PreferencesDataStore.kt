package com.douyin.extractor.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.douyin.extractor.util.DEFAULT_MODEL
import com.douyin.extractor.util.PREF_API_KEY
import com.douyin.extractor.util.PREF_MODEL_NAME
import com.douyin.extractor.util.PREFS_NAME
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = PREFS_NAME)

@Singleton
class PreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val apiKeyKey = stringPreferencesKey(PREF_API_KEY)
    private val modelNameKey = stringPreferencesKey(PREF_MODEL_NAME)

    val apiKeyFlow: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[apiKeyKey]
    }

    val modelNameFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[modelNameKey] ?: DEFAULT_MODEL
    }

    suspend fun saveApiKey(key: String) {
        context.dataStore.edit { prefs ->
            prefs[apiKeyKey] = key
        }
    }

    suspend fun saveModelName(model: String) {
        context.dataStore.edit { prefs ->
            prefs[modelNameKey] = model
        }
    }

    suspend fun clearApiKey() {
        context.dataStore.edit { it.remove(apiKeyKey) }
    }
}
