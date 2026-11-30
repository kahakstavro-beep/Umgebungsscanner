package de.hhn.umgebungsscanner.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "bestzeiten")

class BestTimeStore(context: Context) {
    private val store = context.applicationContext.dataStore

    private fun key(matrikel: String) = floatPreferencesKey("best_$matrikel")

    fun bestTime(matrikel: String): Flow<Float?> = store.data.map { it[key(matrikel)] }

    suspend fun save(matrikel: String, seconds: Float) {
        store.edit { prefs ->
            val old = prefs[key(matrikel)]
            if (old == null || seconds < old) prefs[key(matrikel)] = seconds
        }
    }

    suspend fun reset(matrikel: String) {
        store.edit { it.remove(key(matrikel)) }
    }
}