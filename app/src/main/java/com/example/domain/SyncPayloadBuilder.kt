package com.example.domain

import com.example.data.local.KeywordRuleEntity
import com.example.data.local.WebsiteRuleEntity
import com.example.data.local.YouTubeChannelRuleEntity
import com.example.data.local.YouTubeVideoRuleEntity
import com.example.data.model.FocusSettings
import com.example.data.model.TimerSnapshot
import org.json.JSONArray
import org.json.JSONObject

object SyncPayloadBuilder {

    fun buildSyncJson(
        snapshot: TimerSnapshot,
        settings: FocusSettings,
        protectionActive: Boolean,
        websiteRules: List<WebsiteRuleEntity>,
        channelRules: List<YouTubeChannelRuleEntity>,
        videoRules: List<YouTubeVideoRuleEntity>,
        keywordRules: List<KeywordRuleEntity>
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", 1)
        root.put("app", "Focus Guard")
        root.put("generatedAtEpochMs", System.currentTimeMillis())

        val timerObj = JSONObject().apply {
            put("sessionType", snapshot.sessionType.name)
            put("status", snapshot.status.name)
            put("remainingSeconds", snapshot.remainingSeconds)
            put("totalDurationSeconds", snapshot.totalDurationSeconds)
            put("targetEndEpochMs", snapshot.targetEndEpochMs)
            put("protectionActive", protectionActive)
            put("protectionMode", settings.protectionMode.name)
            put("customBlockWebsites", settings.customBlockWebsites)
            put("customBlockYouTube", settings.customBlockYouTube)
            put("customBlockKeywords", settings.customBlockKeywords)
            put("blockAdultSites", settings.blockAdultSites)
            put("blockKeywordsOnWebsites", settings.blockKeywordsOnWebsites)
        }
        root.put("timer", timerObj)

        val blockedSites = JSONArray()
        val allowedSites = JSONArray()
        websiteRules.filter { it.isEnabled }.forEach { rule ->
            val obj = JSONObject().apply {
                put("pattern", rule.pattern)
                put("includeSubdomains", rule.includeSubdomains)
                put("note", rule.note)
            }
            if (rule.isAllowed) allowedSites.put(obj) else blockedSites.put(obj)
        }
        root.put("blockedWebsites", blockedSites)
        root.put("allowedWebsites", allowedSites)

        val channelsArr = JSONArray()
        channelRules.filter { it.isEnabled }.forEach { ch ->
            channelsArr.put(
                JSONObject().apply {
                    put("identifier", ch.channelIdentifier)
                    put("displayName", ch.displayName)
                    put("sourceUrl", ch.sourceUrl)
                }
            )
        }
        root.put("blockedYouTubeChannels", channelsArr)

        val videosArr = JSONArray()
        videoRules.filter { it.isEnabled }.forEach { v ->
            videosArr.put(
                JSONObject().apply {
                    put("videoId", v.videoId)
                    put("videoUrl", v.videoUrl)
                    put("title", v.title)
                }
            )
        }
        root.put("blockedYouTubeVideos", videosArr)

        val blockedKwArr = JSONArray()
        val eduKwArr = JSONArray()
        keywordRules.filter { it.isEnabled }.forEach { kw ->
            if (kw.isAllowedException) eduKwArr.put(kw.keyword) else blockedKwArr.put(kw.keyword)
        }
        root.put("blockedKeywords", blockedKwArr)
        root.put("educationalKeywords", eduKwArr)

        return root.toString(2)
    }
}
