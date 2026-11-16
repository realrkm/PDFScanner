package com.phonescanner.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.phonescanner.app.model.A4Orientation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "scanner_preferences")

/**
 * Persists user preferences such as the preferred A4 page orientation.
 */
class UserPreferencesRepository(private val context: Context) {

    private val orientationKey = stringPreferencesKey("a4_orientation")

    val a4Orientation: Flow<A4Orientation> = context.dataStore.data.map { prefs ->
        val raw = prefs[orientationKey]
        A4Orientation.entries.firstOrNull { it.name == raw } ?: A4Orientation.PORTRAIT
    }

    suspend fun setA4Orientation(orientation: A4Orientation) {
        context.dataStore.edit { prefs ->
            prefs[orientationKey] = orientation.name
        }
    }
}
