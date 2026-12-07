package com.example.domain

import com.example.data.local.KeywordRuleEntity
import com.example.data.local.WebsiteRuleEntity
import com.example.data.local.YouTubeChannelRuleEntity
import com.example.data.local.YouTubeVideoRuleEntity
import com.example.data.model.FocusSettings
import com.example.data.model.PauseProtectionPolicy
import com.example.data.model.ProtectionMode
import com.example.data.model.RuleConflict
import com.example.data.model.RuleEvaluationResult
import com.example.data.model.SessionType
import com.example.data.model.TimerStatus
import java.net.URI

object FocusProtectionEngine {

    fun isProtectionEnforced(
        timerStatus: TimerStatus,
        sessionType: SessionType,
        settings: FocusSettings,
        manualProtectionPaused: Boolean = false
    ): Boolean {
        if (sessionType != SessionType.FOCUS) return false
        return when (timerStatus) {
            TimerStatus.RUNNING -> {
                if (settings.protectionMode == ProtectionMode.STRICT) true
                else !manualProtectionPaused
            }
            TimerStatus.PAUSED -> {
                if (settings.protectionMode == ProtectionMode.STRICT) true
                else if (manualProtectionPaused) false
                else settings.pausePolicy == PauseProtectionPolicy.KEEP_ACTIVE
            }
            TimerStatus.IDLE, TimerStatus.COMPLETED -> false
        }
    }

    fun canUserDisableRulesOrPauseProtection(
        timerStatus: TimerStatus,
        sessionType: SessionType,
        settings: FocusSettings
    ): Boolean {
        if (sessionType != SessionType.FOCUS) return true
        if (timerStatus != TimerStatus.RUNNING && timerStatus != TimerStatus.PAUSED) return true
        return settings.protectionMode != ProtectionMode.STRICT
    }

    fun normalizeWebsitePattern(rawInput: String): String {
        val trimmed = rawInput.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return try {
            val uri = URI(withScheme)
            val host = (uri.host ?: trimmed.substringBefore("/"))
                .removePrefix("www.")
                .trim('.')
            val path = uri.rawPath?.trimEnd('/') ?: ""
            if (path.isNotEmpty() && path != "/") "$host$path" else host
        } catch (_: Exception) {
            trimmed
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .trimEnd('/')
        }
    }

    fun extractHostAndPath(rawUrl: String): Pair<String, String> {
        val trimmed = rawUrl.trim().lowercase()
        if (trimmed.isEmpty()) return "" to ""
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return try {
            val uri = URI(withScheme)
            val host = (uri.host ?: "").removePrefix("www.").trim('.')
            val path = uri.rawPath?.trimEnd('/') ?: ""
            host to path
        } catch (_: Exception) {
            val clean = trimmed.removePrefix("https://").removePrefix("http://").removePrefix("www.")
            val host = clean.substringBefore("/").substringBefore("?")
            val path = if (clean.contains("/")) "/" + clean.substringAfter("/").substringBefore("?") else ""
            host to path.trimEnd('/')
        }
    }

    fun extractYouTubeVideoId(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.matches(Regex("^[A-Za-z0-9_-]{11}$"))) return trimmed
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return try {
            val uri = URI(withScheme)
            val host = (uri.host ?: "").lowercase().removePrefix("www.").removePrefix("m.")
            if (host == "youtu.be") {
                uri.path?.trim('/')?.substringBefore("/")?.takeIf { it.matches(Regex("^[A-Za-z0-9_-]{11}$")) }
            } else if (host.endsWith("youtube.com") || host.endsWith("youtube-nocookie.com")) {
                val query = uri.rawQuery.orEmpty()
                val vParam = query.split("&")
                    .firstOrNull { it.startsWith("v=") }
                    ?.substringAfter("v=")
                    ?.takeIf { it.matches(Regex("^[A-Za-z0-9_-]{11}$")) }
                if (vParam != null) return vParam
                val segments = uri.path?.trim('/')?.split("/") ?: emptyList()
                if (segments.size >= 2 && segments[0] in listOf("shorts", "embed", "live", "v")) {
                    segments[1].takeIf { it.matches(Regex("^[A-Za-z0-9_-]{11}$")) }
                } else null
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun extractYouTubeChannelIdentifier(rawInput: String): Pair<String, String> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return "" to ""
        if (!trimmed.contains("/") && !trimmed.contains(".")) {
            val id = trimmed.lowercase()
            return id to trimmed
        }
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return try {
            val uri = URI(withScheme)
            val segments = uri.path?.trim('/')?.split("/")?.filter { it.isNotBlank() } ?: emptyList()
            when {
                segments.isNotEmpty() && segments[0].startsWith("@") -> {
                    val handle = segments[0].lowercase()
                    handle to segments[0]
                }
                segments.size >= 2 && segments[0].lowercase() in listOf("channel", "c", "user") -> {
                    val id = segments[1].lowercase()
                    id to segments[1]
                }
                segments.isNotEmpty() -> {
                    val first = segments[0].lowercase()
                    first to segments[0]
                }
                else -> trimmed.lowercase() to trimmed
            }
        } catch (_: Exception) {
            trimmed.lowercase() to trimmed
        }
    }

    fun isYouTubeUrl(url: String): Boolean {
        val (host, _) = extractHostAndPath(url)
        return host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be"
    }

    /**
     * Evaluates a website URL against Allowed and Blocked rules using Priority Rules:
     * 1. Explicit allow rules take priority over general block rules at equal specificity.
     * 2. More specific domain/subdomain/path rules override broader rules.
     */
    fun evaluateWebsite(
        url: String,
        rules: List<WebsiteRuleEntity>,
        settings: FocusSettings,
        pageTitle: String = "",
        keywordRules: List<KeywordRuleEntity> = emptyList()
    ): RuleEvaluationResult {
        if (settings.protectionMode == ProtectionMode.CUSTOM && !settings.customBlockWebsites) {
            return RuleEvaluationResult(
                isBlocked = false,
                reason = "Website blocking disabled in Custom Mode",
                category = "Website"
            )
        }

        val (host, path) = extractHostAndPath(url)
        if (host.isEmpty()) {
            return RuleEvaluationResult(isBlocked = false, reason = "Invalid or empty host", category = "Website")
        }

        val enabledRules = rules.filter { it.isEnabled }
        val matches = enabledRules.mapNotNull { rule ->
            val score = matchSpecificityScore(host, path, rule)
            if (score > 0) rule to score else null
        }

        if (matches.isNotEmpty()) {
            // Highest specificity first; on tie, explicit ALLOW (isAllowed = true) wins!
            val winningRule = matches.maxWithOrNull { (r1, s1), (r2, s2) ->
                when {
                    s1 != s2 -> s1.compareTo(s2)
                    r1.isAllowed != r2.isAllowed -> if (r1.isAllowed) 1 else -1
                    else -> 0
                }
            }!!.first

            return if (winningRule.isAllowed) {
                RuleEvaluationResult(
                    isBlocked = false,
                    reason = "Explicitly allowed by rule: ${winningRule.pattern}",
                    matchedRule = winningRule.pattern,
                    category = "Allowed Site"
                )
            } else {
                RuleEvaluationResult(
                    isBlocked = true,
                    reason = "Blocked by website rule: ${winningRule.pattern}",
                    matchedRule = winningRule.pattern,
                    category = "Blocked Website"
                )
            }
        }

        val decodedUrl = safeUrlDecode(url)

        // Built-in Adult & NSFW Content Shield (runs unless site was explicitly allowed above)
        if (settings.blockAdultSites) {
            val adultMatch = detectAdultContent(host = host, decodedUrl = decodedUrl, pageTitle = pageTitle)
            if (adultMatch != null) {
                return RuleEvaluationResult(
                    isBlocked = true,
                    reason = adultMatch,
                    matchedRule = host,
                    category = "Adult / NSFW Shield"
                )
            }
        }

        // Apply Smart Blocked Keywords to websites & searches too (if enabled)
        val keywordsEnabled = settings.blockKeywordsOnWebsites &&
            !(settings.protectionMode == ProtectionMode.CUSTOM && !settings.customBlockKeywords)
        if (keywordsEnabled && keywordRules.isNotEmpty()) {
            val searchable = "$host $path $decodedUrl $pageTitle".lowercase()
            val educationalExemptions = keywordRules.filter { it.isEnabled && it.isAllowedException }
            val blockedKeywords = keywordRules.filter { it.isEnabled && !it.isAllowedException }

            val matchedEdu = educationalExemptions.firstOrNull { containsKeywordBoundary(searchable, it.keyword) }
            val matchedBlocked = blockedKeywords.firstOrNull { containsKeywordBoundary(searchable, it.keyword) }

            if (matchedBlocked != null && matchedEdu == null) {
                return RuleEvaluationResult(
                    isBlocked = true,
                    reason = "Blocked by distraction keyword: \"${matchedBlocked.keyword}\"",
                    matchedRule = matchedBlocked.keyword,
                    category = "Smart Keyword Filter"
                )
            }
        }

        return RuleEvaluationResult(
            isBlocked = false,
            reason = "No blocking rule matched ($host)",
            category = "Website"
        )
    }

    /**
     * Selective YouTube evaluation:
     * - Allows educational content unless explicitly blocked by channel/video ID.
     * - Blocks selected channels, selected videos, and non-educational keyword matches.
     */
    fun evaluateYouTubeContent(
        url: String,
        videoTitle: String = "",
        channelNameOrId: String = "",
        channelRules: List<YouTubeChannelRuleEntity>,
        videoRules: List<YouTubeVideoRuleEntity>,
        keywordRules: List<KeywordRuleEntity>,
        websiteRules: List<WebsiteRuleEntity>,
        settings: FocusSettings
    ): RuleEvaluationResult {
        // First check if a specific website rule or Adult Shield blocks/allows this exact URL
        val siteCheck = evaluateWebsite(
            url = url,
            rules = websiteRules,
            settings = settings,
            pageTitle = videoTitle,
            keywordRules = emptyList()
        )
        if (siteCheck.isBlocked) return siteCheck

        if (settings.protectionMode == ProtectionMode.CUSTOM && !settings.customBlockYouTube) {
            return RuleEvaluationResult(
                isBlocked = false,
                reason = "YouTube filtering disabled in Custom Mode",
                category = "YouTube"
            )
        }

        val videoId = extractYouTubeVideoId(url)
        if (videoId != null) {
            val matchedVideo = videoRules.firstOrNull {
                it.isEnabled && it.videoId.equals(videoId, ignoreCase = true)
            }
            if (matchedVideo != null) {
                return RuleEvaluationResult(
                    isBlocked = true,
                    reason = "Blocked YouTube video (${matchedVideo.title.ifBlank { matchedVideo.videoId }})",
                    matchedRule = matchedVideo.videoId,
                    category = "YouTube Video"
                )
            }
        }

        val urlChannelId = extractYouTubeChannelIdentifier(url).first
        val suppliedChannelNorm = extractYouTubeChannelIdentifier(channelNameOrId).first
        val channelTextLower = "$channelNameOrId $url".lowercase()

        val matchedChannel = channelRules.firstOrNull { rule ->
            if (!rule.isEnabled) return@firstOrNull false
            val ident = rule.channelIdentifier.lowercase().trim()
            val identBare = ident.removePrefix("@")
            val display = rule.displayName.lowercase().trim()
            val displayBare = display.removePrefix("@")
            val matchesIdent = ident.isNotBlank() && (
                ident == urlChannelId ||
                    ident == suppliedChannelNorm ||
                    identBare == urlChannelId.removePrefix("@") ||
                    identBare == suppliedChannelNorm.removePrefix("@") ||
                    channelTextLower.contains(ident) ||
                    (identBare.length >= 3 && channelTextLower.contains(identBare))
                )
            val matchesDisplay = display.isNotBlank() && (
                channelTextLower.contains(display) ||
                    (displayBare.length >= 3 && channelTextLower.contains(displayBare))
                )
            matchesIdent || matchesDisplay
        }
        if (matchedChannel != null) {
            return RuleEvaluationResult(
                isBlocked = true,
                reason = "Blocked YouTube channel: ${matchedChannel.displayName}",
                matchedRule = matchedChannel.displayName,
                category = "YouTube Channel"
            )
        }

        if (!(settings.protectionMode == ProtectionMode.CUSTOM && !settings.customBlockKeywords)) {
            val decodedUrl = safeUrlDecode(url)
            val searchable = "$videoTitle $decodedUrl $channelNameOrId".lowercase()
            val educationalExemptions = keywordRules.filter { it.isEnabled && it.isAllowedException }
            val blockedKeywords = keywordRules.filter { it.isEnabled && !it.isAllowedException }

            val matchedEdu = educationalExemptions.firstOrNull {
                containsKeywordBoundary(searchable, it.keyword)
            }
            val matchedBlocked = blockedKeywords.firstOrNull {
                containsKeywordBoundary(searchable, it.keyword)
            }

            if (matchedBlocked != null && matchedEdu == null) {
                return RuleEvaluationResult(
                    isBlocked = true,
                    reason = "Blocked by distraction keyword: \"${matchedBlocked.keyword}\"",
                    matchedRule = matchedBlocked.keyword,
                    category = "Smart Keyword Filter"
                )
            }

            if (matchedEdu != null) {
                return RuleEvaluationResult(
                    isBlocked = false,
                    reason = "Educational content allowed (\"${matchedEdu.keyword}\")",
                    matchedRule = matchedEdu.keyword,
                    category = "Educational YouTube"
                )
            }
        }

        return RuleEvaluationResult(
            isBlocked = false,
            reason = "YouTube content allowed (no distraction rules matched)",
            category = "YouTube"
        )
    }

    fun evaluateAnyUrl(
        url: String,
        pageTitle: String = "",
        channelNameOrId: String = "",
        websiteRules: List<WebsiteRuleEntity>,
        channelRules: List<YouTubeChannelRuleEntity>,
        videoRules: List<YouTubeVideoRuleEntity>,
        keywordRules: List<KeywordRuleEntity>,
        settings: FocusSettings
    ): RuleEvaluationResult {
        return if (isYouTubeUrl(url)) {
            evaluateYouTubeContent(
                url = url,
                videoTitle = pageTitle,
                channelNameOrId = channelNameOrId,
                channelRules = channelRules,
                videoRules = videoRules,
                keywordRules = keywordRules,
                websiteRules = websiteRules,
                settings = settings
            )
        } else {
            evaluateWebsite(
                url = url,
                rules = websiteRules,
                settings = settings,
                pageTitle = pageTitle,
                keywordRules = keywordRules
            )
        }
    }

    fun detectWebsiteConflicts(rules: List<WebsiteRuleEntity>): List<RuleConflict> {
        val enabled = rules.filter { it.isEnabled }
        val allowRules = enabled.filter { it.isAllowed }
        val blockRules = enabled.filter { !it.isAllowed }
        val conflicts = mutableListOf<RuleConflict>()

        for (allow in allowRules) {
            val (allowHost, allowPath) = extractHostAndPath(allow.pattern)
            for (block in blockRules) {
                val (blockHost, blockPath) = extractHostAndPath(block.pattern)
                val overlap = domainsOverlap(allowHost, allow.includeSubdomains, blockHost, block.includeSubdomains)
                if (overlap) {
                    val allowScore = matchSpecificityScore(allowHost, allowPath, allow)
                    val blockScore = matchSpecificityScore(blockHost, blockPath, block)
                    val (winner, explanation) = when {
                        allowHost == blockHost && allowPath == blockPath -> {
                            "ALLOW (${allow.pattern})" to
                                "Explicit allow rule overrides block rule on the exact same domain."
                        }
                        allowScore > blockScore || (allowHost.endsWith(".$blockHost")) -> {
                            "ALLOW (${allow.pattern})" to
                                "More specific allow rule (${allow.pattern}) overrides broader block rule (${block.pattern})."
                        }
                        blockScore > allowScore || (blockHost.endsWith(".$allowHost")) -> {
                            "BLOCK (${block.pattern})" to
                                "More specific block rule (${block.pattern}) overrides broader allow rule (${allow.pattern})."
                        }
                        else -> {
                            "ALLOW (${allow.pattern})" to
                                "Explicit allow rule takes priority over general block rule."
                        }
                    }
                    conflicts += RuleConflict(
                        allowRule = allow.pattern,
                        blockRule = block.pattern,
                        winner = winner,
                        explanation = explanation
                    )
                }
            }
        }
        return conflicts
    }

    private fun domainsOverlap(
        hostA: String,
        subA: Boolean,
        hostB: String,
        subB: Boolean
    ): Boolean {
        if (hostA == hostB) return true
        if (subB && hostA.endsWith(".$hostB")) return true
        if (subA && hostB.endsWith(".$hostA")) return true
        return false
    }

    private fun matchSpecificityScore(
        host: String,
        path: String,
        rule: WebsiteRuleEntity
    ): Int {
        val (ruleHost, rulePath) = extractHostAndPath(rule.pattern)
        if (ruleHost.isEmpty()) return 0

        val hostMatches = when {
            host == ruleHost -> true
            rule.includeSubdomains && host.endsWith(".$ruleHost") -> true
            else -> false
        }
        if (!hostMatches) return 0

        val pathMatches = when {
            rulePath.isEmpty() -> true
            path == rulePath || path.startsWith("$rulePath/") -> true
            else -> false
        }
        if (!pathMatches) return 0

        val labelWeight = ruleHost.split(".").size * 100
        val exactHostBonus = if (host == ruleHost) 50 else 0
        val pathWeight = if (rulePath.isNotEmpty()) 1000 + rulePath.length else 0
        return labelWeight + exactHostBonus + pathWeight
    }

    fun isSearchEngineHomepage(url: String): Boolean {
        val (host, path) = extractHostAndPath(url)
        val isSearchHost = host == "google.com" ||
            host.startsWith("google.") ||
            host == "bing.com" ||
            host == "duckduckgo.com" ||
            host == "search.yahoo.com" ||
            host == "search.brave.com"
        return isSearchHost && (path.isEmpty() || path == "/") && !url.contains("?")
    }

    private fun safeUrlDecode(raw: String): String {
        return runCatching {
            java.net.URLDecoder.decode(raw.replace("+", " "), "UTF-8")
        }.getOrDefault(raw)
    }

    private fun containsKeywordBoundary(haystackLower: String, rawKeyword: String): Boolean {
        val kw = rawKeyword.trim().lowercase()
        if (kw.isEmpty()) return false
        val pattern = Regex("(?<![a-z0-9])${Regex.escape(kw)}(?:s|es|ed|ing|er|ers|ger|gers)?(?![a-z0-9])")
        return pattern.containsMatchIn(haystackLower)
    }

    private fun detectAdultContent(host: String, decodedUrl: String, pageTitle: String): String? {
        if (ADULT_TLDS.any { tld -> host.endsWith(tld) }) {
            return "Blocked by Adult / NSFW Shield (adult domain extension on $host)"
        }

        val matchedDomain = ADULT_DOMAINS.firstOrNull { domain ->
            host == domain || host.endsWith(".$domain")
        }
        if (matchedDomain != null) {
            return "Blocked by Adult / NSFW Shield ($matchedDomain)"
        }

        val hostCompact = host.lowercase()
        val matchedExplicitHostStem = EXPLICIT_ADULT_STEMS.firstOrNull { stem ->
            hostCompact.contains(stem)
        }
        if (matchedExplicitHostStem != null) {
            return "Blocked by Adult / NSFW Shield ($host)"
        }

        val hostTokens = hostCompact.split(TOKEN_SPLIT_REGEX).filter { it.isNotBlank() }.toSet()
        if ("sex" in hostTokens || hostCompact.contains("freesex") || hostCompact.contains("livesex") ||
            hostCompact.contains("sexcam") || hostCompact.contains("sexchat") || hostCompact.contains("sexvideo")
        ) {
            return "Blocked by Adult / NSFW Shield ($host)"
        }

        val combinedText = "$decodedUrl $pageTitle".lowercase()
        val textTokens = combinedText.split(TOKEN_SPLIT_REGEX).filter { it.isNotBlank() }.toSet()

        val matchedStemInText = EXPLICIT_ADULT_STEMS.firstOrNull { stem ->
            textTokens.any { token -> token == stem || token.startsWith(stem) && stem.length >= 4 }
        }
        if (matchedStemInText != null) {
            return "Blocked by Adult / NSFW Shield (explicit content detected)"
        }

        if (EXPLICIT_ADULT_PHRASES.any { phrase -> combinedText.contains(phrase) }) {
            return "Blocked by Adult / NSFW Shield (adult content detected)"
        }

        val hasEducationalContext = textTokens.any { it in EDUCATIONAL_CONTEXT_TERMS }
        if (!hasEducationalContext && textTokens.any { it in CONTEXT_SENSITIVE_ADULT_TERMS }) {
            return "Blocked by Adult / NSFW Shield (explicit search or page)"
        }

        return null
    }

    private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9]+")

    private val ADULT_TLDS = listOf(".xxx", ".porn", ".sex", ".adult", ".sexy", ".webcam")

    private val ADULT_DOMAINS = setOf(
        "pornhub.com", "pornhubpremium.com", "xvideos.com", "xvideos2.com", "xnxx.com", "xnxx.health",
        "xhamster.com", "xhamster.desi", "xhamster1.desi", "xhamster2.desi", "redtube.com", "youporn.com",
        "tube8.com", "spankbang.com", "eporner.com", "hqporner.com", "beeg.com", "txxx.com", "vjav.com",
        "javhd.com", "missav.com", "missav.ws", "jable.tv", "supjav.com", "rule34.xxx", "nhentai.net",
        "hanime.tv", "hentaihaven.xxx", "e-hentai.org", "exhentai.org", "fakku.net", "onlyfans.com",
        "fansly.com", "chaturbate.com", "stripchat.com", "bongacams.com", "cam4.com", "myfreecams.com",
        "livejasmin.com", "brazzers.com", "bangbros.com", "realitykings.com", "naughtyamerica.com",
        "efukt.com", "motherless.com", "literotica.com", "sex.com", "porn.com", "tnaflix.com",
        "drtuber.com", "nuvid.com", "4tube.com", "thumbzilla.com", "ixxx.com", "fuq.com", "erome.com",
        "fapello.com", "coomer.su", "kemono.su", "fetlife.com", "ashleymadison.com",
        "adultfriendfinder.com", "fling.com", "omegle.com", "chatroulette.com", "camwhores.tv",
        "manyvids.com", "clips4sale.com", "imagefap.com", "porntrex.com", "yespornplease.sx",
        "daftsex.com", "faphouse.com", "hclips.com", "voyeurhit.com", "vporn.com", "3movs.com",
        "keezmovies.com", "extremetube.com", "mofos.com", "babes.com", "twistys.com",
        "digitalplayground.com", "teamskeet.com", "wicked.com", "evilangel.com", "vixen.com",
        "tushy.com", "blacked.com", "deeper.com", "slayed.com", "porn300.com", "xtube.com",
        "youjizz.com", "jizzbunker.com", "sunporno.com", "analdin.com", "empflix.com"
    )

    private val EXPLICIT_ADULT_STEMS = listOf(
        "porn", "hentai", "nsfw", "xxx", "xvideos", "xnxx", "xhamster", "redtube", "youporn",
        "onlyfans", "chaturbate", "stripchat", "camgirl", "milf", "bdsm", "erotica",
        "blowjob", "handjob", "gangbang", "creampie", "deepthroat", "jerkmate",
        "sexchat", "livesex", "sexcam", "sexvideo", "rule34", "doujinshi", "nhentai",
        "fapello", "spankbang", "eporner", "camwhores", "manyvids", "brazzers", "bangbros"
    )

    private val EXPLICIT_ADULT_PHRASES = listOf(
        "adult site", "adult sites", "adult website", "adult websites",
        "adult video", "adult videos", "adult content", "adult movie", "adult movies",
        "free sex", "watch sex", "live sex", "sex video", "sex videos",
        "18+ video", "18+ videos", "18+ site", "cam girls"
    )

    private val CONTEXT_SENSITIVE_ADULT_TERMS = setOf("sex", "nude", "nudes", "escort", "escorts")

    private val EDUCATIONAL_CONTEXT_TERMS = setOf(
        "biology", "anatomy", "medical", "medicine", "research", "university", "college",
        "school", "lecture", "wikipedia", "encyclopedia", "museum", "art", "sculpture",
        "painting", "health", "education", "educational", "academic", "law", "census", "gender"
    )
}
