package com.bittempo.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bittempo.app.domain.model.AudioFocusMode
import com.bittempo.app.domain.model.BottomTab
import com.bittempo.app.domain.model.CalendarScene
import com.bittempo.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "bittempo_settings")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lastTab: BottomTab = BottomTab.ALARMS,
    val lastCalendarScene: CalendarScene = CalendarScene.ALL,
    val use24Hour: Boolean = true,
    // Alarm defaults
    val defaultRingtoneUri: String? = null,
    val defaultAlarmVibration: Boolean = true,
    val defaultSnoozeMinutes: Int = 10,
    val alarmAutoStopMinutes: Int = 3,
    val alarmPermissionGuideSeen: Boolean = false,
    // Timer defaults
    val defaultPrepareSec: Int = 5,
    val defaultTimerSound: Boolean = true,
    val defaultTimerCountdown: Boolean = true,
    val defaultTimerVibration: Boolean = true,
    val defaultKeepScreenOn: Boolean = true,
    val audioFocusMode: AudioFocusMode = AudioFocusMode.DUCK,
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_TAB = stringPreferencesKey("last_tab")
        val LAST_CALENDAR_SCENE = stringPreferencesKey("last_calendar_scene")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val DEFAULT_RINGTONE_URI = stringPreferencesKey("default_ringtone_uri")
        val DEFAULT_ALARM_VIBRATION = booleanPreferencesKey("default_alarm_vibration")
        val DEFAULT_SNOOZE_MINUTES = intPreferencesKey("default_snooze_minutes")
        val ALARM_AUTO_STOP_MINUTES = intPreferencesKey("alarm_auto_stop_minutes")
        val ALARM_PERMISSION_GUIDE_SEEN = booleanPreferencesKey("alarm_permission_guide_seen")
        val DEFAULT_PREPARE_SEC = intPreferencesKey("default_prepare_sec")
        val DEFAULT_TIMER_SOUND = booleanPreferencesKey("default_timer_sound")
        val DEFAULT_TIMER_COUNTDOWN = booleanPreferencesKey("default_timer_countdown")
        val DEFAULT_TIMER_VIBRATION = booleanPreferencesKey("default_timer_vibration")
        val DEFAULT_KEEP_SCREEN_ON = booleanPreferencesKey("default_keep_screen_on")
        val AUDIO_FOCUS_MODE = stringPreferencesKey("audio_focus_mode")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            AppSettings(
                themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
                lastTab = BottomTab.fromRoute(prefs[Keys.LAST_TAB]),
                lastCalendarScene = CalendarScene.fromKey(prefs[Keys.LAST_CALENDAR_SCENE]),
                use24Hour = prefs[Keys.USE_24_HOUR] ?: true,
                defaultRingtoneUri = prefs[Keys.DEFAULT_RINGTONE_URI]?.takeIf { it.isNotBlank() },
                defaultAlarmVibration = prefs[Keys.DEFAULT_ALARM_VIBRATION] ?: true,
                defaultSnoozeMinutes = prefs[Keys.DEFAULT_SNOOZE_MINUTES] ?: 10,
                alarmAutoStopMinutes = prefs[Keys.ALARM_AUTO_STOP_MINUTES] ?: 3,
                alarmPermissionGuideSeen = prefs[Keys.ALARM_PERMISSION_GUIDE_SEEN] ?: false,
                defaultPrepareSec = prefs[Keys.DEFAULT_PREPARE_SEC] ?: 5,
                defaultTimerSound = prefs[Keys.DEFAULT_TIMER_SOUND] ?: true,
                defaultTimerCountdown = prefs[Keys.DEFAULT_TIMER_COUNTDOWN] ?: true,
                defaultTimerVibration = prefs[Keys.DEFAULT_TIMER_VIBRATION] ?: true,
                defaultKeepScreenOn = prefs[Keys.DEFAULT_KEEP_SCREEN_ON] ?: true,
                audioFocusMode = AudioFocusMode.fromKey(prefs[Keys.AUDIO_FOCUS_MODE]),
            )
        }

    suspend fun getSnapshot(): AppSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setLastTab(tab: BottomTab) {
        context.dataStore.edit { it[Keys.LAST_TAB] = tab.route }
    }

    suspend fun setLastCalendarScene(scene: CalendarScene) {
        context.dataStore.edit { it[Keys.LAST_CALENDAR_SCENE] = scene.key }
    }

    suspend fun setUse24Hour(use24Hour: Boolean) {
        context.dataStore.edit { it[Keys.USE_24_HOUR] = use24Hour }
    }

    suspend fun setDefaultRingtoneUri(uri: String?) {
        context.dataStore.edit {
            if (uri.isNullOrBlank()) it.remove(Keys.DEFAULT_RINGTONE_URI)
            else it[Keys.DEFAULT_RINGTONE_URI] = uri
        }
    }

    suspend fun setDefaultAlarmVibration(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEFAULT_ALARM_VIBRATION] = enabled }
    }

    suspend fun setDefaultSnoozeMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_SNOOZE_MINUTES] = minutes.coerceIn(0, 60) }
    }

    suspend fun setAlarmAutoStopMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.ALARM_AUTO_STOP_MINUTES] = minutes.coerceIn(1, 30) }
    }

    suspend fun markAlarmPermissionGuideSeen() {
        context.dataStore.edit { it[Keys.ALARM_PERMISSION_GUIDE_SEEN] = true }
    }

    suspend fun setDefaultPrepareSec(sec: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_PREPARE_SEC] = sec.coerceIn(0, 3600) }
    }

    suspend fun setDefaultTimerSound(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEFAULT_TIMER_SOUND] = enabled }
    }

    suspend fun setDefaultTimerCountdown(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEFAULT_TIMER_COUNTDOWN] = enabled }
    }

    suspend fun setDefaultTimerVibration(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEFAULT_TIMER_VIBRATION] = enabled }
    }

    suspend fun setDefaultKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEFAULT_KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setAudioFocusMode(mode: AudioFocusMode) {
        context.dataStore.edit { it[Keys.AUDIO_FOCUS_MODE] = mode.key }
    }
}
