package com.example.data.model

enum class SessionType(val label: String) {
    FOCUS("FOCUS TIME"),
    SHORT_BREAK("SHORT BREAK"),
    LONG_BREAK("LONG BREAK")
}

enum class TimerStatus {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED
}

enum class ProtectionMode(val title: String, val subtitle: String) {
    STRICT(
        title = "Strict Mode",
        subtitle = "Locked throughout focus sessions. Rules cannot be casually disabled."
    ),
    NORMAL(
        title = "Normal Mode",
        subtitle = "Active during focus. Allows pausing protection with confirmation."
    ),
    CUSTOM(
        title = "Custom Mode",
        subtitle = "Choose independently which distraction filters are enforced."
    )
}

enum class PauseProtectionPolicy(val title: String) {
    KEEP_ACTIVE("Keep protection active while paused"),
    PAUSE_TEMPORARILY("Temporarily pause protection while paused")
}

enum class AppThemeMode(val title: String) {
    DARK("Dark (Default)"),
    LIGHT("Light"),
    SYSTEM("Follow System")
}

enum class NotificationSoundOption(val title: String) {
    CHIME("Soft Chime"),
    BELL("Focus Bell"),
    GENTLE_PULSE("Gentle Pulse"),
    SILENT("Silent (Vibrate Only)")
}

data class FocusSettings(
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val sessionsBeforeLongBreak: Int = 4,
    val autoStartBreaks: Boolean = false,
    val autoStartFocus: Boolean = false,
    val protectionMode: ProtectionMode = ProtectionMode.NORMAL,
    val pausePolicy: PauseProtectionPolicy = PauseProtectionPolicy.KEEP_ACTIVE,
    val customBlockWebsites: Boolean = true,
    val customBlockYouTube: Boolean = true,
    val customBlockKeywords: Boolean = true,
    val blockAdultSites: Boolean = true,
    val blockKeywordsOnWebsites: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val notificationSound: NotificationSoundOption = NotificationSoundOption.CHIME,
    val localSyncEnabled: Boolean = true,
    val syncPort: Int = 48321,
    val syncToken: String = ""
)

data class TimerSnapshot(
    val sessionType: SessionType = SessionType.FOCUS,
    val status: TimerStatus = TimerStatus.IDLE,
    val totalDurationSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val targetEndEpochMs: Long = 0L,
    val sessionStartEpochMs: Long = 0L,
    val completedFocusInCycle: Int = 0
)

data class RuleEvaluationResult(
    val isBlocked: Boolean,
    val reason: String,
    val matchedRule: String? = null,
    val category: String = "General"
)

data class RuleConflict(
    val allowRule: String,
    val blockRule: String,
    val winner: String,
    val explanation: String
)

data class DailyFocusPoint(
    val dateKey: String,
    val dayLabel: String,
    val focusMinutes: Int,
    val completedSessions: Int
)

data class FocusStatistics(
    val todayFocusSeconds: Int = 0,
    val todayCompletedSessions: Int = 0,
    val weeklyFocusSeconds: Int = 0,
    val monthlyFocusSeconds: Int = 0,
    val totalCompletedSessions: Int = 0,
    val longestSessionSeconds: Int = 0,
    val dailyStreak: Int = 0,
    val mostProductiveDayLabel: String = "No sessions yet",
    val mostProductiveDayMinutes: Int = 0,
    val weeklyPoints: List<DailyFocusPoint> = emptyList()
)
