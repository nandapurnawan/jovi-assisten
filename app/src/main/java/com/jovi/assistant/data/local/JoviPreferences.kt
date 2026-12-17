package com.jovi.assistant.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

private val Context.joviDataStore by preferencesDataStore(name = "jovi_assistant_prefs")

class JoviPreferences(private val context: Context) {
    private object Keys {
        val WATER_GLASSES = intPreferencesKey("water_glasses")
        val WATER_DATE = stringPreferencesKey("water_date")
        val GOOGLE_ACCOUNT_NAME = stringPreferencesKey("google_account_name")
        val GOOGLE_DISPLAY_NAME = stringPreferencesKey("google_display_name")
        val KEEP_ALIVE_ENABLED = booleanPreferencesKey("keep_alive_enabled")
        val VOICE_REPLY_ENABLED = booleanPreferencesKey("voice_reply_enabled")
    }

    val waterGlassesFlow: Flow<Int> = context.joviDataStore.data.map { prefs ->
        if (prefs[Keys.WATER_DATE] == LocalDate.now().toString()) prefs[Keys.WATER_GLASSES] ?: 0 else 0
    }
    val googleAccountEmailFlow: Flow<String?> = context.joviDataStore.data.map { it[Keys.GOOGLE_ACCOUNT_NAME] }
    val googleDisplayNameFlow: Flow<String?> = context.joviDataStore.data.map { it[Keys.GOOGLE_DISPLAY_NAME] }
    val keepAliveEnabledFlow: Flow<Boolean> = context.joviDataStore.data.map { it[Keys.KEEP_ALIVE_ENABLED] ?: true }
    val voiceReplyEnabledFlow: Flow<Boolean> = context.joviDataStore.data.map { it[Keys.VOICE_REPLY_ENABLED] ?: true }

    suspend fun incrementWaterGlass() = context.joviDataStore.edit { prefs ->
        val today = LocalDate.now().toString()
        val current = if (prefs[Keys.WATER_DATE] == today) prefs[Keys.WATER_GLASSES] ?: 0 else 0
        prefs[Keys.WATER_DATE] = today
        prefs[Keys.WATER_GLASSES] = (current + 1).coerceAtMost(20)
    }

    suspend fun decrementWaterGlass() = context.joviDataStore.edit { prefs ->
        val today = LocalDate.now().toString()
        val current = if (prefs[Keys.WATER_DATE] == today) prefs[Keys.WATER_GLASSES] ?: 0 else 0
        prefs[Keys.WATER_DATE] = today
        prefs[Keys.WATER_GLASSES] = (current - 1).coerceAtLeast(0)
    }

    suspend fun saveGoogleAccount(email: String?, displayName: String?) = context.joviDataStore.edit { prefs ->
        if (email.isNullOrBlank()) {
            prefs.remove(Keys.GOOGLE_ACCOUNT_NAME)
            prefs.remove(Keys.GOOGLE_DISPLAY_NAME)
        } else {
            prefs[Keys.GOOGLE_ACCOUNT_NAME] = email
            if (!displayName.isNullOrBlank()) prefs[Keys.GOOGLE_DISPLAY_NAME] = displayName
        }
    }

    suspend fun setKeepAliveEnabled(enabled: Boolean) = context.joviDataStore.edit {
        it[Keys.KEEP_ALIVE_ENABLED] = enabled
    }

    suspend fun setVoiceReplyEnabled(enabled: Boolean) = context.joviDataStore.edit {
        it[Keys.VOICE_REPLY_ENABLED] = enabled
    }
}
