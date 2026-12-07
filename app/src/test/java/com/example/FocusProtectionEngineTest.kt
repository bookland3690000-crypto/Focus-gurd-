package com.example

import com.example.data.local.FocusSessionEntity
import com.example.data.local.KeywordRuleEntity
import com.example.data.local.WebsiteRuleEntity
import com.example.data.local.YouTubeChannelRuleEntity
import com.example.data.local.YouTubeVideoRuleEntity
import com.example.data.model.FocusSettings
import com.example.data.model.PauseProtectionPolicy
import com.example.data.model.ProtectionMode
import com.example.data.model.SessionType
import com.example.data.model.TimerStatus
import com.example.domain.FocusProtectionEngine
import com.example.domain.StatisticsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class FocusProtectionEngineTest {

    private val defaultSettings = FocusSettings()

    @Test
    fun `explicit allow overrides general block on same domain`() {
        val rules = listOf(
            WebsiteRuleEntity(pattern = "reddit.com", isAllowed = false),
            WebsiteRuleEntity(pattern = "reddit.com", isAllowed = true)
        )
        val result = FocusProtectionEngine.evaluateWebsite("https://www.reddit.com/r/learnprogramming", rules, defaultSettings)
        assertFalse(result.isBlocked)
    }

    @Test
    fun `more specific subdomain allow overrides broader domain block`() {
        val rules = listOf(
            WebsiteRuleEntity(pattern = "google.com", isAllowed = false, includeSubdomains = true),
            WebsiteRuleEntity(pattern = "classroom.google.com", isAllowed = true, includeSubdomains = true)
        )
        val classroom = FocusProtectionEngine.evaluateWebsite("https://classroom.google.com/u/0/h", rules, defaultSettings)
        val search = FocusProtectionEngine.evaluateWebsite("https://www.google.com/search?q=games", rules, defaultSettings)
        assertFalse(classroom.isBlocked)
        assertTrue(search.isBlocked)
    }

    @Test
    fun `more specific subdomain block overrides broader domain allow`() {
        val rules = listOf(
            WebsiteRuleEntity(pattern = "youtube.com", isAllowed = true, includeSubdomains = true),
            WebsiteRuleEntity(pattern = "gaming.youtube.com", isAllowed = false, includeSubdomains = true)
        )
        val gaming = FocusProtectionEngine.evaluateWebsite("https://gaming.youtube.com", rules, defaultSettings)
        val main = FocusProtectionEngine.evaluateWebsite("https://www.youtube.com", rules, defaultSettings)
        assertTrue(gaming.isBlocked)
        assertFalse(main.isBlocked)
    }

    @Test
    fun `conflict detector explains winning rule`() {
        val rules = listOf(
            WebsiteRuleEntity(pattern = "youtube.com", isAllowed = false),
            WebsiteRuleEntity(pattern = "music.youtube.com", isAllowed = true)
        )
        val conflicts = FocusProtectionEngine.detectWebsiteConflicts(rules)
        assertEquals(1, conflicts.size)
        assertTrue(conflicts.first().winner.contains("ALLOW"))
    }

    @Test
    fun `selective youtube blocks channel and video but allows math lecture`() {
        val channels = listOf(
            YouTubeChannelRuleEntity(channelIdentifier = "@gamingcentral", displayName = "Gaming Central")
        )
        val videos = listOf(
            YouTubeVideoRuleEntity(videoId = "dQw4w9WgXcQ", videoUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ", title = "Distraction")
        )
        val keywords = listOf(
            KeywordRuleEntity(keyword = "Gaming", isAllowedException = false),
            KeywordRuleEntity(keyword = "Reaction", isAllowedException = false),
            KeywordRuleEntity(keyword = "Mathematics", isAllowedException = true),
            KeywordRuleEntity(keyword = "Physics", isAllowedException = true)
        )

        val blockedByVideo = FocusProtectionEngine.evaluateYouTubeContent(
            url = "https://youtu.be/dQw4w9WgXcQ",
            videoTitle = "Mathematics intro",
            channelNameOrId = "Edu",
            channelRules = channels,
            videoRules = videos,
            keywordRules = keywords,
            websiteRules = emptyList(),
            settings = defaultSettings
        )
        assertTrue(blockedByVideo.isBlocked)

        val blockedByChannel = FocusProtectionEngine.evaluateYouTubeContent(
            url = "https://www.youtube.com/watch?v=abc12345678",
            videoTitle = "Calculus tips",
            channelNameOrId = "@GamingCentral",
            channelRules = channels,
            videoRules = videos,
            keywordRules = keywords,
            websiteRules = emptyList(),
            settings = defaultSettings
        )
        assertTrue(blockedByChannel.isBlocked)

        val blockedByKeyword = FocusProtectionEngine.evaluateYouTubeContent(
            url = "https://www.youtube.com/watch?v=xyz12345678",
            videoTitle = "Best Reaction Compilation",
            channelNameOrId = "ClipShow",
            channelRules = channels,
            videoRules = videos,
            keywordRules = keywords,
            websiteRules = emptyList(),
            settings = defaultSettings
        )
        assertTrue(blockedByKeyword.isBlocked)

        val allowedLecture = FocusProtectionEngine.evaluateYouTubeContent(
            url = "https://www.youtube.com/watch?v=edu12345678",
            videoTitle = "Linear Algebra Mathematics Lecture 1",
            channelNameOrId = "MIT OpenCourseWare",
            channelRules = channels,
            videoRules = videos,
            keywordRules = keywords,
            websiteRules = emptyList(),
            settings = defaultSettings
        )
        assertFalse(allowedLecture.isBlocked)
    }

    @Test
    fun `protection enforcement respects strict, normal, and pause policies`() {
        val strictSettings = FocusSettings(
            protectionMode = ProtectionMode.STRICT,
            pausePolicy = PauseProtectionPolicy.PAUSE_TEMPORARILY
        )
        assertTrue(FocusProtectionEngine.isProtectionEnforced(TimerStatus.PAUSED, SessionType.FOCUS, strictSettings, manualProtectionPaused = true))
        assertFalse(FocusProtectionEngine.canUserDisableRulesOrPauseProtection(TimerStatus.RUNNING, SessionType.FOCUS, strictSettings))

        val normalPause = FocusSettings(
            protectionMode = ProtectionMode.NORMAL,
            pausePolicy = PauseProtectionPolicy.PAUSE_TEMPORARILY
        )
        assertFalse(FocusProtectionEngine.isProtectionEnforced(TimerStatus.PAUSED, SessionType.FOCUS, normalPause))
        assertTrue(FocusProtectionEngine.isProtectionEnforced(TimerStatus.RUNNING, SessionType.FOCUS, normalPause))
        assertFalse(FocusProtectionEngine.isProtectionEnforced(TimerStatus.RUNNING, SessionType.SHORT_BREAK, normalPause))
    }

    @Test
    fun `statistics calculator computes today, weekly, monthly, longest, and streak`() {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        val nowMs = cal.timeInMillis
        val todayKey = fmt.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterdayKey = fmt.format(cal.time)
        val yesterdayMs = cal.timeInMillis

        val sessions = listOf(
            FocusSessionEntity(
                sessionType = SessionType.FOCUS.name,
                plannedMinutes = 25,
                actualSeconds = 1500,
                startedAtEpochMs = nowMs - 1500_000L,
                endedAtEpochMs = nowMs,
                dateKey = todayKey,
                completed = true,
                protectionMode = ProtectionMode.NORMAL.name
            ),
            FocusSessionEntity(
                sessionType = SessionType.FOCUS.name,
                plannedMinutes = 50,
                actualSeconds = 3000,
                startedAtEpochMs = yesterdayMs - 3000_000L,
                endedAtEpochMs = yesterdayMs,
                dateKey = yesterdayKey,
                completed = true,
                protectionMode = ProtectionMode.STRICT.name
            )
        )

        val stats = StatisticsCalculator.calculate(sessions, nowMs)
        assertEquals(1500, stats.todayFocusSeconds)
        assertEquals(1, stats.todayCompletedSessions)
        assertEquals(4500, stats.weeklyFocusSeconds)
        assertEquals(4500, stats.monthlyFocusSeconds)
        assertEquals(2, stats.totalCompletedSessions)
        assertEquals(3000, stats.longestSessionSeconds)
        assertEquals(2, stats.dailyStreak)
    }

    @Test
    fun `blocks chrome websites and youtube distraction videos simultaneously while allowing math`() {
        val websites = listOf(WebsiteRuleEntity(pattern = "instagram.com", isAllowed = false))
        val channels = listOf(YouTubeChannelRuleEntity(channelIdentifier = "@gamingcentral", displayName = "@GamingCentral"))
        val keywords = listOf(
            KeywordRuleEntity(keyword = "Gaming", isAllowedException = false),
            KeywordRuleEntity(keyword = "Mathematics", isAllowedException = true)
        )

        val instaCheck = FocusProtectionEngine.evaluateAnyUrl(
            url = "instagram.com/reels/",
            websiteRules = websites,
            channelRules = channels,
            videoRules = emptyList(),
            keywordRules = keywords,
            settings = defaultSettings
        )
        assertTrue(instaCheck.isBlocked)

        val ytChannelNoAt = FocusProtectionEngine.evaluateAnyUrl(
            url = "https://m.youtube.com/watch?v=abc12345678",
            pageTitle = "New Stream Highlight",
            channelNameOrId = "GamingCentral",
            websiteRules = websites,
            channelRules = channels,
            videoRules = emptyList(),
            keywordRules = keywords,
            settings = defaultSettings
        )
        assertTrue(ytChannelNoAt.isBlocked)

        val ytSearchDistraction = FocusProtectionEngine.evaluateAnyUrl(
            url = "https://www.youtube.com/results?search_query=best+gaming+clips",
            websiteRules = websites,
            channelRules = channels,
            videoRules = emptyList(),
            keywordRules = keywords,
            settings = defaultSettings
        )
        assertTrue(ytSearchDistraction.isBlocked)

        val ytMathLecture = FocusProtectionEngine.evaluateAnyUrl(
            url = "https://www.youtube.com/results?search_query=mathematics+lecture",
            websiteRules = websites,
            channelRules = channels,
            videoRules = emptyList(),
            keywordRules = keywords,
            settings = defaultSettings
        )
        assertFalse(ytMathLecture.isBlocked)
    }

    @Test
    fun `adult shield blocks adult domains, TLDs, and explicit searches without false positives`() {
        val allowedSites = listOf(
            WebsiteRuleEntity(pattern = "wikipedia.org", isAllowed = true),
            WebsiteRuleEntity(pattern = "khanacademy.org", isAllowed = true)
        )

        assertTrue(
            FocusProtectionEngine.evaluateWebsite(
                url = "https://www.pornhub.com/video/123",
                rules = allowedSites,
                settings = defaultSettings
            ).isBlocked
        )
        assertTrue(
            FocusProtectionEngine.evaluateWebsite(
                url = "https://randomsite.xxx",
                rules = allowedSites,
                settings = defaultSettings
            ).isBlocked
        )
        assertTrue(
            FocusProtectionEngine.evaluateWebsite(
                url = "https://www.google.com/search?q=free+adult+videos",
                rules = allowedSites,
                settings = defaultSettings
            ).isBlocked
        )
        assertTrue(
            FocusProtectionEngine.evaluateWebsite(
                url = "https://mirror-stream.example.com",
                rules = allowedSites,
                settings = defaultSettings,
                pageTitle = "Watch Free Porn Videos Online"
            ).isBlocked
        )

        // Zero false positives on universities, Wikipedia, and educational biology queries
        assertFalse(
            FocusProtectionEngine.evaluateWebsite(
                url = "https://www.essex.ac.uk/courses",
                rules = allowedSites,
                settings = defaultSettings
            ).isBlocked
        )
        assertFalse(
            FocusProtectionEngine.evaluateWebsite(
                url = "https://en.wikipedia.org/wiki/Biological_sex",
                rules = allowedSites,
                settings = defaultSettings
            ).isBlocked
        )
        assertFalse(
            FocusProtectionEngine.evaluateWebsite(
                url = "https://www.google.com/search?q=biology+sex+chromosomes",
                rules = allowedSites,
                settings = defaultSettings
            ).isBlocked
        )
    }

    @Test
    fun `website keyword filter uses word boundaries to avoid false positives`() {
        val keywords = listOf(
            KeywordRuleEntity(keyword = "Meme", isAllowedException = false),
            KeywordRuleEntity(keyword = "Gaming", isAllowedException = false),
            KeywordRuleEntity(keyword = "Programming", isAllowedException = true)
        )

        assertTrue(
            FocusProtectionEngine.evaluateWebsite(
                url = "https://www.google.com/search?q=funny+memes",
                rules = emptyList(),
                settings = defaultSettings,
                keywordRules = keywords
            ).isBlocked
        )

        // "remember" contains "meme" as a substring — must NOT be blocked
        assertFalse(
            FocusProtectionEngine.evaluateWebsite(
                url = "https://stackoverflow.com/questions/remember-session",
                rules = emptyList(),
                settings = defaultSettings,
                pageTitle = "How to remember login state",
                keywordRules = keywords
            ).isBlocked
        )

        // Educational keyword exemption still overrides blocked keywords
        assertFalse(
            FocusProtectionEngine.evaluateWebsite(
                url = "https://example.org/programming-gaming-engine",
                rules = emptyList(),
                settings = defaultSettings,
                keywordRules = keywords
            ).isBlocked
        )
    }
}
