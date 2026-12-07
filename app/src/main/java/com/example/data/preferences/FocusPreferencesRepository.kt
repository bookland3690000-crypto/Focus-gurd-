package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppThemeMode
import com.example.data.model.FocusSettings
import com.example.data.model.NotificationSoundOption
import com.example.data.model.PauseProtectionPolicy
import com.example.data.model.ProtectionMode
import com.example.data.model.SessionType
import com.example.data.model.TimerSnapshot
import com.example.data.model.TimerStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom

private val Context.focusDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focus_guard_preferences"
)

class FocusPreferencesRepository(private val context: Context) {

    private object Keys {
        val FOCUS_MINUTES = intPreferencesKey("focus_minutes")
        val SHORT_BREAK_MINUTES = intPreferencesKey("short_break_minutes")
        val LONG_BREAK_MINUTES = intPreferencesKey("long_break_minutes")
        val SESSIONS_BEFORE_LONG_BREAK = intPreferencesKey("sessions_before_long_break")
        val AUTO_START_BREAKS = booleanPreferencesKey("auto_start_breaks")
        val AUTO_START_FOCUS = booleanPreferencesKey("auto_start_focus")
        val PROTECTION_MODE = stringPreferencesKey("protection_mode")
        val PAUSE_POLICY = stringPreferencesKey("pause_policy")
        val CUSTOM_BLOCK_WEBSITES = booleanPreferencesKey("custom_block_websites")
        val CUSTOM_BLOCK_YOUTUBE = booleanPreferencesKey("custom_block_youtube")
        val CUSTOM_BLOCK_KEYWORDS = booleanPreferencesKey("custom_block_keywords")
        val BLOCK_ADULT_SITES = booleanPreferencesKey("block_adult_sites")
        val BLOCK_KEYWORDS_ON_WEBSITES = booleanPreferencesKey("block_keywords_on_websites")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFICATION_SOUND = stringPreferencesKey("notification_sound")
        val LOCAL_SYNC_ENABLED = booleanPreferencesKey("local_sync_enabled")
        val SYNC_PORT = intPreferencesKey("sync_port")
        val SYNC_TOKEN = stringPreferencesKey("sync_token")
        val INITIAL_SEED_DONE = booleanPreferencesKey("initial_seed_done")

        // Timer persistence keys for process/device restart recovery
        val ACTIVE_SESSION_TYPE = stringPreferencesKey("active_session_type")
        val ACTIVE_STATUS = stringPreferencesKey("active_status")
        val ACTIVE_TOTAL_SEC = intPreferencesKey("active_total_sec")
        val ACTIVE_REMAINING_SEC = intPreferencesKey("active_remaining_sec")
        val ACTIVE_TARGET_END_MS = longPreferencesKey("active_target_end_ms")
        val ACTIVE_START_MS = longPreferencesKey("active_start_ms")
        val COMPLETED_IN_CYCLE = intPreferencesKey("completed_in_cycle")
    }

    val settingsFlow: Flow<FocusSettings> = context.focusDataStore.data.map { prefs ->
        FocusSettings(
            focusMinutes = (prefs[Keys.FOCUS_MINUTES] ?: 25).coerceIn(1, 180),
            shortBreakMinutes = (prefs[Keys.SHORT_BREAK_MINUTES] ?: 5).coerceIn(1, 60),
            longBreakMinutes = (prefs[Keys.LONG_BREAK_MINUTES] ?: 15).coerceIn(1, 90),
            sessionsBeforeLongBreak = (prefs[Keys.SESSIONS_BEFORE_LONG_BREAK] ?: 4).coerceIn(1, 10),
            autoStartBreaks = prefs[Keys.AUTO_START_BREAKS] ?: false,
            autoStartFocus = prefs[Keys.AUTO_START_FOCUS] ?: false,
            protectionMode = prefs[Keys.PROTECTION_MODE]
                ?.let { runCatching { ProtectionMode.valueOf(it) }.getOrNull() }
                ?: ProtectionMode.NORMAL,
            pausePolicy = prefs[Keys.PAUSE_POLICY]
                ?.let { runCatching { PauseProtectionPolicy.valueOf(it) }.getOrNull() }
                ?: PauseProtectionPolicy.KEEP_ACTIVE,
            customBlockWebsites = prefs[Keys.CUSTOM_BLOCK_WEBSITES] ?: true,
            customBlockYouTube = prefs[Keys.CUSTOM_BLOCK_YOUTUBE] ?: true,
            customBlockKeywords = prefs[Keys.CUSTOM_BLOCK_KEYWORDS] ?: true,
            blockAdultSites = prefs[Keys.BLOCK_ADULT_SITES] ?: true,
            blockKeywordsOnWebsites = prefs[Keys.BLOCK_KEYWORDS_ON_WEBSITES] ?: true,
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.DARK,
            notificationSound = prefs[Keys.NOTIFICATION_SOUND]
                ?.let { runCatching { NotificationSoundOption.valueOf(it) }.getOrNull() }
                ?: NotificationSoundOption.CHIME,
            localSyncEnabled = prefs[Keys.LOCAL_SYNC_ENABLED] ?: true,
            syncPort = prefs[Keys.SYNC_PORT] ?: 48321,
            syncToken = prefs[Keys.SYNC_TOKEN] ?: ""
        )
    }

    val timerSnapshotFlow: Flow<TimerSnapshot> = context.focusDataStore.data.map { prefs ->
        val focusMins = (prefs[Keys.FOCUS_MINUTES] ?: 25).coerceIn(1, 180)
        TimerSnapshot(
            sessionType = prefs[Keys.ACTIVE_SESSION_TYPE]
                ?.let { runCatching { SessionType.valueOf(it) }.getOrNull() }
                ?: SessionType.FOCUS,
            status = prefs[Keys.ACTIVE_STATUS]
                ?.let { runCatching { TimerStatus.valueOf(it) }.getOrNull() }
                ?: TimerStatus.IDLE,
            totalDurationSeconds = prefs[Keys.ACTIVE_TOTAL_SEC] ?: (focusMins * 60),
            remainingSeconds = prefs[Keys.ACTIVE_REMAINING_SEC] ?: (focusMins * 60),
            targetEndEpochMs = prefs[Keys.ACTIVE_TARGET_END_MS] ?: 0L,
            sessionStartEpochMs = prefs[Keys.ACTIVE_START_MS] ?: 0L,
            completedFocusInCycle = prefs[Keys.COMPLETED_IN_CYCLE] ?: 0
        )
    }

    suspend fun ensureSyncToken(): String {
        val current = context.focusDataStore.data.first()[Keys.SYNC_TOKEN]
        if (!current.isNullOrBlank()) return current
        val token = generateToken()
        context.focusDataStore.edit { it[Keys.SYNC_TOKEN] = token }
        return token
    }

    suspend fun regenerateSyncToken(): String {
        val token = generateToken()
        context.focusDataStore.edit { it[Keys.SYNC_TOKEN] = token }
        return token
    }

    suspend fun isInitialSeedDone(): Boolean {
        return context.focusDataStore.data.first()[Keys.INITIAL_SEED_DONE] ?: false
    }

    suspend fun markInitialSeedDone() {
        context.focusDataStore.edit { it[Keys.INITIAL_SEED_DONE] = true }
    }

    suspend fun updateSettings(transform: (FocusSettings) -> FocusSettings) {
        val current = settingsFlow.first()
        val updated = transform(current)
        context.focusDataStore.edit { prefs ->
            prefs[Keys.FOCUS_MINUTES] = updated.focusMinutes.coerceIn(1, 180)
            prefs[Keys.SHORT_BREAK_MINUTES] = updated.shortBreakMinutes.coerceIn(1, 60)
            prefs[Keys.LONG_BREAK_MINUTES] = updated.longBreakMinutes.coerceIn(1, 90)
            prefs[Keys.SESSIONS_BEFORE_LONG_BREAK] = updated.sessionsBeforeLongBreak.coerceIn(1, 10)
            prefs[Keys.AUTO_START_BREAKS] = updated.autoStartBreaks
            prefs[Keys.AUTO_START_FOCUS] = updated.autoStartFocus
            prefs[Keys.PROTECTION_MODE] = updated.protectionMode.name
            prefs[Keys.PAUSE_POLICY] = updated.pausePolicy.name
            prefs[Keys.CUSTOM_BLOCK_WEBSITES] = updated.customBlockWebsites
            prefs[Keys.CUSTOM_BLOCK_YOUTUBE] = updated.customBlockYouTube
            prefs[Keys.CUSTOM_BLOCK_KEYWORDS] = updated.customBlockKeywords
            prefs[Keys.BLOCK_ADULT_SITES] = updated.blockAdultSites
            prefs[Keys.BLOCK_KEYWORDS_ON_WEBSITES] = updated.blockKeywordsOnWebsites
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.NOTIFICATION_SOUND] = updated.notificationSound.name
            prefs[Keys.LOCAL_SYNC_ENABLED] = updated.localSyncEnabled
            prefs[Keys.SYNC_PORT] = updated.syncPort
        }
    }

    suspend fun saveTimerSnapshot(snapshot: TimerSnapshot) {
        context.focusDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_SESSION_TYPE] = snapshot.sessionType.name
            prefs[Keys.ACTIVE_STATUS] = snapshot.status.name
            prefs[Keys.ACTIVE_TOTAL_SEC] = snapshot.totalDurationSeconds
            prefs[Keys.ACTIVE_REMAINING_SEC] = snapshot.remainingSeconds
            prefs[Keys.ACTIVE_TARGET_END_MS] = snapshot.targetEndEpochMs
            prefs[Keys.ACTIVE_START_MS] = snapshot.sessionStartEpochMs
            prefs[Keys.COMPLETED_IN_CYCLE] = snapshot.completedFocusInCycle
        }
    }

    suspend fun getSettingsOnce(): FocusSettings = settingsFlow.first()

    suspend fun getTimerSnapshotOnce(): TimerSnapshot = timerSnapshotFlow.first()

    private fun generateToken(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        return buildString {
            repeat(12) { append(chars[random.nextInt(chars.length)]) }
        }
    }
}
