package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.connectorSecretDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "isosync_connector_secrets"
)

/**
 * Keeps user-entered external API tokens strictly on-device rather than storing them in Firestore
 * or writing them to logs.
 */
class LocalConnectorSecretStore(private val context: Context) {

    private fun keyFor(connectorId: String): Preferences.Key<String> =
        stringPreferencesKey("token_$connectorId")

    suspend fun saveToken(connectorId: String, token: String) {
        val trimmed = token.trim()
        context.connectorSecretDataStore.edit { prefs ->
            if (trimmed.isEmpty()) {
                prefs.remove(keyFor(connectorId))
            } else {
                prefs[keyFor(connectorId)] = trimmed
            }
        }
    }

    suspend fun getToken(connectorId: String): String? {
        val prefs = context.connectorSecretDataStore.data.first()
        return prefs[keyFor(connectorId)]?.takeIf { it.isNotBlank() }
    }

    suspend fun removeToken(connectorId: String) {
        context.connectorSecretDataStore.edit { prefs ->
            prefs.remove(keyFor(connectorId))
        }
    }
}
