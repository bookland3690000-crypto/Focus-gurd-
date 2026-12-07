package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.AppThemeMode
import com.example.data.model.FocusSettings
import com.example.data.model.NotificationSoundOption
import com.example.data.model.PauseProtectionPolicy
import com.example.data.model.ProtectionMode
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.SoftGreen

@Composable
fun SettingsScreen(
    settings: FocusSettings,
    canModifyProtection: Boolean,
    onUpdateDurations: (focusMin: Int?, shortBreakMin: Int?, longBreakMin: Int?, sessionsBeforeLong: Int?) -> Unit,
    onSetAutoStartBreaks: (Boolean) -> Unit,
    onSetAutoStartFocus: (Boolean) -> Unit,
    onSetProtectionMode: (ProtectionMode) -> Unit,
    onSetPausePolicy: (PauseProtectionPolicy) -> Unit,
    onSetCustomToggles: (websites: Boolean?, youtube: Boolean?, keywords: Boolean?) -> Unit,
    onSetBlockAdultSites: (Boolean) -> Unit,
    onSetBlockKeywordsOnWebsites: (Boolean) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetNotificationSound: (NotificationSoundOption) -> Unit,
    onSetLocalSyncEnabled: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )

            // Pomodoro Durations
            SettingsSectionCard(title = "Pomodoro Timer") {
                DurationStepperRow(
                    label = "Focus Duration",
                    valueText = "${settings.focusMinutes} min",
                    onDecrement = { onUpdateDurations((settings.focusMinutes - 5).coerceAtLeast(1), null, null, null) },
                    onIncrement = { onUpdateDurations((settings.focusMinutes + 5).coerceAtMost(180), null, null, null) },
                    testTagPrefix = "focus_duration"
                )
                DurationStepperRow(
                    label = "Short Break",
                    valueText = "${settings.shortBreakMinutes} min",
                    onDecrement = { onUpdateDurations(null, (settings.shortBreakMinutes - 1).coerceAtLeast(1), null, null) },
                    onIncrement = { onUpdateDurations(null, (settings.shortBreakMinutes + 1).coerceAtMost(60), null, null) },
                    testTagPrefix = "short_break"
                )
                DurationStepperRow(
                    label = "Long Break",
                    valueText = "${settings.longBreakMinutes} min",
                    onDecrement = { onUpdateDurations(null, null, (settings.longBreakMinutes - 5).coerceAtLeast(5), null) },
                    onIncrement = { onUpdateDurations(null, null, (settings.longBreakMinutes + 5).coerceAtMost(90), null) },
                    testTagPrefix = "long_break"
                )
                DurationStepperRow(
                    label = "Sessions Before Long Break",
                    valueText = "${settings.sessionsBeforeLongBreak}",
                    onDecrement = { onUpdateDurations(null, null, null, (settings.sessionsBeforeLongBreak - 1).coerceAtLeast(1)) },
                    onIncrement = { onUpdateDurations(null, null, null, (settings.sessionsBeforeLongBreak + 1).coerceAtMost(10)) },
                    testTagPrefix = "sessions_before_long"
                )

                SwitchSettingRow(
                    label = "Auto-start breaks",
                    subtitle = "Automatically begin short or long break when focus ends",
                    checked = settings.autoStartBreaks,
                    onCheckedChange = onSetAutoStartBreaks
                )
                SwitchSettingRow(
                    label = "Auto-start next focus session",
                    subtitle = "Automatically start focus timer when break ends",
                    checked = settings.autoStartFocus,
                    onCheckedChange = onSetAutoStartFocus
                )
            }

            // Protection Mode
            SettingsSectionCard(title = "Focus Protection Engine") {
                ProtectionMode.entries.forEach { mode ->
                    val selected = settings.protectionMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = canModifyProtection || selected) {
                                onSetProtectionMode(mode)
                            }
                            .padding(vertical = 6.dp)
                            .testTag("protection_mode_${mode.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { if (canModifyProtection || selected) onSetProtectionMode(mode) },
                            enabled = canModifyProtection || selected
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = mode.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (settings.protectionMode == ProtectionMode.CUSTOM) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Custom Mode Filters",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            SwitchSettingRow(
                                label = "Website Blocker",
                                subtitle = "Enforce blocked & allowed website domains",
                                checked = settings.customBlockWebsites,
                                onCheckedChange = { onSetCustomToggles(it, null, null) }
                            )
                            SwitchSettingRow(
                                label = "YouTube Channel & Video Rules",
                                subtitle = "Block selected channels and video URLs",
                                checked = settings.customBlockYouTube,
                                onCheckedChange = { onSetCustomToggles(null, it, null) }
                            )
                            SwitchSettingRow(
                                label = "Smart Keyword Filter",
                                subtitle = "Filter distraction keywords while keeping educational topics",
                                checked = settings.customBlockKeywords,
                                onCheckedChange = { onSetCustomToggles(null, null, it) }
                            )
                        }
                    }
                }

                SwitchSettingRow(
                    label = "Adult & NSFW Content Shield",
                    subtitle = "Automatically block adult domains, .xxx/.porn/.adult TLDs, and explicit searches",
                    checked = settings.blockAdultSites,
                    onCheckedChange = {
                        if (canModifyProtection || it) onSetBlockAdultSites(it)
                    }
                )
                SwitchSettingRow(
                    label = "Filter Distraction Keywords on Websites",
                    subtitle = "Block websites and web searches matching your blocked keywords",
                    checked = settings.blockKeywordsOnWebsites,
                    onCheckedChange = {
                        if (canModifyProtection || it) onSetBlockKeywordsOnWebsites(it)
                    }
                )

                Text(
                    text = "Pause Policy",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                PauseProtectionPolicy.entries.forEach { policy ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetPausePolicy(policy) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.pausePolicy == policy,
                            onClick = { onSetPausePolicy(policy) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = policy.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Theme & Sounds
            SettingsSectionCard(title = "Appearance & Alerts") {
                Text(
                    text = "Theme",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AppThemeMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetThemeMode(mode) }
                            .padding(vertical = 4.dp)
                            .testTag("theme_mode_${mode.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.themeMode == mode,
                            onClick = { onSetThemeMode(mode) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(mode.title, style = MaterialTheme.typography.bodyLarge)
                    }
                }

                Text(
                    text = "Session Completion Sound",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                NotificationSoundOption.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetNotificationSound(option) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.notificationSound == option,
                            onClick = { onSetNotificationSound(option) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(option.title, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            // Permissions & Privacy
            SettingsSectionCard(title = "Permissions, Sync & Privacy") {
                SwitchSettingRow(
                    label = "Local Chrome Extension Sync Bridge",
                    subtitle = "Runs on 127.0.0.1:${settings.syncPort} only (no external uploads)",
                    checked = settings.localSyncEnabled,
                    onCheckedChange = onSetLocalSyncEnabled
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = null,
                                tint = if (hasNotificationPermission) SoftGreen else AmberWarning,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (hasNotificationPermission) {
                                    "Notifications: Granted"
                                } else {
                                    "Notifications: Permission Needed"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (hasNotificationPermission) SoftGreen else AmberWarning
                            )
                        }
                        Text(
                            text = "Used only to show your live countdown in the background and alert you when a focus or break session ends.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                OutlinedButton(
                                    onClick = {
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                ) {
                                    Text("Allow Notifications")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(intent)
                                }
                            ) {
                                Text("Manage / Revoke")
                            }
                        }
                    }
                }

                var accessibilityEnabled by remember {
                    mutableStateOf(
                        com.example.service.FocusAccessibilityService.isAccessibilityServiceEnabled(context)
                    )
                }
                androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    accessibilityEnabled =
                        com.example.service.FocusAccessibilityService.isAccessibilityServiceEnabled(context)
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (accessibilityEnabled) {
                                "Chrome & YouTube Accessibility Shield: Enabled"
                            } else {
                                "Chrome & YouTube Accessibility Shield: Disabled"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (accessibilityEnabled) SoftGreen else AmberWarning
                        )
                        Text(
                            text = "Optional user-enabled service that detects distracting websites in Android Chrome/browsers and YouTube distraction videos during active focus sessions. If Android shows \"Restricted setting\", open App Info -> ⋮ -> Allow restricted settings first.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    com.example.service.FocusAccessibilityService.openAccessibilitySettings(context)
                                }
                            ) {
                                Text(if (accessibilityEnabled) "Manage in Settings" else "Open Accessibility")
                            }
                            OutlinedButton(
                                onClick = {
                                    com.example.service.FocusAccessibilityService.openAppInfoSettings(context)
                                }
                            ) {
                                Text("App Info")
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = SoftGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Privacy Commitment: All timers, rules, and statistics stay 100% on your device. Focus Guard never collects or uploads your browsing history.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun DurationStepperRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalIconButton(
                onClick = onDecrement,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_minus")
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Decrease $label")
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("${testTagPrefix}_value")
            )
            FilledTonalIconButton(
                onClick = onIncrement,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_plus")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Increase $label")
            }
        }
    }
}

@Composable
private fun SwitchSettingRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
