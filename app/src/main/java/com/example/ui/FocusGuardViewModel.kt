package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FocusGuardApplication
import com.example.data.local.KeywordRuleEntity
import com.example.data.local.WebsiteRuleEntity
import com.example.data.local.YouTubeChannelRuleEntity
import com.example.data.local.YouTubeVideoRuleEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.FocusSettings
import com.example.data.model.FocusStatistics
import com.example.data.model.NotificationSoundOption
import com.example.data.model.PauseProtectionPolicy
import com.example.data.model.ProtectionMode
import com.example.data.model.RuleConflict
import com.example.data.model.RuleEvaluationResult
import com.example.data.model.SessionType
import com.example.data.model.TimerSnapshot
import com.example.domain.FocusProtectionEngine
import com.example.domain.StatisticsCalculator
import com.example.domain.SyncPayloadBuilder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FocusGuardViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FocusGuardApplication
    private val repository = app.repository
    private val timerController = app.timerController

    val timerSnapshot: StateFlow<TimerSnapshot> = timerController.timerSnapshot
    val settings: StateFlow<FocusSettings> = timerController.settingsFlow
    val isProtectionActive: StateFlow<Boolean> = timerController.isProtectionActive
    val manualProtectionPaused: StateFlow<Boolean> = timerController.manualProtectionPaused
    val lastCompletedSession: StateFlow<SessionType?> = timerController.lastCompletedSession

    val websiteRules: StateFlow<List<WebsiteRuleEntity>> = repository.websiteRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val youtubeChannelRules: StateFlow<List<YouTubeChannelRuleEntity>> = repository.youtubeChannelRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val youtubeVideoRules: StateFlow<List<YouTubeVideoRuleEntity>> = repository.youtubeVideoRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val keywordRules: StateFlow<List<KeywordRuleEntity>> = repository.keywordRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val focusSessions = repository.focusSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val statistics: StateFlow<FocusStatistics> = focusSessions
        .map { sessions -> StatisticsCalculator.calculate(sessions) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusStatistics())

    val ruleConflicts: StateFlow<List<RuleConflict>> = websiteRules
        .map { rules -> FocusProtectionEngine.detectWebsiteConflicts(rules) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val canModifyRules: StateFlow<Boolean> = combine(timerSnapshot, settings) { snap, sett ->
        FocusProtectionEngine.canUserDisableRulesOrPauseProtection(
            timerStatus = snap.status,
            sessionType = snap.sessionType,
            settings = sett
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    // Timer controls
    fun startOrResumeTimer() = timerController.startOrResume()
    fun pauseTimer() = timerController.pause()
    fun stopTimer() = timerController.stop()
    fun selectSessionType(type: SessionType) = timerController.selectSessionType(type)
    fun dismissCompletionBanner() = timerController.dismissCompletionBanner()
    fun setManualProtectionPaused(paused: Boolean) = timerController.setManualProtectionPaused(paused)

    // Website Rules
    fun addWebsiteRule(pattern: String, isAllowed: Boolean, includeSubdomains: Boolean, note: String) {
        viewModelScope.launch {
            val added = repository.addWebsiteRule(pattern, isAllowed, includeSubdomains, note)
            _statusBanner.value = if (added) {
                if (isAllowed) "Allowed site added" else "Blocked site added"
            } else {
                "Please enter a valid domain or URL"
            }
        }
    }

    fun addWebsiteRulePack(packLabel: String, entries: List<Pair<String, String>>) {
        viewModelScope.launch {
            val count = repository.addWebsiteRulesBatch(entries)
            _statusBanner.value = if (count > 0) {
                "Added $count $packLabel site${if (count > 1) "s" else ""} to blocked list"
            } else {
                "All $packLabel sites are already in your blocked list"
            }
        }
    }

    fun updateWebsiteRule(rule: WebsiteRuleEntity) {
        if (!canModifyRules.value && !rule.isAllowed && !rule.isEnabled) {
            _statusBanner.value = "Strict Mode is active during this focus session"
            return
        }
        viewModelScope.launch {
            if (!canModifyRules.value && !rule.isAllowed) {
                _statusBanner.value = "Strict Mode: cannot weaken block rules during focus"
                return@launch
            }
            repository.updateWebsiteRule(rule)
        }
    }

    fun deleteWebsiteRule(rule: WebsiteRuleEntity) {
        if (!canModifyRules.value && !rule.isAllowed) {
            _statusBanner.value = "Strict Mode: block rules are locked until session ends"
            return
        }
        viewModelScope.launch { repository.deleteWebsiteRule(rule) }
    }

    // YouTube Channel Rules
    fun addYouTubeChannel(input: String, displayName: String) {
        viewModelScope.launch {
            val ok = repository.addYouTubeChannel(input, displayName)
            _statusBanner.value = if (ok) "YouTube channel added to blocklist" else "Enter a channel URL, @handle, or ID"
        }
    }

    fun toggleYouTubeChannel(rule: YouTubeChannelRuleEntity) {
        if (!canModifyRules.value && rule.isEnabled) {
            _statusBanner.value = "Strict Mode: cannot disable channel blocks during focus"
            return
        }
        viewModelScope.launch { repository.toggleChannelRule(rule) }
    }

    fun deleteYouTubeChannel(rule: YouTubeChannelRuleEntity) {
        if (!canModifyRules.value) {
            _statusBanner.value = "Strict Mode: channel blocklist is locked during focus"
            return
        }
        viewModelScope.launch { repository.deleteYouTubeChannel(rule) }
    }

    // YouTube Video Rules
    fun addYouTubeVideos(multilineUrls: String, customTitle: String) {
        viewModelScope.launch {
            val count = repository.addYouTubeVideos(multilineUrls, customTitle)
            _statusBanner.value = if (count > 0) {
                "Added $count blocked YouTube video${if (count > 1) "s" else ""}"
            } else {
                "No valid YouTube video URLs or 11-character IDs found"
            }
        }
    }

    fun deleteYouTubeVideo(rule: YouTubeVideoRuleEntity) {
        if (!canModifyRules.value) {
            _statusBanner.value = "Strict Mode: video blocklist is locked during focus"
            return
        }
        viewModelScope.launch { repository.deleteYouTubeVideo(rule) }
    }

    // Keyword Rules
    fun addKeyword(keyword: String, isEducationalExemption: Boolean) {
        viewModelScope.launch {
            val ok = repository.addKeyword(keyword, isEducationalExemption)
            _statusBanner.value = if (ok) {
                if (isEducationalExemption) "Educational exemption added" else "Blocked keyword added"
            } else {
                "Enter a keyword"
            }
        }
    }

    fun toggleKeyword(rule: KeywordRuleEntity) {
        if (!canModifyRules.value && !rule.isAllowedException && rule.isEnabled) {
            _statusBanner.value = "Strict Mode: cannot disable blocked keywords during focus"
            return
        }
        viewModelScope.launch { repository.toggleKeyword(rule) }
    }

    fun deleteKeyword(rule: KeywordRuleEntity) {
        if (!canModifyRules.value && !rule.isAllowedException) {
            _statusBanner.value = "Strict Mode: blocked keywords are locked during focus"
            return
        }
        viewModelScope.launch { repository.deleteKeyword(rule) }
    }

    // Evaluation helper (used by Study Browser & Rule Tester)
    fun evaluateContent(
        url: String,
        title: String = "",
        channelNameOrId: String = ""
    ): RuleEvaluationResult {
        return FocusProtectionEngine.evaluateAnyUrl(
            url = url,
            pageTitle = title,
            channelNameOrId = channelNameOrId,
            websiteRules = websiteRules.value,
            channelRules = youtubeChannelRules.value,
            videoRules = youtubeVideoRules.value,
            keywordRules = keywordRules.value,
            settings = settings.value
        )
    }

    fun buildCurrentSyncJson(): String {
        return SyncPayloadBuilder.buildSyncJson(
            snapshot = timerSnapshot.value,
            settings = settings.value,
            protectionActive = isProtectionActive.value,
            websiteRules = websiteRules.value,
            channelRules = youtubeChannelRules.value,
            videoRules = youtubeVideoRules.value,
            keywordRules = keywordRules.value
        )
    }

    // Settings updates
    fun updatePomodoroDurations(
        focusMin: Int? = null,
        shortBreakMin: Int? = null,
        longBreakMin: Int? = null,
        sessionsBeforeLong: Int? = null
    ) {
        viewModelScope.launch {
            repository.preferences.updateSettings { current ->
                current.copy(
                    focusMinutes = focusMin ?: current.focusMinutes,
                    shortBreakMinutes = shortBreakMin ?: current.shortBreakMinutes,
                    longBreakMinutes = longBreakMin ?: current.longBreakMinutes,
                    sessionsBeforeLongBreak = sessionsBeforeLong ?: current.sessionsBeforeLongBreak
                )
            }
        }
    }

    fun setAutoStartBreaks(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(autoStartBreaks = enabled) }
        }
    }

    fun setAutoStartFocus(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(autoStartFocus = enabled) }
        }
    }

    fun setProtectionMode(mode: ProtectionMode) {
        if (!canModifyRules.value && settings.value.protectionMode == ProtectionMode.STRICT) {
            _statusBanner.value = "Cannot leave Strict Mode while a focus session is active"
            return
        }
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(protectionMode = mode) }
        }
    }

    fun setPausePolicy(policy: PauseProtectionPolicy) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(pausePolicy = policy) }
        }
    }

    fun setCustomToggles(websites: Boolean? = null, youtube: Boolean? = null, keywords: Boolean? = null) {
        viewModelScope.launch {
            repository.preferences.updateSettings { current ->
                current.copy(
                    customBlockWebsites = websites ?: current.customBlockWebsites,
                    customBlockYouTube = youtube ?: current.customBlockYouTube,
                    customBlockKeywords = keywords ?: current.customBlockKeywords
                )
            }
        }
    }

    fun setBlockAdultSites(enabled: Boolean) {
        if (!canModifyRules.value && !enabled) {
            _statusBanner.value = "Strict Mode: Adult Content Shield cannot be disabled during focus"
            return
        }
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(blockAdultSites = enabled) }
        }
    }

    fun setBlockKeywordsOnWebsites(enabled: Boolean) {
        if (!canModifyRules.value && !enabled) {
            _statusBanner.value = "Strict Mode: Web Keyword Filter cannot be disabled during focus"
            return
        }
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(blockKeywordsOnWebsites = enabled) }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(themeMode = mode) }
        }
    }

    fun setNotificationSound(option: NotificationSoundOption) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(notificationSound = option) }
        }
    }

    fun setLocalSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.updateSettings { it.copy(localSyncEnabled = enabled) }
        }
    }

    fun regenerateSyncToken() {
        viewModelScope.launch {
            repository.preferences.regenerateSyncToken()
            _statusBanner.value = "New Chrome extension pairing token generated"
        }
    }
}
