package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.KeywordRuleEntity
import com.example.data.local.YouTubeChannelRuleEntity
import com.example.data.local.YouTubeVideoRuleEntity
import com.example.ui.theme.CrimsonBlock
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SoftGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YouTubeBlockerSection(
    channelRules: List<YouTubeChannelRuleEntity>,
    videoRules: List<YouTubeVideoRuleEntity>,
    keywordRules: List<KeywordRuleEntity>,
    canModifyBlockRules: Boolean,
    onAddChannel: (input: String, displayName: String) -> Unit,
    onToggleChannel: (YouTubeChannelRuleEntity) -> Unit,
    onDeleteChannel: (YouTubeChannelRuleEntity) -> Unit,
    onAddVideos: (multilineUrls: String, customTitle: String) -> Unit,
    onDeleteVideo: (YouTubeVideoRuleEntity) -> Unit,
    onAddKeyword: (keyword: String, isEducationalExemption: Boolean) -> Unit,
    onToggleKeyword: (KeywordRuleEntity) -> Unit,
    onDeleteKeyword: (KeywordRuleEntity) -> Unit
) {
    var channelInput by remember { mutableStateOf("") }
    var channelNameInput by remember { mutableStateOf("") }
    var videoUrlsInput by remember { mutableStateOf("") }
    var videoTitleInput by remember { mutableStateOf("") }
    var keywordInput by remember { mutableStateOf("") }
    var keywordIsEducational by remember { mutableStateOf(false) }

    val blockedKeywords = keywordRules.filter { !it.isAllowedException }
    val educationalKeywords = keywordRules.filter { it.isAllowedException }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Honest Technical Scope Banner
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = ElectricBlue,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Selective YouTube Filtering",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "YouTube stays accessible for lectures and tutorials. Filtering is enforced inside the Focus Guard Study Browser and synced to the Focus Guard Chrome Extension. Standard Android apps cannot inspect videos inside the official YouTube app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // A. Block Selected Channels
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
                    text = "Blocked YouTube Channels (${channelRules.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = channelInput,
                    onValueChange = { channelInput = it },
                    label = { Text("Channel URL, @handle, or Channel ID") },
                    placeholder = { Text("e.g. https://youtube.com/@handle or UC...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("youtube_channel_input")
                )

                OutlinedTextField(
                    value = channelNameInput,
                    onValueChange = { channelNameInput = it },
                    label = { Text("Display name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Quick-select common channel category handles
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("@GamingCentral", "@DailyMemes", "@ReactionHub").forEach { suggestion ->
                        AssistChip(
                            onClick = {
                                channelInput = suggestion
                                channelNameInput = suggestion.removePrefix("@")
                            },
                            label = { Text("Add $suggestion") }
                        )
                    }
                }

                Button(
                    onClick = {
                        onAddChannel(channelInput, channelNameInput)
                        if (channelInput.isNotBlank()) {
                            channelInput = ""
                            channelNameInput = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_youtube_channel_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Block Channel")
                }

                if (channelRules.isEmpty()) {
                    Text(
                        text = "No channels blocked yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    channelRules.forEach { ch ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = ch.channelIdentifier,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = ch.isEnabled,
                                    onCheckedChange = { onToggleChannel(ch) },
                                    enabled = canModifyBlockRules || !ch.isEnabled
                                )
                                IconButton(
                                    onClick = { onDeleteChannel(ch) },
                                    enabled = canModifyBlockRules
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Remove ${ch.displayName}",
                                        tint = if (canModifyBlockRules) CrimsonBlock else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // B. Block Selected Videos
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
                    text = "Blocked YouTube Videos (${videoRules.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = videoUrlsInput,
                    onValueChange = { videoUrlsInput = it },
                    label = { Text("Paste 1 or more video URLs (one per line)") },
                    placeholder = { Text("https://www.youtube.com/watch?v=...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("youtube_video_input")
                )

                OutlinedTextField(
                    value = videoTitleInput,
                    onValueChange = { videoTitleInput = it },
                    label = { Text("Label / Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        onAddVideos(videoUrlsInput, videoTitleInput)
                        if (videoUrlsInput.isNotBlank()) {
                            videoUrlsInput = ""
                            videoTitleInput = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_youtube_video_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.PlayCircleOutline, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Block Video URL(s)")
                }

                if (videoRules.isEmpty()) {
                    Text(
                        text = "No individual videos blocked yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    videoRules.forEach { video ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = video.title.ifBlank { video.videoId },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = video.videoUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteVideo(video) },
                                    enabled = canModifyBlockRules
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Remove video ${video.videoId}",
                                        tint = if (canModifyBlockRules) CrimsonBlock else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // C & D. Smart Keyword Filtering + Educational Exemptions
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
                    text = "Smart Video Keywords & Educational Allowlist",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !keywordIsEducational,
                        onClick = { keywordIsEducational = false },
                        label = { Text("Block Keyword") }
                    )
                    FilterChip(
                        selected = keywordIsEducational,
                        onClick = { keywordIsEducational = true },
                        label = { Text("Educational Allow") },
                        leadingIcon = {
                            Icon(Icons.Filled.School, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = keywordInput,
                        onValueChange = { keywordInput = it },
                        label = { Text("Keyword (e.g. Gaming or Physics)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("keyword_input")
                    )
                    Button(
                        onClick = {
                            onAddKeyword(keywordInput, keywordIsEducational)
                            if (keywordInput.isNotBlank()) keywordInput = ""
                        },
                        modifier = Modifier.testTag("add_keyword_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Add")
                    }
                }

                Text(
                    text = "Blocked Distraction Keywords (${blockedKeywords.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = CrimsonBlock
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    blockedKeywords.forEach { kw ->
                        InputChip(
                            selected = kw.isEnabled,
                            onClick = { onToggleKeyword(kw) },
                            label = { Text(kw.keyword) },
                            trailingIcon = {
                                if (canModifyBlockRules) {
                                    IconButton(
                                        onClick = { onDeleteKeyword(kw) },
                                        modifier = Modifier.size(18.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete ${kw.keyword}",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        )
                    }
                }

                Text(
                    text = "Educational Content Exemptions (${educationalKeywords.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = SoftGreen
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    educationalKeywords.forEach { kw ->
                        InputChip(
                            selected = kw.isEnabled,
                            onClick = { onToggleKeyword(kw) },
                            label = { Text(kw.keyword) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { onDeleteKeyword(kw) },
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Delete ${kw.keyword}",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
