package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class WinnexThemeMode(val wireName: String, val displayName: String, val subtitle: String) {
    PITCH_DARK("pitch_dark", "Pitch Dark", "Deep navy & emerald"),
    STADIUM_LIGHT("stadium_light", "Stadium Light", "Crisp light slate & teal"),
    EMERALD_NIGHT("emerald_night", "Emerald Night", "Stadium turf & amber gold"),
    ;

    companion object {
        fun fromWire(value: String?): WinnexThemeMode =
            entries.firstOrNull { it.wireName == value } ?: PITCH_DARK
    }
}

private val Context.winnexDataStore: DataStore<Preferences> by preferencesDataStore(name = "winnex_prefs")

data class SessionInfo(
    val userId: String?,
    val loginTimestampMs: Long,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (userId == null) return true
        return (nowMs - loginTimestampMs) > SESSION_TTL_MS
    }

    companion object {
        const val SESSION_TTL_MS: Long = 12L * 60L * 60L * 1000L // 12 hours
    }
}

class PreferencesManager(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SESSION_USER_ID = stringPreferencesKey("session_user_id")
        val SESSION_LOGIN_AT = longPreferencesKey("session_login_at")
    }

    val themeMode: Flow<WinnexThemeMode> = context.winnexDataStore.data.map { prefs ->
        WinnexThemeMode.fromWire(prefs[Keys.THEME_MODE])
    }

    val sessionInfo: Flow<SessionInfo> = context.winnexDataStore.data.map { prefs ->
        SessionInfo(
            userId = prefs[Keys.SESSION_USER_ID],
            loginTimestampMs = prefs[Keys.SESSION_LOGIN_AT] ?: 0L,
        )
    }

    suspend fun setThemeMode(mode: WinnexThemeMode) {
        context.winnexDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.wireName
        }
    }

    suspend fun saveSession(userId: String, nowMs: Long = System.currentTimeMillis()) {
        context.winnexDataStore.edit { prefs ->
            prefs[Keys.SESSION_USER_ID] = userId
            prefs[Keys.SESSION_LOGIN_AT] = nowMs
        }
    }

    suspend fun clearSession() {
        context.winnexDataStore.edit { prefs ->
            prefs.remove(Keys.SESSION_USER_ID)
            prefs.remove(Keys.SESSION_LOGIN_AT)
        }
    }
}
