package com.rummyscore.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rummyscore.domain.GameFormat
import com.rummyscore.domain.GamePreferences
import com.rummyscore.domain.SettingsRepository
import com.rummyscore.domain.ThemeMode
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import androidx.datastore.preferences.core.emptyPreferences
import java.io.IOException

private val Context.settings by preferencesDataStore("rummyscore_settings")
class DataStoreSettingsRepository(context: Context) : SettingsRepository {
    private val store = context.settings
    private val key = stringPreferencesKey("theme")
    private val playerCount = intPreferencesKey("default_player_count")
    private val format = stringPreferencesKey("default_format")
    private val sound = booleanPreferencesKey("score_sound")
    private val haptics = booleanPreferencesKey("score_haptics")
    private val preferences = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }
    override val theme = preferences.map { prefs ->
        ThemeMode.entries.firstOrNull { it.name == prefs[key] } ?: ThemeMode.SYSTEM
    }
    override val gamePreferences = preferences.map { prefs ->
        GamePreferences(
            (prefs[playerCount] ?: 2).coerceIn(2, 6),
            GameFormat.entries.firstOrNull { it.name == prefs[format] } ?: GameFormat.POINTS,
            prefs[sound] ?: false,
            prefs[haptics] ?: false
        )
    }
    override suspend fun setGamePreferences(value: GamePreferences) {
        require(value.playerCount in 2..6) { "Choose between 2 and 6 players." }
        store.edit { prefs ->
            prefs[playerCount] = value.playerCount
            prefs[format] = value.format.name
            prefs[sound] = value.sound
            prefs[haptics] = value.haptics
        }
    }
    override suspend fun setTheme(mode: ThemeMode) { store.edit { it[key] = mode.name } }
}
