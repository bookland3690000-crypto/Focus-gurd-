package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FocusSettings
import com.example.data.model.FocusStatistics
import com.example.data.model.ProtectionMode
import com.example.data.model.SessionType
import com.example.data.model.TimerSnapshot
import com.example.data.model.TimerStatus
import com.example.domain.FocusProtectionEngine
import com.example.domain.StatisticsCalculator
import com.example.ui.components.PomodoroTimerRing
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.SoftGreen

@Composable
fun HomeScreen(
    snapshot: TimerSnapshot,
    settings: FocusSettings,
    statistics: FocusStatistics,
    isProtectionActive: Boolean,
    manualProtectionPaused: Boolean,
    lastCompletedSession: SessionType?,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onSelectSessionType: (SessionType) -> Unit,
    onDismissCompletion: () -> Unit,
    onTogglePauseProtection: (Boolean) -> Unit,
    onOpenStudyBrowser: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPauseProtectionConfirm by remember { mutableStateOf(false) }
    var showAccessibilityConsent by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var accessibilityEnabled by remember {
        mutableStateOf(com.example.service.FocusAccessibilityService.isAccessibilityServiceEnabled(context))
    }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        accessibilityEnabled = com.example.service.FocusAccessibilityService.isAccessibilityServiceEnabled(context)
    }

    val canModifyProtection = FocusProtectionEngine.canUserDisableRulesOrPauseProtection(
        timerStatus = snapshot.status,
        sessionType = snapshot.sessionType,
        settings = settings
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                        MaterialTheme.colorScheme.background
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "FOCUS GUARD",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = settings.protectionMode.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = onOpenStudyBrowser,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_study_browser_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = "Open Study Browser",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Study Browser", style = MaterialTheme.typography.labelMedium)
                }
            }

            // Protection Status Pill
            ProtectionStatusBanner(
                isProtectionActive = isProtectionActive,
                timerStatus = snapshot.status,
                sessionType = snapshot.sessionType,
                protectionMode = settings.protectionMode,
                manualProtectionPaused = manualProtectionPaused,
                canModify = canModifyProtection,
                onToggleProtection = { wantPause ->
                    if (wantPause && settings.protectionMode == ProtectionMode.NORMAL) {
                        showPauseProtectionConfirm = true
                    } else {
                        onTogglePauseProtection(wantPause)
                    }
                }
            )

            // Android Chrome & YouTube Guard Status Pill
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAccessibilityConsent = true },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (accessibilityEnabled) SoftGreen.copy(alpha = 0.4f)
                    else MaterialTheme.colorScheme.outline
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = if (accessibilityEnabled) {
                                "Chrome & YouTube Guard: ENABLED"
                            } else {
                                "Chrome & YouTube Guard: OFF"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (accessibilityEnabled) SoftGreen else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (accessibilityEnabled) {
                                "Blocking distracting sites in Chrome & YouTube automatically during focus."
                            } else {
                                "Enable Accessibility Shield to block Chrome sites & YouTube distractions on this device."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { showAccessibilityConsent = true },
                        modifier = Modifier.testTag("accessibility_shield_button")
                    ) {
                        Text(if (accessibilityEnabled) "Manage" else "Enable")
                    }
                }
            }

            // Session Completion Card
            AnimatedVisibility(
                visible = lastCompletedSession != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                lastCompletedSession?.let { finished ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        ),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = SoftGreen
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "${finished.label} COMPLETE",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = "Next up: ${snapshot.sessionType.label}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            TextButton(onClick = onDismissCompletion) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            // Session Selector Pills (enabled when not actively running/paused)
            val selectorEnabled = snapshot.status == TimerStatus.IDLE || snapshot.status == TimerStatus.COMPLETED
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                SessionType.entries.forEach { type ->
                    val selected = snapshot.sessionType == type
                    FilterChip(
                        selected = selected,
                        onClick = { if (selectorEnabled) onSelectSessionType(type) },
                        enabled = selectorEnabled || selected,
                        label = {
                            Text(
                                text = when (type) {
                                    SessionType.FOCUS -> "Focus"
                                    SessionType.SHORT_BREAK -> "Short Break"
                                    SessionType.LONG_BREAK -> "Long Break"
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("session_chip_${type.name.lowercase()}")
                    )
                }
            }

            // Large Circular Pomodoro Timer
            PomodoroTimerRing(
                snapshot = snapshot,
                sessionsBeforeLongBreak = settings.sessionsBeforeLongBreak,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            )

            // Primary Timer Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (snapshot.status) {
                    TimerStatus.IDLE, TimerStatus.COMPLETED -> {
                        Button(
                            onClick = onStartOrResume,
                            modifier = Modifier
                                .height(56.dp)
                                .widthIn(min = 180.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("timer_primary_button"),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_start),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    TimerStatus.RUNNING -> {
                        Button(
                            onClick = onPause,
                            modifier = Modifier
                                .height(56.dp)
                                .widthIn(min = 150.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("timer_primary_button"),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_pause),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        OutlinedButton(
                            onClick = onStop,
                            modifier = Modifier
                                .height(56.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("timer_stop_button"),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_stop))
                        }
                    }
                    TimerStatus.PAUSED -> {
                        Button(
                            onClick = onStartOrResume,
                            modifier = Modifier
                                .height(56.dp)
                                .widthIn(min = 150.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("timer_primary_button"),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_resume),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        OutlinedButton(
                            onClick = onStop,
                            modifier = Modifier
                                .height(56.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("timer_stop_button"),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_stop))
                        }
                    }
                }
            }

            // Today's Progress Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("todays_progress_card"),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Today's Progress",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = "Daily focus streak",
                                tint = AmberWarning,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${statistics.dailyStreak}d streak",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberWarning
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProgressMiniTile(
                            label = "Focused Today",
                            value = if (statistics.todayFocusSeconds == 0) "0m"
                            else StatisticsCalculator.formatDurationReadable(statistics.todayFocusSeconds),
                            modifier = Modifier.weight(1f)
                        )
                        ProgressMiniTile(
                            label = "Completed",
                            value = "${statistics.todayCompletedSessions} sessions",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Protection",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = when {
                                isProtectionActive -> "ACTIVE"
                                manualProtectionPaused -> "TEMPORARILY PAUSED"
                                snapshot.status == TimerStatus.PAUSED -> "PAUSED"
                                else -> "STANDBY"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isProtectionActive) SoftGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("protection_status_value")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showPauseProtectionConfirm) {
        AlertDialog(
            onDismissRequest = { showPauseProtectionConfirm = false },
            title = { Text("Pause distraction protection?") },
            text = {
                Text(
                    "Your focus session is still active. Pausing protection temporarily allows blocked websites and videos until resumed."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPauseProtectionConfirm = false
                        onTogglePauseProtection(true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberWarning)
                ) {
                    Text("Pause Protection")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPauseProtectionConfirm = false }) {
                    Text("Keep Active")
                }
            }
        )
    }

    if (showAccessibilityConsent) {
        AlertDialog(
            onDismissRequest = { showAccessibilityConsent = false },
            title = { Text("Enable Chrome & YouTube Guard") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Focus Guard uses Android Accessibility Services strictly during active Focus sessions to check browser URLs and visible YouTube titles/channels. Zero history is stored or uploaded."
                    )
                    Text(
                        "How to enable:\n" +
                            "1. Tap Open Accessibility -> select Focus Guard -> turn ON Use Focus Guard.\n" +
                            "2. If the switch is grayed out (\"Restricted setting\" on Android 13+), tap App Info below -> tap ⋮ (top right) -> Allow restricted settings, then return to Accessibility.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityConsent = false
                        com.example.service.FocusAccessibilityService.openAccessibilitySettings(context)
                    }
                ) {
                    Text("Open Accessibility")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showAccessibilityConsent = false
                            com.example.service.FocusAccessibilityService.openAppInfoSettings(context)
                        }
                    ) {
                        Text("App Info")
                    }
                    TextButton(onClick = { showAccessibilityConsent = false }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}

@Composable
private fun ProtectionStatusBanner(
    isProtectionActive: Boolean,
    timerStatus: TimerStatus,
    sessionType: SessionType,
    protectionMode: ProtectionMode,
    manualProtectionPaused: Boolean,
    canModify: Boolean,
    onToggleProtection: (Boolean) -> Unit
) {
    val activeFocus = sessionType == SessionType.FOCUS &&
        (timerStatus == TimerStatus.RUNNING || timerStatus == TimerStatus.PAUSED)

    val containerColor = when {
        isProtectionActive -> MaterialTheme.colorScheme.tertiaryContainer
        manualProtectionPaused && activeFocus -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val accentColor = when {
        isProtectionActive -> SoftGreen
        manualProtectionPaused && activeFocus -> AmberWarning
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Icon(
                    imageVector = if (isProtectionActive) Icons.Filled.Shield else Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = when {
                            isProtectionActive -> "Distraction Protection: ACTIVE"
                            manualProtectionPaused && activeFocus -> "Protection Paused (Session Running)"
                            sessionType != SessionType.FOCUS && timerStatus == TimerStatus.RUNNING ->
                                "Break Time — Rules Relaxed"
                            else -> "Protection Ready (Starts with Focus)"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!canModify && activeFocus) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${protectionMode.title} locked until session ends",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (activeFocus && canModify) {
                TextButton(
                    onClick = { onToggleProtection(!manualProtectionPaused) },
                    modifier = Modifier.testTag("toggle_protection_pause_button")
                ) {
                    Text(if (manualProtectionPaused) "Resume Guard" else "Pause Guard")
                }
            }
        }
    }
}

@Composable
private fun ProgressMiniTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
