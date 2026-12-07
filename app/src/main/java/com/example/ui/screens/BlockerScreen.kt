package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.KeywordRuleEntity
import com.example.data.local.WebsiteRuleEntity
import com.example.data.local.YouTubeChannelRuleEntity
import com.example.data.local.YouTubeVideoRuleEntity
import com.example.data.model.FocusSettings
import com.example.data.model.RuleConflict
import com.example.data.model.RuleEvaluationResult
import com.example.ui.theme.AmberWarning

@Composable
fun BlockerScreen(
    settings: FocusSettings,
    isProtectionActive: Boolean,
    canModifyBlockRules: Boolean,
    websiteRules: List<WebsiteRuleEntity>,
    channelRules: List<YouTubeChannelRuleEntity>,
    videoRules: List<YouTubeVideoRuleEntity>,
    keywordRules: List<KeywordRuleEntity>,
    conflicts: List<RuleConflict>,
    onToggleBlockAdultSites: (Boolean) -> Unit,
    onToggleBlockKeywordsOnWebsites: (Boolean) -> Unit,
    onAddWebsitePack: (String, List<Pair<String, String>>) -> Unit,
    onAddWebsiteRule: (String, Boolean, Boolean, String) -> Unit,
    onUpdateWebsiteRule: (WebsiteRuleEntity) -> Unit,
    onDeleteWebsiteRule: (WebsiteRuleEntity) -> Unit,
    onAddChannel: (String, String) -> Unit,
    onToggleChannel: (YouTubeChannelRuleEntity) -> Unit,
    onDeleteChannel: (YouTubeChannelRuleEntity) -> Unit,
    onAddVideos: (String, String) -> Unit,
    onDeleteVideo: (YouTubeVideoRuleEntity) -> Unit,
    onAddKeyword: (String, Boolean) -> Unit,
    onToggleKeyword: (KeywordRuleEntity) -> Unit,
    onDeleteKeyword: (KeywordRuleEntity) -> Unit,
    buildSyncJson: () -> String,
    onRegenerateToken: () -> Unit,
    onEvaluateTarget: (String, String, String) -> RuleEvaluationResult,
    onPreviewBlockingScreen: (String, RuleEvaluationResult) -> Unit,
    onOpenStudyBrowser: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Websites", "YouTube", "Sync & Test")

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Distraction Blocker",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )

            if (!canModifyBlockRules) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Strict Mode is active: you can add new blocks, but disabling or removing active block rules is locked until this focus session ends.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { index, title ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                        modifier = Modifier.testTag("blocker_tab_${index}")
                    ) {
                        Text(title, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            when (selectedTab) {
                0 -> WebsiteBlockerSection(
                    rules = websiteRules,
                    conflicts = conflicts,
                    canModifyBlockRules = canModifyBlockRules,
                    blockAdultSites = settings.blockAdultSites,
                    blockKeywordsOnWebsites = settings.blockKeywordsOnWebsites,
                    onToggleBlockAdultSites = onToggleBlockAdultSites,
                    onToggleBlockKeywordsOnWebsites = onToggleBlockKeywordsOnWebsites,
                    onAddWebsitePack = onAddWebsitePack,
                    onAddRule = onAddWebsiteRule,
                    onUpdateRule = onUpdateWebsiteRule,
                    onDeleteRule = onDeleteWebsiteRule
                )
                1 -> YouTubeBlockerSection(
                    channelRules = channelRules,
                    videoRules = videoRules,
                    keywordRules = keywordRules,
                    canModifyBlockRules = canModifyBlockRules,
                    onAddChannel = onAddChannel,
                    onToggleChannel = onToggleChannel,
                    onDeleteChannel = onDeleteChannel,
                    onAddVideos = onAddVideos,
                    onDeleteVideo = onDeleteVideo,
                    onAddKeyword = onAddKeyword,
                    onToggleKeyword = onToggleKeyword,
                    onDeleteKeyword = onDeleteKeyword
                )
                else -> SyncAndTestSection(
                    settings = settings,
                    isProtectionActive = isProtectionActive,
                    buildSyncJson = buildSyncJson,
                    onRegenerateToken = onRegenerateToken,
                    onEvaluateTarget = onEvaluateTarget,
                    onPreviewBlockingScreen = onPreviewBlockingScreen,
                    onOpenStudyBrowser = onOpenStudyBrowser
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
