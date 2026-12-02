package me.parham1995.didban.data

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** What the app keeps: the sealed token, the addresses and the monitor switch. */
data class Prefs(
    val hasToken: Boolean = false,
    val manualAddress: String = "",
    val lastAddress: String = "",
    val monitoring: Boolean = false,
)

class Settings(
    context: Context,
) {
    private val store = context.applicationContext.store

    val prefs: Flow<Prefs> =
        store.data.map {
            Prefs(
                hasToken = it[TOKEN] != null,
                manualAddress = it[MANUAL].orEmpty(),
                lastAddress = it[LAST].orEmpty(),
                monitoring = it[MONITORING] ?: false,
            )
        }

    suspend fun current(): Prefs = prefs.first()

    /** The token, opened with the Keystore key; null when none is saved or it cannot be opened. */
    suspend fun token(): String? {
        val sealed = store.data.first()[TOKEN] ?: return null
        return runCatching { TokenCipher.open(Base64.decode(sealed, Base64.NO_WRAP)) }.getOrNull()
    }

    /** Seals and saves [token], and wipes it. */
    suspend fun setToken(token: CharArray) {
        val sealed = Base64.encodeToString(TokenCipher.seal(token), Base64.NO_WRAP)
        store.edit { it[TOKEN] = sealed }
    }

    suspend fun clearToken() {
        store.edit { it.remove(TOKEN) }
    }

    suspend fun setManualAddress(address: String) {
        store.edit { it[MANUAL] = address.trim() }
    }

    suspend fun setLastAddress(address: String) {
        store.edit { it[LAST] = address }
    }

    suspend fun setMonitoring(on: Boolean) {
        store.edit { it[MONITORING] = on }
    }

    private companion object {
        val TOKEN = stringPreferencesKey("token_sealed")
        val MANUAL = stringPreferencesKey("manual_address")
        val LAST = stringPreferencesKey("last_address")
        val MONITORING = booleanPreferencesKey("monitoring")
    }
}
