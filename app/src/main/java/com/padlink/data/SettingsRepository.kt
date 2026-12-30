package com.padlink.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.padlink.core.transport.TransportMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.padLinkDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "padlink_settings"
)

class SettingsRepository(private val context: Context) {
    private val dataStore: DataStore<Preferences>
        get() = context.applicationContext.padLinkDataStore

    private val safeData: Flow<Preferences> = dataStore.data.catch { err ->
        if (err is IOException) {
            emit(emptyPreferences())
        } else {
            throw err
        }
    }

    val sensitivity: Flow<Float> = safeData.map { prefs ->
        (prefs[KEY_SENSITIVITY] ?: DEFAULT_SENSITIVITY).coerceIn(0.5f, 3.0f)
    }

    val transportMode: Flow<TransportMode> = safeData.map { prefs ->
        val raw = prefs[KEY_TRANSPORT_MODE]
        TransportMode.entries.firstOrNull { it.name == raw } ?: TransportMode.BLUETOOTH
    }

    val quickKeys: Flow<List<String>> = safeData.map { prefs ->
        val raw = prefs[KEY_QUICK_KEYS]
        if (raw == null) {
            DEFAULT_QUICK_KEYS
        } else if (raw.isEmpty()) {
            emptyList()
        } else {
            raw.split(QUICK_KEY_SEPARATOR).filter { it.isNotEmpty() }
        }
    }

    val draftMode: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_DRAFT_MODE] ?: false
    }

    val scrollSpeed: Flow<Float> = safeData.map { prefs ->
        (prefs[KEY_SCROLL_SPEED] ?: DEFAULT_SCROLL_SPEED).coerceIn(0.5f, 3.0f)
    }

    val tapToClick: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_TAP_TO_CLICK] ?: true
    }

    val naturalScroll: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_NATURAL_SCROLL] ?: true
    }

    val hapticFeedback: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_HAPTIC_FEEDBACK] ?: true
    }

    val keepScreenOn: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_KEEP_SCREEN_ON] ?: true
    }

    suspend fun setSensitivity(value: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_SENSITIVITY] = value.coerceIn(0.5f, 3.0f)
        }
    }

    suspend fun setTransportMode(mode: TransportMode) {
        dataStore.edit { prefs ->
            prefs[KEY_TRANSPORT_MODE] = mode.name
        }
    }

    suspend fun setQuickKeys(keys: List<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_QUICK_KEYS] = keys.joinToString(QUICK_KEY_SEPARATOR)
        }
    }

    suspend fun setDraftMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DRAFT_MODE] = enabled
        }
    }

    suspend fun setScrollSpeed(value: Float) {
        dataStore.edit { prefs ->
            prefs[KEY_SCROLL_SPEED] = value.coerceIn(0.5f, 3.0f)
        }
    }

    suspend fun setTapToClick(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_TAP_TO_CLICK] = enabled
        }
    }

    suspend fun setNaturalScroll(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_NATURAL_SCROLL] = enabled
        }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_HAPTIC_FEEDBACK] = enabled
        }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_KEEP_SCREEN_ON] = enabled
        }
    }

    companion object {
        const val DEFAULT_SENSITIVITY: Float = 1.5f
        const val DEFAULT_SCROLL_SPEED: Float = 1.0f
        val DEFAULT_QUICK_KEYS: List<String> = listOf("B", "N", "?")

        private const val QUICK_KEY_SEPARATOR = "\u001F"
        private val KEY_SENSITIVITY = floatPreferencesKey("sensitivity")
        private val KEY_SCROLL_SPEED = floatPreferencesKey("scroll_speed")
        private val KEY_TRANSPORT_MODE = stringPreferencesKey("transport_mode")
        private val KEY_QUICK_KEYS = stringPreferencesKey("quick_keys")
        private val KEY_DRAFT_MODE = booleanPreferencesKey("draft_mode")
        private val KEY_TAP_TO_CLICK = booleanPreferencesKey("tap_to_click")
        private val KEY_NATURAL_SCROLL = booleanPreferencesKey("natural_scroll")
        private val KEY_HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        private val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    }
}
