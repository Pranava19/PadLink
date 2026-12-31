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
import com.padlink.core.input.KeyMap
import com.padlink.core.transport.TransportMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

data class MacroItem(
    val label: String,
    val modifiers: Int,
    val keyName: String
)

enum class OsMode(val label: String) {
    WINDOWS("Windows"),
    MACOS("macOS"),
    LINUX("Linux")
}

enum class TwoFingerTapAction(val label: String) {
    RIGHT_CLICK("Right Click"),
    MIDDLE_CLICK("Middle Click")
}

enum class ThreeFingerTapAction(val label: String) {
    MIDDLE_CLICK("Middle Click"),
    TASK_VIEW("Task View / Mission Control"),
    PLAY_PAUSE("Play / Pause")
}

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

    val scrollTickHaptics: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_SCROLL_TICK_HAPTICS] ?: true
    }

    val keepScreenOn: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_KEEP_SCREEN_ON] ?: true
    }

    val oledDimMode: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_OLED_DIM_MODE] ?: false
    }

    val lastDeviceAddress: Flow<String?> = safeData.map { prefs ->
        prefs[KEY_LAST_DEVICE_ADDRESS]?.takeIf { it.isNotBlank() }
    }

    val osMode: Flow<OsMode> = safeData.map { prefs ->
        val raw = prefs[KEY_OS_MODE]
        OsMode.entries.firstOrNull { it.name == raw } ?: OsMode.WINDOWS
    }

    val leftHandedMode: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_LEFT_HANDED_MODE] ?: false
    }

    val pointerAcceleration: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_POINTER_ACCELERATION] ?: true
    }

    val twoFingerTapAction: Flow<TwoFingerTapAction> = safeData.map { prefs ->
        val raw = prefs[KEY_TWO_FINGER_TAP]
        TwoFingerTapAction.entries.firstOrNull { it.name == raw } ?: TwoFingerTapAction.RIGHT_CLICK
    }

    val threeFingerTapAction: Flow<ThreeFingerTapAction> = safeData.map { prefs ->
        val raw = prefs[KEY_THREE_FINGER_TAP]
        ThreeFingerTapAction.entries.firstOrNull { it.name == raw } ?: ThreeFingerTapAction.MIDDLE_CLICK
    }

    val onboardingCompleted: Flow<Boolean> = safeData.map { prefs ->
        prefs[KEY_ONBOARDING_COMPLETED] ?: false
    }

    val macros: Flow<List<MacroItem>> = safeData.map { prefs ->
        val raw = prefs[KEY_MACROS]
        if (raw.isNullOrBlank()) {
            val osRaw = prefs[KEY_OS_MODE]
            val os = OsMode.entries.firstOrNull { it.name == osRaw } ?: OsMode.WINDOWS
            defaultMacrosForOs(os)
        } else {
            decodeMacros(raw)
        }
    }

    suspend fun setSensitivity(value: Float) {
        dataStore.edit { prefs -> prefs[KEY_SENSITIVITY] = value.coerceIn(0.5f, 3.0f) }
    }

    suspend fun setTransportMode(mode: TransportMode) {
        dataStore.edit { prefs -> prefs[KEY_TRANSPORT_MODE] = mode.name }
    }

    suspend fun setQuickKeys(keys: List<String>) {
        dataStore.edit { prefs -> prefs[KEY_QUICK_KEYS] = keys.joinToString(QUICK_KEY_SEPARATOR) }
    }

    suspend fun setDraftMode(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_DRAFT_MODE] = enabled }
    }

    suspend fun setScrollSpeed(value: Float) {
        dataStore.edit { prefs -> prefs[KEY_SCROLL_SPEED] = value.coerceIn(0.5f, 3.0f) }
    }

    suspend fun setTapToClick(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_TAP_TO_CLICK] = enabled }
    }

    suspend fun setNaturalScroll(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_NATURAL_SCROLL] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setScrollTickHaptics(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_SCROLL_TICK_HAPTICS] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setOledDimMode(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_OLED_DIM_MODE] = enabled }
    }

    suspend fun setLastDeviceAddress(address: String?) {
        dataStore.edit { prefs ->
            if (address.isNullOrBlank()) {
                prefs.remove(KEY_LAST_DEVICE_ADDRESS)
            } else {
                prefs[KEY_LAST_DEVICE_ADDRESS] = address
            }
        }
    }

    suspend fun setOsMode(mode: OsMode) {
        dataStore.edit { prefs -> prefs[KEY_OS_MODE] = mode.name }
    }

    suspend fun setLeftHandedMode(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_LEFT_HANDED_MODE] = enabled }
    }

    suspend fun setPointerAcceleration(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_POINTER_ACCELERATION] = enabled }
    }

    suspend fun setTwoFingerTapAction(action: TwoFingerTapAction) {
        dataStore.edit { prefs -> prefs[KEY_TWO_FINGER_TAP] = action.name }
    }

    suspend fun setThreeFingerTapAction(action: ThreeFingerTapAction) {
        dataStore.edit { prefs -> prefs[KEY_THREE_FINGER_TAP] = action.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setMacros(items: List<MacroItem>) {
        dataStore.edit { prefs -> prefs[KEY_MACROS] = encodeMacros(items) }
    }

    private fun encodeMacros(items: List<MacroItem>): String {
        val array = JSONArray()
        items.take(6).forEach { item ->
            array.put(
                JSONObject().apply {
                    put("label", item.label)
                    put("modifiers", item.modifiers)
                    put("keyName", item.keyName)
                }
            )
        }
        return array.toString()
    }

    private fun decodeMacros(raw: String): List<MacroItem> {
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<MacroItem>()
            for (i in 0 until minOf(array.length(), 6)) {
                val obj = array.optJSONObject(i) ?: continue
                val label = obj.optString("label").takeIf { it.isNotBlank() } ?: "Macro ${i + 1}"
                val mods = obj.optInt("modifiers", 0)
                val keyName = obj.optString("keyName").takeIf { it.isNotBlank() } ?: "C"
                result.add(MacroItem(label = label, modifiers = mods, keyName = keyName))
            }
            if (result.size == 6) result else defaultMacrosForOs(OsMode.WINDOWS)
        } catch (_: Exception) {
            defaultMacrosForOs(OsMode.WINDOWS)
        }
    }

    companion object {
        const val DEFAULT_SENSITIVITY: Float = 1.5f
        const val DEFAULT_SCROLL_SPEED: Float = 1.0f

        val DEFAULT_QUICK_KEYS: List<String> = listOf(
            "Ctrl", "Alt", "Shift", "Bksp", "Enter", "Esc", "Tab"
        )

        val ALL_QUICK_KEY_OPTIONS: List<String> = listOf(
            "Ctrl", "Alt", "Shift", "OS",
            "Bksp", "Enter", "Esc", "Tab", "Del",
            "Home", "End", "PgUp", "PgDn",
            "Up", "Down", "Left", "Right",
            "PrtSc",
            "F1", "F2", "F3", "F4", "F5", "F6",
            "F7", "F8", "F9", "F10", "F11", "F12"
        )

        private const val QUICK_KEY_SEPARATOR = "\u001F"
        private val KEY_SENSITIVITY = floatPreferencesKey("sensitivity")
        private val KEY_SCROLL_SPEED = floatPreferencesKey("scroll_speed")
        private val KEY_TRANSPORT_MODE = stringPreferencesKey("transport_mode")
        private val KEY_QUICK_KEYS = stringPreferencesKey("quick_keys")
        private val KEY_DRAFT_MODE = booleanPreferencesKey("draft_mode")
        private val KEY_TAP_TO_CLICK = booleanPreferencesKey("tap_to_click")
        private val KEY_NATURAL_SCROLL = booleanPreferencesKey("natural_scroll")
        private val KEY_HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        private val KEY_SCROLL_TICK_HAPTICS = booleanPreferencesKey("scroll_tick_haptics")
        private val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        private val KEY_OLED_DIM_MODE = booleanPreferencesKey("oled_dim_mode")
        private val KEY_LAST_DEVICE_ADDRESS = stringPreferencesKey("last_device_address")
        private val KEY_OS_MODE = stringPreferencesKey("os_mode")
        private val KEY_LEFT_HANDED_MODE = booleanPreferencesKey("left_handed_mode")
        private val KEY_POINTER_ACCELERATION = booleanPreferencesKey("pointer_acceleration")
        private val KEY_TWO_FINGER_TAP = stringPreferencesKey("two_finger_tap_action")
        private val KEY_THREE_FINGER_TAP = stringPreferencesKey("three_finger_tap_action")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_MACROS = stringPreferencesKey("custom_macros_json")

        fun defaultMacrosForOs(osMode: OsMode): List<MacroItem> {
            return when (osMode) {
                OsMode.MACOS -> listOf(
                    MacroItem("Reopen Tab", KeyMap.MOD_LMETA or KeyMap.MOD_LSHIFT, "T"),
                    MacroItem("Snip", KeyMap.MOD_LMETA or KeyMap.MOD_LSHIFT, "4"),
                    MacroItem("Switch App", KeyMap.MOD_LMETA, "Tab"),
                    MacroItem("Lock", KeyMap.MOD_LCTRL or KeyMap.MOD_LMETA, "Q"),
                    MacroItem("Copy", KeyMap.MOD_LMETA, "C"),
                    MacroItem("Paste", KeyMap.MOD_LMETA, "V")
                )
                OsMode.LINUX -> listOf(
                    MacroItem("Reopen Tab", KeyMap.MOD_LCTRL or KeyMap.MOD_LSHIFT, "T"),
                    MacroItem("Snip", 0, "PrtSc"),
                    MacroItem("Switch App", KeyMap.MOD_LALT, "Tab"),
                    MacroItem("Lock", KeyMap.MOD_LMETA, "L"),
                    MacroItem("Copy", KeyMap.MOD_LCTRL, "C"),
                    MacroItem("Paste", KeyMap.MOD_LCTRL, "V")
                )
                OsMode.WINDOWS -> listOf(
                    MacroItem("Reopen Tab", KeyMap.MOD_LCTRL or KeyMap.MOD_LSHIFT, "T"),
                    MacroItem("Snip", KeyMap.MOD_LMETA or KeyMap.MOD_LSHIFT, "S"),
                    MacroItem("Switch App", KeyMap.MOD_LALT, "Tab"),
                    MacroItem("Lock", KeyMap.MOD_LMETA, "L"),
                    MacroItem("Copy", KeyMap.MOD_LCTRL, "C"),
                    MacroItem("Paste", KeyMap.MOD_LCTRL, "V")
                )
            }
        }
    }
}
