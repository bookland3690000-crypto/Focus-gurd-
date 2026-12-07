package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.local.FocusSessionEntity
import com.example.data.model.FocusSettings
import com.example.data.model.SessionType
import com.example.data.model.TimerSnapshot
import com.example.data.model.TimerStatus
import com.example.data.repository.FocusRepository
import com.example.domain.FocusProtectionEngine
import com.example.domain.StatisticsCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class FocusTimerController(
    private val context: Context,
    private val repository: FocusRepository,
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    private val serviceStarter: (Context, String) -> Unit = { ctx, action ->
        dispatchServiceAction(ctx, action)
    },
    private val alertNotifier: (Context, SessionType, FocusSettings) -> Unit = { ctx, completedType, settings ->
        SessionAlertPlayer.playSessionEndAlert(ctx, settings.notificationSound)
        FocusTimerService.postCompletionNotification(ctx, completedType)
    },
    autoInit: Boolean = true
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val stateMutex = Mutex()
    private var tickerJob: Job? = null

    private val _timerSnapshot = MutableStateFlow(TimerSnapshot())
    val timerSnapshot: StateFlow<TimerSnapshot> = _timerSnapshot.asStateFlow()

    private val _manualProtectionPaused = MutableStateFlow(false)
    val manualProtectionPaused: StateFlow<Boolean> = _manualProtectionPaused.asStateFlow()

    private val _lastCompletedSession = MutableStateFlow<SessionType?>(null)
    val lastCompletedSession: StateFlow<SessionType?> = _lastCompletedSession.asStateFlow()

    private val _isProtectionActive = MutableStateFlow(false)
    val isProtectionActive: StateFlow<Boolean> = _isProtectionActive.asStateFlow()

    val settingsFlow: StateFlow<FocusSettings> = repository.settings.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = FocusSettings()
    )

    init {
        if (autoInit) {
            scope.launch {
                repository.ensureDefaultRulesSeeded()
                restoreFromStorage()
            }
        }
        scope.launch {
            settingsFlow.collect { newSettings ->
                stateMutex.withLock {
                    val current = _timerSnapshot.value
                    if (current.status == TimerStatus.IDLE) {
                        val expectedSec = durationSecondsFor(current.sessionType, newSettings)
                        if (current.totalDurationSeconds != expectedSec || current.remainingSeconds != expectedSec) {
                            val updated = current.copy(
                                totalDurationSeconds = expectedSec,
                                remainingSeconds = expectedSec
                            )
                            _timerSnapshot.value = updated
                            repository.preferences.saveTimerSnapshot(updated)
                        }
                    }
                    recomputeProtectionLocked(newSettings)
                }
            }
        }
    }

    private fun recomputeProtectionLocked(settings: FocusSettings) {
        val snap = _timerSnapshot.value
        _isProtectionActive.value = FocusProtectionEngine.isProtectionEnforced(
            timerStatus = snap.status,
            sessionType = snap.sessionType,
            settings = settings,
            manualProtectionPaused = _manualProtectionPaused.value
        )
    }

    fun close() {
        tickerJob?.cancel()
        tickerJob = null
        scope.coroutineContext[Job]?.cancel()
    }

    suspend fun restoreFromStorage() {
        stateMutex.withLock {
            val saved = repository.preferences.getTimerSnapshotOnce()
            val settings = repository.getSettingsOnce()
            val now = timeProvider()

            when (saved.status) {
                TimerStatus.RUNNING -> {
                    val remaining = ((saved.targetEndEpochMs - now + 999L) / 1000L).toInt()
                    if (remaining > 0) {
                        val restored = saved.copy(remainingSeconds = remaining)
                        _timerSnapshot.value = restored
                        startTickerLocked()
                        serviceStarter(context, FocusTimerService.ACTION_SYNC)
                    } else {
                        _timerSnapshot.value = saved.copy(remainingSeconds = 0)
                        completeCurrentSessionLocked(settings = settings, endEpochMs = saved.targetEndEpochMs.coerceAtMost(now))
                    }
                }
                TimerStatus.PAUSED -> {
                    _timerSnapshot.value = saved
                    serviceStarter(context, FocusTimerService.ACTION_SYNC)
                }
                TimerStatus.COMPLETED -> {
                    _timerSnapshot.value = saved
                }
                TimerStatus.IDLE -> {
                    val expectedSec = durationSecondsFor(saved.sessionType, settings)
                    val normalized = saved.copy(
                        totalDurationSeconds = expectedSec,
                        remainingSeconds = expectedSec
                    )
                    _timerSnapshot.value = normalized
                }
            }
            recomputeProtectionLocked(settings)
        }
    }

    fun startOrResume() {
        scope.launch { startOrResumeSuspend() }
    }

    suspend fun startOrResumeSuspend() {
        stateMutex.withLock {
            val current = _timerSnapshot.value
            val settings = repository.getSettingsOnce()
            val now = timeProvider()
            _lastCompletedSession.value = null

            when (current.status) {
                TimerStatus.IDLE, TimerStatus.COMPLETED -> {
                    val totalSec = durationSecondsFor(current.sessionType, settings)
                    val targetEnd = now + totalSec * 1000L
                    val started = current.copy(
                        status = TimerStatus.RUNNING,
                        totalDurationSeconds = totalSec,
                        remainingSeconds = totalSec,
                        targetEndEpochMs = targetEnd,
                        sessionStartEpochMs = now
                    )
                    _manualProtectionPaused.value = false
                    _timerSnapshot.value = started
                    repository.preferences.saveTimerSnapshot(started)
                    startTickerLocked()
                    serviceStarter(context, FocusTimerService.ACTION_START_FOREGROUND)
                }
                TimerStatus.PAUSED -> {
                    val remaining = current.remainingSeconds.coerceAtLeast(1)
                    val targetEnd = now + remaining * 1000L
                    val resumed = current.copy(
                        status = TimerStatus.RUNNING,
                        targetEndEpochMs = targetEnd
                    )
                    _timerSnapshot.value = resumed
                    repository.preferences.saveTimerSnapshot(resumed)
                    startTickerLocked()
                    serviceStarter(context, FocusTimerService.ACTION_SYNC)
                }
                TimerStatus.RUNNING -> {
                    // Prevent duplicate timers when already running
                }
            }
            recomputeProtectionLocked(settings)
        }
    }

    fun pause() {
        scope.launch { pauseSuspend() }
    }

    suspend fun pauseSuspend() {
        stateMutex.withLock {
            val current = _timerSnapshot.value
            if (current.status != TimerStatus.RUNNING) return@withLock

            tickerJob?.cancel()
            tickerJob = null

            val now = timeProvider()
            val remaining = ((current.targetEndEpochMs - now + 999L) / 1000L)
                .toInt()
                .coerceIn(1, current.totalDurationSeconds)

            val paused = current.copy(
                status = TimerStatus.PAUSED,
                remainingSeconds = remaining,
                targetEndEpochMs = 0L
            )
            _timerSnapshot.value = paused
            recomputeProtectionLocked(repository.getSettingsOnce())
            repository.preferences.saveTimerSnapshot(paused)
            serviceStarter(context, FocusTimerService.ACTION_SYNC)
        }
    }

    fun stop() {
        scope.launch { stopSuspend() }
    }

    suspend fun stopSuspend() {
        stateMutex.withLock {
            val current = _timerSnapshot.value
            val settings = repository.getSettingsOnce()
            tickerJob?.cancel()
            tickerJob = null

            if (current.sessionType == SessionType.FOCUS &&
                (current.status == TimerStatus.RUNNING || current.status == TimerStatus.PAUSED)
            ) {
                val now = timeProvider()
                val remainingNow = if (current.status == TimerStatus.RUNNING) {
                    ((current.targetEndEpochMs - now + 999L) / 1000L).toInt().coerceAtLeast(0)
                } else {
                    current.remainingSeconds
                }
                val elapsed = (current.totalDurationSeconds - remainingNow).coerceAtLeast(0)
                if (elapsed >= 10) {
                    repository.recordSession(
                        FocusSessionEntity(
                            sessionType = SessionType.FOCUS.name,
                            plannedMinutes = current.totalDurationSeconds / 60,
                            actualSeconds = elapsed,
                            startedAtEpochMs = current.sessionStartEpochMs.takeIf { it > 0L } ?: (now - elapsed * 1000L),
                            endedAtEpochMs = now,
                            dateKey = StatisticsCalculator.todayDateKey(now),
                            completed = false,
                            protectionMode = settings.protectionMode.name
                        )
                    )
                }
            }

            _manualProtectionPaused.value = false
            _lastCompletedSession.value = null
            val focusSec = durationSecondsFor(SessionType.FOCUS, settings)
            val reset = TimerSnapshot(
                sessionType = SessionType.FOCUS,
                status = TimerStatus.IDLE,
                totalDurationSeconds = focusSec,
                remainingSeconds = focusSec,
                targetEndEpochMs = 0L,
                sessionStartEpochMs = 0L,
                completedFocusInCycle = current.completedFocusInCycle
            )
            _timerSnapshot.value = reset
            recomputeProtectionLocked(settings)
            repository.preferences.saveTimerSnapshot(reset)
            serviceStarter(context, FocusTimerService.ACTION_STOP_FOREGROUND)
        }
    }

    fun selectSessionType(type: SessionType) {
        scope.launch {
            stateMutex.withLock {
                val current = _timerSnapshot.value
                if (current.status == TimerStatus.RUNNING || current.status == TimerStatus.PAUSED) return@withLock
                val settings = repository.getSettingsOnce()
                val sec = durationSecondsFor(type, settings)
                _lastCompletedSession.value = null
                val updated = current.copy(
                    sessionType = type,
                    status = TimerStatus.IDLE,
                    totalDurationSeconds = sec,
                    remainingSeconds = sec,
                    targetEndEpochMs = 0L,
                    sessionStartEpochMs = 0L
                )
                _timerSnapshot.value = updated
                recomputeProtectionLocked(settings)
                repository.preferences.saveTimerSnapshot(updated)
            }
        }
    }

    fun setManualProtectionPaused(paused: Boolean) {
        scope.launch {
            stateMutex.withLock {
                val current = _timerSnapshot.value
                val settings = repository.getSettingsOnce()
                if (FocusProtectionEngine.canUserDisableRulesOrPauseProtection(
                        current.status,
                        current.sessionType,
                        settings
                    )
                ) {
                    _manualProtectionPaused.value = paused
                    recomputeProtectionLocked(settings)
                    serviceStarter(context, FocusTimerService.ACTION_SYNC)
                }
            }
        }
    }

    fun dismissCompletionBanner() {
        scope.launch {
            stateMutex.withLock {
                _lastCompletedSession.value = null
                val current = _timerSnapshot.value
                if (current.status == TimerStatus.COMPLETED) {
                    val updated = current.copy(status = TimerStatus.IDLE)
                    _timerSnapshot.value = updated
                    repository.preferences.saveTimerSnapshot(updated)
                }
            }
        }
    }

    suspend fun tickOnceForTest() {
        stateMutex.withLock {
            tickLocked()
        }
    }

    private fun startTickerLocked() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                delay(500L)
                stateMutex.withLock {
                    if (_timerSnapshot.value.status != TimerStatus.RUNNING) return@withLock
                    tickLocked()
                }
            }
        }
    }

    private suspend fun tickLocked() {
        val current = _timerSnapshot.value
        if (current.status != TimerStatus.RUNNING) return
        val now = timeProvider()
        val remaining = ((current.targetEndEpochMs - now + 999L) / 1000L).toInt()
        if (remaining <= 0) {
            val settings = repository.getSettingsOnce()
            completeCurrentSessionLocked(settings = settings, endEpochMs = now)
        } else if (remaining != current.remainingSeconds) {
            val updated = current.copy(remainingSeconds = remaining)
            _timerSnapshot.value = updated
            serviceStarter(context, FocusTimerService.ACTION_SYNC)
        }
    }

    private suspend fun completeCurrentSessionLocked(settings: FocusSettings, endEpochMs: Long) {
        tickerJob?.cancel()
        tickerJob = null

        val finished = _timerSnapshot.value
        val startedAt = finished.sessionStartEpochMs.takeIf { it > 0L }
            ?: (endEpochMs - finished.totalDurationSeconds * 1000L)

        repository.recordSession(
            FocusSessionEntity(
                sessionType = finished.sessionType.name,
                plannedMinutes = finished.totalDurationSeconds / 60,
                actualSeconds = finished.totalDurationSeconds,
                startedAtEpochMs = startedAt,
                endedAtEpochMs = endEpochMs,
                dateKey = StatisticsCalculator.todayDateKey(endEpochMs),
                completed = true,
                protectionMode = settings.protectionMode.name
            )
        )

        alertNotifier(context, finished.sessionType, settings)

        val (nextType, nextCycleCount, shouldAutoStart) = when (finished.sessionType) {
            SessionType.FOCUS -> {
                val incremented = finished.completedFocusInCycle + 1
                if (incremented >= settings.sessionsBeforeLongBreak) {
                    Triple(SessionType.LONG_BREAK, 0, settings.autoStartBreaks)
                } else {
                    Triple(SessionType.SHORT_BREAK, incremented, settings.autoStartBreaks)
                }
            }
            SessionType.SHORT_BREAK, SessionType.LONG_BREAK -> {
                Triple(SessionType.FOCUS, finished.completedFocusInCycle, settings.autoStartFocus)
            }
        }

        val nextTotalSec = durationSecondsFor(nextType, settings)
        _manualProtectionPaused.value = false

        if (shouldAutoStart) {
            val now = timeProvider()
            val autoStarted = TimerSnapshot(
                sessionType = nextType,
                status = TimerStatus.RUNNING,
                totalDurationSeconds = nextTotalSec,
                remainingSeconds = nextTotalSec,
                targetEndEpochMs = now + nextTotalSec * 1000L,
                sessionStartEpochMs = now,
                completedFocusInCycle = nextCycleCount
            )
            _lastCompletedSession.value = finished.sessionType
            _timerSnapshot.value = autoStarted
            recomputeProtectionLocked(settings)
            repository.preferences.saveTimerSnapshot(autoStarted)
            startTickerLocked()
            serviceStarter(context, FocusTimerService.ACTION_START_FOREGROUND)
        } else {
            val ready = TimerSnapshot(
                sessionType = nextType,
                status = TimerStatus.COMPLETED,
                totalDurationSeconds = nextTotalSec,
                remainingSeconds = nextTotalSec,
                targetEndEpochMs = 0L,
                sessionStartEpochMs = 0L,
                completedFocusInCycle = nextCycleCount
            )
            _lastCompletedSession.value = finished.sessionType
            _timerSnapshot.value = ready
            recomputeProtectionLocked(settings)
            repository.preferences.saveTimerSnapshot(ready)
            serviceStarter(context, FocusTimerService.ACTION_STOP_FOREGROUND)
        }
    }

    private fun durationSecondsFor(type: SessionType, settings: FocusSettings): Int {
        return when (type) {
            SessionType.FOCUS -> settings.focusMinutes * 60
            SessionType.SHORT_BREAK -> settings.shortBreakMinutes * 60
            SessionType.LONG_BREAK -> settings.longBreakMinutes * 60
        }
    }

    companion object {
        private const val TAG = "FocusTimerController"

        fun dispatchServiceAction(context: Context, action: String) {
            runCatching {
                val intent = Intent(context, FocusTimerService::class.java).apply {
                    this.action = action
                }
                if (action == FocusTimerService.ACTION_START_FOREGROUND &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure {
                Log.w(TAG, "Service dispatch skipped: ${it.message}")
            }
        }
    }
}
