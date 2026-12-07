package com.example.data.repository

import com.example.data.local.FocusDatabase
import com.example.data.local.FocusSessionEntity
import com.example.data.local.KeywordRuleEntity
import com.example.data.local.WebsiteRuleEntity
import com.example.data.local.YouTubeChannelRuleEntity
import com.example.data.local.YouTubeVideoRuleEntity
import com.example.data.model.FocusSettings
import com.example.data.model.TimerSnapshot
import com.example.data.preferences.FocusPreferencesRepository
import com.example.domain.FocusProtectionEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class FocusRepository(
    private val database: FocusDatabase,
    val preferences: FocusPreferencesRepository
) {
    private val websiteDao = database.websiteRuleDao()
    private val channelDao = database.youtubeChannelRuleDao()
    private val videoDao = database.youtubeVideoRuleDao()
    private val keywordDao = database.keywordRuleDao()
    private val sessionDao = database.focusSessionDao()

    val websiteRules: Flow<List<WebsiteRuleEntity>> = websiteDao.observeAll()
    val youtubeChannelRules: Flow<List<YouTubeChannelRuleEntity>> = channelDao.observeAll()
    val youtubeVideoRules: Flow<List<YouTubeVideoRuleEntity>> = videoDao.observeAll()
    val keywordRules: Flow<List<KeywordRuleEntity>> = keywordDao.observeAll()
    val focusSessions: Flow<List<FocusSessionEntity>> = sessionDao.observeAll()
    val settings: Flow<FocusSettings> = preferences.settingsFlow
    val timerSnapshot: Flow<TimerSnapshot> = preferences.timerSnapshotFlow

    suspend fun ensureDefaultRulesSeeded() {
        preferences.ensureSyncToken()
        if (preferences.isInitialSeedDone()) return

        if (websiteDao.count() == 0) {
            websiteDao.insertAll(
                listOf(
                    WebsiteRuleEntity(pattern = "instagram.com", isAllowed = false, note = "Social media"),
                    WebsiteRuleEntity(pattern = "facebook.com", isAllowed = false, note = "Social media"),
                    WebsiteRuleEntity(pattern = "tiktok.com", isAllowed = false, note = "Short video"),
                    WebsiteRuleEntity(pattern = "x.com", isAllowed = false, note = "Social media"),
                    WebsiteRuleEntity(pattern = "twitter.com", isAllowed = false, note = "Social media"),
                    WebsiteRuleEntity(pattern = "reddit.com", isAllowed = false, note = "Social feed"),
                    WebsiteRuleEntity(pattern = "netflix.com", isAllowed = false, note = "Video streaming"),
                    WebsiteRuleEntity(pattern = "twitch.tv", isAllowed = false, note = "Live streams"),
                    WebsiteRuleEntity(pattern = "khanacademy.org", isAllowed = true, note = "Educational"),
                    WebsiteRuleEntity(pattern = "wikipedia.org", isAllowed = true, note = "Reference"),
                    WebsiteRuleEntity(pattern = "classroom.google.com", isAllowed = true, note = "Schoolwork"),
                    WebsiteRuleEntity(pattern = "coursera.org", isAllowed = true, note = "Online courses")
                )
            )
        }

        if (keywordDao.count() == 0) {
            keywordDao.insertAll(
                listOf(
                    KeywordRuleEntity(keyword = "Gaming", isAllowedException = false),
                    KeywordRuleEntity(keyword = "Funny", isAllowedException = false),
                    KeywordRuleEntity(keyword = "Reaction", isAllowedException = false),
                    KeywordRuleEntity(keyword = "Prank", isAllowedException = false),
                    KeywordRuleEntity(keyword = "Entertainment", isAllowedException = false),
                    KeywordRuleEntity(keyword = "Vlog", isAllowedException = false),
                    KeywordRuleEntity(keyword = "Meme", isAllowedException = false),
                    KeywordRuleEntity(keyword = "Mathematics", isAllowedException = true),
                    KeywordRuleEntity(keyword = "Physics", isAllowedException = true),
                    KeywordRuleEntity(keyword = "Chemistry", isAllowedException = true),
                    KeywordRuleEntity(keyword = "Programming", isAllowedException = true),
                    KeywordRuleEntity(keyword = "Lecture", isAllowedException = true),
                    KeywordRuleEntity(keyword = "Tutorial", isAllowedException = true)
                )
            )
        }

        preferences.markInitialSeedDone()
    }

    suspend fun addWebsiteRule(
        rawPattern: String,
        isAllowed: Boolean,
        includeSubdomains: Boolean = true,
        note: String = ""
    ): Boolean {
        val normalized = FocusProtectionEngine.normalizeWebsitePattern(rawPattern)
        if (normalized.isBlank()) return false
        websiteDao.insert(
            WebsiteRuleEntity(
                pattern = normalized,
                isAllowed = isAllowed,
                includeSubdomains = includeSubdomains,
                note = note.trim()
            )
        )
        return true
    }

    suspend fun addWebsiteRulesBatch(entries: List<Pair<String, String>>): Int {
        val existingPatterns = websiteDao.getAllOnce()
            .filter { !it.isAllowed }
            .map { it.pattern.lowercase() }
            .toSet()
        val toInsert = entries.mapNotNull { (rawPattern, note) ->
            val normalized = FocusProtectionEngine.normalizeWebsitePattern(rawPattern)
            if (normalized.isBlank() || normalized.lowercase() in existingPatterns) {
                null
            } else {
                WebsiteRuleEntity(
                    pattern = normalized,
                    isAllowed = false,
                    includeSubdomains = true,
                    note = note.trim()
                )
            }
        }
        if (toInsert.isNotEmpty()) {
            websiteDao.insertAll(toInsert)
        }
        return toInsert.size
    }

    suspend fun updateWebsiteRule(rule: WebsiteRuleEntity) {
        val normalized = FocusProtectionEngine.normalizeWebsitePattern(rule.pattern)
        if (normalized.isNotBlank()) {
            websiteDao.update(rule.copy(pattern = normalized))
        }
    }

    suspend fun deleteWebsiteRule(rule: WebsiteRuleEntity) = websiteDao.delete(rule)

    suspend fun addYouTubeChannel(rawInput: String, customDisplayName: String = ""): Boolean {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return false
        val (identifier, extractedDisplay) = FocusProtectionEngine.extractYouTubeChannelIdentifier(trimmed)
        if (identifier.isBlank()) return false
        val display = customDisplayName.trim().ifBlank { extractedDisplay }
        val url = if (trimmed.startsWith("http")) trimmed else ""
        channelDao.insert(
            YouTubeChannelRuleEntity(
                channelIdentifier = identifier,
                displayName = display,
                sourceUrl = url
            )
        )
        return true
    }

    suspend fun toggleChannelRule(rule: YouTubeChannelRuleEntity) {
        channelDao.update(rule.copy(isEnabled = !rule.isEnabled))
    }

    suspend fun deleteYouTubeChannel(rule: YouTubeChannelRuleEntity) = channelDao.delete(rule)

    suspend fun addYouTubeVideos(multilineUrls: String, customTitle: String = ""): Int {
        val tokens = multilineUrls
            .split("\n", ",", " ")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val toInsert = mutableListOf<YouTubeVideoRuleEntity>()
        for (token in tokens) {
            val videoId = FocusProtectionEngine.extractYouTubeVideoId(token) ?: continue
            val normalizedUrl = if (token.startsWith("http")) token else "https://www.youtube.com/watch?v=$videoId"
            toInsert += YouTubeVideoRuleEntity(
                videoId = videoId,
                videoUrl = normalizedUrl,
                title = customTitle.trim().ifBlank { "Video $videoId" }
            )
        }
        if (toInsert.isNotEmpty()) {
            videoDao.insertAll(toInsert)
        }
        return toInsert.size
    }

    suspend fun deleteYouTubeVideo(rule: YouTubeVideoRuleEntity) = videoDao.delete(rule)

    suspend fun addKeyword(keyword: String, isAllowedException: Boolean): Boolean {
        val clean = keyword.trim()
        if (clean.isBlank()) return false
        keywordDao.insert(
            KeywordRuleEntity(
                keyword = clean,
                isAllowedException = isAllowedException
            )
        )
        return true
    }

    suspend fun toggleKeyword(rule: KeywordRuleEntity) {
        keywordDao.update(rule.copy(isEnabled = !rule.isEnabled))
    }

    suspend fun deleteKeyword(rule: KeywordRuleEntity) = keywordDao.delete(rule)

    suspend fun recordSession(session: FocusSessionEntity) {
        sessionDao.insert(session)
    }

    suspend fun getAllWebsiteRulesOnce(): List<WebsiteRuleEntity> = websiteDao.getAllOnce()
    suspend fun getAllChannelRulesOnce(): List<YouTubeChannelRuleEntity> = channelDao.getAllOnce()
    suspend fun getAllVideoRulesOnce(): List<YouTubeVideoRuleEntity> = videoDao.getAllOnce()
    suspend fun getAllKeywordRulesOnce(): List<KeywordRuleEntity> = keywordDao.getAllOnce()
    suspend fun getAllSessionsOnce(): List<FocusSessionEntity> = sessionDao.getAllOnce()
    suspend fun getSettingsOnce(): FocusSettings = settings.first()
}
