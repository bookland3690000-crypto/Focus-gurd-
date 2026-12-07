package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import com.example.DistractionBlockedActivity
import com.example.FocusGuardApplication
import com.example.data.local.KeywordRuleEntity
import com.example.data.local.WebsiteRuleEntity
import com.example.data.local.YouTubeChannelRuleEntity
import com.example.data.local.YouTubeVideoRuleEntity
import com.example.data.model.FocusSettings
import com.example.data.model.RuleEvaluationResult
import com.example.domain.FocusProtectionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Opt-in, user-enabled Accessibility Service that inspects active supported browser URLs
 * and active YouTube video/channel metadata ONLY during an active Focus Guard session.
 * Never logs, persists, or transmits browsing history.
 */
class FocusAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var protectionActive: Boolean = false
    @Volatile private var settings: FocusSettings = FocusSettings()
    @Volatile private var websiteRules: List<WebsiteRuleEntity> = emptyList()
    @Volatile private var channelRules: List<YouTubeChannelRuleEntity> = emptyList()
    @Volatile private var videoRules: List<YouTubeVideoRuleEntity> = emptyList()
    @Volatile private var keywordRules: List<KeywordRuleEntity> = emptyList()

    private var lastCheckMs: Long = 0L
    private var lastBlockedKey: String = ""
    private var lastBlockedAtMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = application as? FocusGuardApplication ?: return
        scope.launch {
            app.timerController.isProtectionActive.collect { protectionActive = it }
        }
        scope.launch {
            app.repository.settings.collect { settings = it }
        }
        scope.launch {
            app.repository.websiteRules.collect { websiteRules = it }
        }
        scope.launch {
            app.repository.youtubeChannelRules.collect { channelRules = it }
        }
        scope.launch {
            app.repository.youtubeVideoRules.collect { videoRules = it }
        }
        scope.launch {
            app.repository.keywordRules.collect { keywordRules = it }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!protectionActive) return
        val pkg = event?.packageName?.toString() ?: return
        if (pkg == packageName) return

        val isSupportedBrowser = pkg in SUPPORTED_BROWSER_PACKAGES
        val isYouTubeApp = pkg == YOUTUBE_APP_PACKAGE
        if (!isSupportedBrowser && !isYouTubeApp) return

        val now = System.currentTimeMillis()
        if (now - lastCheckMs < 120L) return
        lastCheckMs = now

        val root = rootInActiveWindow ?: return
        try {
            if (isSupportedBrowser) {
                inspectBrowserWindow(root, pkg, now)
            } else if (isYouTubeApp) {
                inspectYouTubeAppWindow(root, now)
            }
        } finally {
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }

    private fun inspectBrowserWindow(root: AccessibilityNodeInfo, pkg: String, now: Long) {
        val urlText = extractBrowserUrl(root) ?: return
        if (isInternalBrowserUrl(urlText)) return

        val isYouTube = FocusProtectionEngine.isYouTubeUrl(urlText)
        if (!isYouTube) {
            val pageHeader = if (FocusProtectionEngine.isSearchEngineHomepage(urlText)) {
                ""
            } else {
                extractBrowserPageHeader(root)
            }
            val result = FocusProtectionEngine.evaluateWebsite(
                url = urlText,
                rules = websiteRules,
                settings = settings,
                pageTitle = pageHeader,
                keywordRules = keywordRules
            )
            if (result.isBlocked) {
                triggerBlockOverlay(target = urlText, sourcePkg = pkg, result = result, now = now)
            }
            return
        }

        // On YouTube in Chrome/browsers: allow the bare homepage so users can search for lectures.
        // Inspect when viewing a video, Short, channel page, gaming hub, or search results.
        val (_, path) = FocusProtectionEngine.extractHostAndPath(urlText)
        val isSpecificYouTubeDestination = path.startsWith("/watch") ||
            path.startsWith("/shorts") ||
            path.startsWith("/@") ||
            path.startsWith("/channel") ||
            path.startsWith("/c/") ||
            path.startsWith("/user/") ||
            path.startsWith("/results") ||
            path.startsWith("/gaming") ||
            path.startsWith("/feed/") ||
            urlText.contains("v=")

        if (!isSpecificYouTubeDestination) {
            // Still check explicit website rules (e.g., if user blocked gaming.youtube.com)
            val siteOnly = FocusProtectionEngine.evaluateWebsite(urlText, websiteRules, settings)
            if (siteOnly.isBlocked) {
                triggerBlockOverlay(target = urlText, sourcePkg = pkg, result = siteOnly, now = now)
            }
            return
        }

        // Extract only the primary watch heading / top title & channel, NOT unrelated recommended feed cards
        val primaryMeta = extractBrowserYouTubePrimaryMeta(root)
        val result = FocusProtectionEngine.evaluateYouTubeContent(
            url = urlText,
            videoTitle = primaryMeta,
            channelNameOrId = primaryMeta,
            channelRules = channelRules,
            videoRules = videoRules,
            keywordRules = keywordRules,
            websiteRules = websiteRules,
            settings = settings
        )

        if (result.isBlocked) {
            triggerBlockOverlay(target = urlText, sourcePkg = pkg, result = result, now = now)
        }
    }

    private fun inspectYouTubeAppWindow(root: AccessibilityNodeInfo, now: Long) {
        // 1. Direct view-ID lookup for video title, channel name, or submitted search query
        var titleText = findFirstTextByViewIds(root, YOUTUBE_APP_TITLE_IDS)
            ?: findTextByViewIdFragments(
                root,
                listOf("video_title", "watch_title", "player_video_title", "slim_video_information_title", "reel_main_title", "reel_player_title")
            ).orEmpty()
        var channelText = findFirstTextByViewIds(root, YOUTUBE_APP_CHANNEL_IDS)
            ?: findTextByViewIdFragments(root, listOf("channel_name", "owner_name", "reel_channel_name")).orEmpty()

        // 2. Check submitted YouTube app search bar when not actively typing
        val searchQuery = findUnfocusedTextByViewIds(root, YOUTUBE_APP_SEARCH_IDS).orEmpty()
        var effectiveUrl = "https://www.youtube.com/watch"
        if (searchQuery.isNotBlank()) {
            effectiveUrl = "https://www.youtube.com/results?search_query=${Uri.encode(searchQuery)}"
            if (titleText.isBlank()) titleText = searchQuery
        }

        // 3. Fallback for modern Litho YouTube watch/Shorts containers (never runs on Home feed)
        if (titleText.isBlank() && channelText.isBlank()) {
            val watchMeta = extractYouTubeAppWatchMeta(root)
            if (watchMeta.isNotBlank()) {
                titleText = watchMeta
                channelText = watchMeta
            }
        }

        if (titleText.isBlank() && channelText.isBlank()) return

        val result = FocusProtectionEngine.evaluateYouTubeContent(
            url = effectiveUrl,
            videoTitle = titleText,
            channelNameOrId = channelText,
            channelRules = channelRules,
            videoRules = videoRules,
            keywordRules = keywordRules,
            websiteRules = websiteRules,
            settings = settings
        )

        if (result.isBlocked) {
            triggerBlockOverlay(
                target = titleText.ifBlank { channelText },
                sourcePkg = YOUTUBE_APP_PACKAGE,
                result = result,
                now = now
            )
        }
    }

    private fun triggerBlockOverlay(
        target: String,
        sourcePkg: String,
        result: RuleEvaluationResult,
        now: Long
    ) {
        val key = "${result.category}:${result.matchedRule ?: target}"
        if (key == lastBlockedKey && now - lastBlockedAtMs < 1500L) return
        lastBlockedKey = key
        lastBlockedAtMs = now

        val intent = Intent(this, DistractionBlockedActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(DistractionBlockedActivity.EXTRA_TARGET, target)
            putExtra(DistractionBlockedActivity.EXTRA_REASON, result.reason)
            putExtra(DistractionBlockedActivity.EXTRA_CATEGORY, result.category)
            putExtra(DistractionBlockedActivity.EXTRA_SOURCE_PACKAGE, sourcePkg)
        }
        startActivity(intent)
    }

    private fun extractBrowserUrl(root: AccessibilityNodeInfo): String? {
        var foundKnownUrlBar = false
        for (id in URL_BAR_VIEW_IDS) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                foundKnownUrlBar = true
                for (node in nodes) {
                    // Never interrupt while the user is actively typing/editing the URL bar
                    if (node.isFocused) return null
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && node.isShowingHintText) {
                        continue
                    }
                    val text = node.text?.toString()?.trim().orEmpty()
                    if (text.isBlank() || isUrlBarPlaceholder(text)) continue
                    if (looksLikeDomainOrUrl(text)) {
                        return text
                    }
                    // Handle Chrome Query-in-Omnibox when a search results WebView is loaded
                    if (findWebViewNode(root) != null) {
                        return "https://www.google.com/search?q=${Uri.encode(text)}"
                    }
                }
            }
        }
        if (foundKnownUrlBar) return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 40) {
            val node = queue.removeFirst()
            visited++
            val viewId = node.viewIdResourceName.orEmpty().lowercase()
            if (viewId.contains("url") || viewId.contains("address") || viewId.contains("location")) {
                if (node.isFocused) return null
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && node.isShowingHintText) {
                    continue
                }
                val text = node.text?.toString()?.trim().orEmpty()
                if (text.isNotBlank() && !isUrlBarPlaceholder(text) && looksLikeDomainOrUrl(text)) {
                    return text
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun extractBrowserPageHeader(root: AccessibilityNodeInfo): String {
        val webViewNode = findWebViewNode(root) ?: return ""
        val collected = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(webViewNode)
        var visited = 0
        while (queue.isNotEmpty() && visited < 35 && collected.size < 5) {
            val node = queue.removeFirst()
            visited++
            val txt = node.text?.toString()?.trim().orEmpty()
            if (txt.length >= 3) {
                collected += txt
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return collected.joinToString(" ").take(280)
    }

    private fun extractBrowserYouTubePrimaryMeta(root: AccessibilityNodeInfo): String {
        val webViewNode = findWebViewNode(root) ?: root
        val collected = LinkedHashSet<String>()

        // WebView contentDescription frequently holds the exact HTML <title> ("<Video Title> - YouTube")
        val docDesc = webViewNode.contentDescription?.toString()?.trim().orEmpty()
        if (docDesc.length >= 3 && !isYouTubeUiChrome(docDesc)) {
            collected += docDesc.removeSuffix(" - YouTube").trim()
        }

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(webViewNode)
        var visited = 0
        while (queue.isNotEmpty() && visited < 220 && collected.size < 10) {
            val node = queue.removeFirst()
            visited++

            val rawTexts = listOfNotNull(
                node.text?.toString()?.trim(),
                node.contentDescription?.toString()?.trim()
            )
            var hitRecommendationsBoundary = false
            for (txt in rawTexts) {
                if (txt.equals("Up next", ignoreCase = true) ||
                    txt.equals("Related", ignoreCase = true) ||
                    txt.equals("Comments", ignoreCase = true)
                ) {
                    hitRecommendationsBoundary = true
                    break
                }
                if (txt.length >= 3 && !isYouTubeUiChrome(txt)) {
                    collected += txt
                    if (collected.size >= 10) break
                }
            }
            if (hitRecommendationsBoundary) break

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return collected.joinToString(" ").take(450)
    }

    private fun extractYouTubeAppWatchMeta(root: AccessibilityNodeInfo): String {
        for (containerId in YOUTUBE_APP_WATCH_CONTAINER_IDS) {
            val containers = root.findAccessibilityNodeInfosByViewId(containerId)
            if (containers.isNullOrEmpty()) continue
            val container = containers.first()
            val collected = LinkedHashSet<String>()
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(container)
            var visited = 0
            while (queue.isNotEmpty() && visited < 120 && collected.size < 6) {
                val node = queue.removeFirst()
                visited++
                val rawTexts = listOfNotNull(
                    node.text?.toString()?.trim(),
                    node.contentDescription?.toString()?.trim()
                )
                var hitBoundary = false
                for (txt in rawTexts) {
                    if (txt.equals("Up next", ignoreCase = true) ||
                        txt.equals("Comments", ignoreCase = true)
                    ) {
                        hitBoundary = true
                        break
                    }
                    if (txt.length >= 3 && !isYouTubeUiChrome(txt)) {
                        collected += txt
                        if (collected.size >= 6) break
                    }
                }
                if (hitBoundary) break
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            }
            if (collected.isNotEmpty()) {
                return collected.joinToString(" ").take(350)
            }
        }
        return ""
    }

    private fun isYouTubeUiChrome(text: String): Boolean {
        val lower = text.lowercase().trim()
        if (lower in YOUTUBE_CHROME_STRINGS) return true
        if (lower.startsWith("skip navigation") ||
            lower.startsWith("seek slider") ||
            lower.startsWith("go to ") && lower == "go to home"
        ) return true
        // Skip timestamps like "0:15", "1:23 / 10:45"
        if (TIMESTAMP_REGEX.matches(lower)) return true
        return false
    }

    private fun findWebViewNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 50) {
            val node = queue.removeFirst()
            visited++
            val cls = node.className?.toString().orEmpty()
            if (cls == "android.webkit.WebView") return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    /**
     * YouTube changes internal resource IDs between app releases. Search the active
     * accessibility tree for stable ID fragments as a fallback to the version-specific IDs.
     */
    private fun findTextByViewIdFragments(
        root: AccessibilityNodeInfo,
        fragments: List<String>
    ): String? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 450) {
            val node = queue.removeFirst()
            visited++
            val viewId = node.viewIdResourceName.orEmpty().lowercase()
            if (fragments.any { viewId.contains(it) }) {
                val value = node.text?.toString()?.trim()?.takeIf(String::isNotBlank)
                    ?: node.contentDescription?.toString()?.trim()?.takeIf(String::isNotBlank)
                if (value != null && !isYouTubeUiChrome(value)) return value
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findFirstTextByViewIds(root: AccessibilityNodeInfo, ids: List<String>): String? {
        for (id in ids) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                val text = nodes.firstNotNullOfOrNull { node ->
                    node.text?.toString()?.trim()?.takeIf(String::isNotBlank)
                        ?: node.contentDescription?.toString()?.trim()?.takeIf(String::isNotBlank)
                }
                if (text != null) return text
            }
        }
        return null
    }

    private fun findUnfocusedTextByViewIds(root: AccessibilityNodeInfo, ids: List<String>): String? {
        for (id in ids) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                val node = nodes.firstOrNull { !it.isFocused } ?: continue
                val text = node.text?.toString()?.trim()?.takeIf(String::isNotBlank)
                if (text != null && !text.equals("Search YouTube", ignoreCase = true)) return text
            }
        }
        return null
    }

    private fun isInternalBrowserUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("chrome://") ||
            lower.startsWith("chrome-native://") ||
            lower.startsWith("about:") ||
            lower.startsWith("edge://") ||
            lower.startsWith("brave://") ||
            lower == "newtab"
    }

    private fun isUrlBarPlaceholder(text: String): Boolean {
        val lower = text.lowercase()
        return lower == "new tab" ||
            lower.contains("search or type") ||
            lower.contains("type a web address") ||
            lower.contains("search google or type") ||
            lower.contains("search or enter") ||
            lower.contains("enter search or")
    }

    private fun looksLikeDomainOrUrl(text: String): Boolean {
        if (text.isBlank() || text.contains(" ")) return false
        val lower = text.lowercase()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            (lower.contains(".") && lower.length >= 4 && !lower.endsWith(".") && !lower.startsWith("."))
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    companion object {
        private const val YOUTUBE_APP_PACKAGE = "com.google.android.youtube"

        private val SUPPORTED_BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.chrome.canary",
            "com.sec.android.app.sbrowser",
            "org.mozilla.firefox",
            "org.mozilla.fenix",
            "org.mozilla.focus",
            "com.microsoft.emmx",
            "com.brave.browser",
            "com.opera.browser",
            "com.opera.mini.native",
            "com.opera.gx",
            "com.duckduckgo.mobile.android",
            "com.kiwibrowser.browser",
            "com.vivaldi.browser",
            "com.mi.globalbrowser",
            "com.android.browser",
            "com.heytap.browser",
            "com.coloros.browser",
            "com.huawei.browser"
        )

        private val URL_BAR_VIEW_IDS = listOf(
            "com.android.chrome:id/url_bar",
            "com.chrome.beta:id/url_bar",
            "com.chrome.dev:id/url_bar",
            "com.chrome.canary:id/url_bar",
            "com.kiwibrowser.browser:id/url_bar",
            "com.vivaldi.browser:id/url_bar",
            "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "org.mozilla.fenix:id/mozac_browser_toolbar_url_view",
            "org.mozilla.focus:id/display_url",
            "com.microsoft.emmx:id/url_bar",
            "com.brave.browser:id/url_bar",
            "com.opera.browser:id/url_field",
            "com.opera.mini.native:id/url_field",
            "com.duckduckgo.mobile.android:id/omnibarTextInput"
        )

        private val YOUTUBE_APP_TITLE_IDS = listOf(
            "com.google.android.youtube:id/video_title",
            "com.google.android.youtube:id/title",
            "com.google.android.youtube:id/watch_title",
            "com.google.android.youtube:id/player_video_title",
            "com.google.android.youtube:id/slim_video_information_title",
            "com.google.android.youtube:id/reel_main_title",
            "com.google.android.youtube:id/reel_player_title"
        )

        private val YOUTUBE_APP_CHANNEL_IDS = listOf(
            "com.google.android.youtube:id/channel_name",
            "com.google.android.youtube:id/owner_name",
            "com.google.android.youtube:id/reel_channel_name"
        )

        private val YOUTUBE_APP_SEARCH_IDS = listOf(
            "com.google.android.youtube:id/search_src_text",
            "com.google.android.youtube:id/search_edit_text"
        )

        private val YOUTUBE_APP_WATCH_CONTAINER_IDS = listOf(
            "com.google.android.youtube:id/watch_panel",
            "com.google.android.youtube:id/watch_list",
            "com.google.android.youtube:id/reel_watch_fragment_root",
            "com.google.android.youtube:id/reel_recycler"
        )

        private val TIMESTAMP_REGEX = Regex("^\\d{1,2}:\\d{2}(:\\d{2})?(?:\\s*/\\s*\\d{1,2}:\\d{2}(:\\d{2})?)?$")

        private val YOUTUBE_CHROME_STRINGS = setOf(
            "youtube", "search", "open app", "sign in", "video player", "play video",
            "pause video", "play", "pause", "mute", "unmute", "settings", "playback settings",
            "full screen", "enter full screen", "exit full screen", "captions", "subscribe",
            "subscribed", "like", "dislike", "share", "download", "save", "report", "clip",
            "more", "minimize", "close", "home", "shorts", "subscriptions", "you", "library"
        )

        fun isAccessibilityServiceEnabled(context: Context): Boolean {
            val expectedComponent = ComponentName(context, FocusAccessibilityService::class.java)

            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            if (am != null) {
                val running = am.getEnabledAccessibilityServiceList(
                    AccessibilityServiceInfo.FEEDBACK_ALL_MASK
                )
                if (running.any { info ->
                        val svcInfo = info.resolveInfo?.serviceInfo
                        svcInfo != null &&
                            svcInfo.packageName == expectedComponent.packageName &&
                            svcInfo.name == expectedComponent.className
                    }
                ) {
                    return true
                }
            }

            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val comp = ComponentName.unflattenFromString(splitter.next())
                if (comp == expectedComponent) return true
            }
            return false
        }

        fun openAccessibilitySettings(context: Context) {
            runCatching {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }

        fun openAppInfoSettings(context: Context) {
            runCatching {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }
}
