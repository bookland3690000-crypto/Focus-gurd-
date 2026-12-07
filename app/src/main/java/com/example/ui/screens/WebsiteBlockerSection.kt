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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.WebsiteRuleEntity
import com.example.data.model.RuleConflict
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonBlock
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SoftGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebsiteBlockerSection(
    rules: List<WebsiteRuleEntity>,
    conflicts: List<RuleConflict>,
    canModifyBlockRules: Boolean,
    blockAdultSites: Boolean,
    blockKeywordsOnWebsites: Boolean,
    onToggleBlockAdultSites: (Boolean) -> Unit,
    onToggleBlockKeywordsOnWebsites: (Boolean) -> Unit,
    onAddWebsitePack: (packLabel: String, entries: List<Pair<String, String>>) -> Unit,
    onAddRule: (pattern: String, isAllowed: Boolean, includeSubdomains: Boolean, note: String) -> Unit,
    onUpdateRule: (WebsiteRuleEntity) -> Unit,
    onDeleteRule: (WebsiteRuleEntity) -> Unit
) {
    var patternInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var isAllowedSelected by remember { mutableStateOf(false) }
    var includeSubdomains by remember { mutableStateOf(true) }
    var editingRule by remember { mutableStateOf<WebsiteRuleEntity?>(null) }

    val blockedRules = rules.filter { !it.isAllowed }
    val allowedRules = rules.filter { it.isAllowed }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Built-in Smart Shields & Quick Packs
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (blockAdultSites) SoftGreen.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outline
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = if (blockAdultSites) SoftGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Automatic Content Shields",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Adult & NSFW Content Shield",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Automatically blocks adult domains, .xxx/.porn/.adult TLDs, explicit searches, and NSFW pages.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = blockAdultSites,
                        onCheckedChange = onToggleBlockAdultSites,
                        enabled = canModifyBlockRules || !blockAdultSites,
                        modifier = Modifier.testTag("adult_shield_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Web Keyword & Safe Search Filter",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Filters your blocked keywords across websites and searches (educational exceptions stay allowed).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = blockKeywordsOnWebsites,
                        onCheckedChange = onToggleBlockKeywordsOnWebsites,
                        enabled = canModifyBlockRules || !blockKeywordsOnWebsites,
                        modifier = Modifier.testTag("web_keyword_shield_switch")
                    )
                }

                Text(
                    text = "Quick-Add Distraction Packs",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AssistChip(
                        onClick = {
                            onAddWebsitePack(
                                "Social Media",
                                listOf(
                                    "instagram.com" to "Social media",
                                    "facebook.com" to "Social media",
                                    "tiktok.com" to "Short video",
                                    "x.com" to "Social media",
                                    "twitter.com" to "Social media",
                                    "snapchat.com" to "Social media",
                                    "threads.net" to "Social media",
                                    "pinterest.com" to "Visual feed"
                                )
                            )
                        },
                        label = { Text("+ Social Media") }
                    )
                    AssistChip(
                        onClick = {
                            onAddWebsitePack(
                                "Streaming & Shorts",
                                listOf(
                                    "netflix.com" to "Video streaming",
                                    "twitch.tv" to "Live streams",
                                    "primevideo.com" to "Video streaming",
                                    "disneyplus.com" to "Video streaming",
                                    "hulu.com" to "Video streaming",
                                    "crunchyroll.com" to "Anime streaming"
                                )
                            )
                        },
                        label = { Text("+ Streaming") }
                    )
                    AssistChip(
                        onClick = {
                            onAddWebsitePack(
                                "Gaming & Memes",
                                listOf(
                                    "reddit.com" to "Social feed",
                                    "9gag.com" to "Memes",
                                    "discord.com" to "Chat & gaming",
                                    "roblox.com" to "Gaming",
                                    "steampowered.com" to "Gaming",
                                    "poki.com" to "Browser games"
                                )
                            )
                        },
                        label = { Text("+ Gaming & Memes") }
                    )
                }
            }
        }
        // Add rule card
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
                    text = "Add Website Rule",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isAllowedSelected,
                        onClick = { isAllowedSelected = false },
                        label = { Text("Block Website") },
                        leadingIcon = {
                            Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("website_mode_block_chip")
                    )
                    FilterChip(
                        selected = isAllowedSelected,
                        onClick = { isAllowedSelected = true },
                        label = { Text("Allow Productive") },
                        leadingIcon = {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("website_mode_allow_chip")
                    )
                }

                OutlinedTextField(
                    value = patternInput,
                    onValueChange = { patternInput = it },
                    label = { Text("Domain, subdomain, or URL path") },
                    placeholder = { Text("e.g. instagram.com or docs.python.org") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("website_pattern_input")
                )

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Note (optional)") },
                    placeholder = { Text("e.g. Social feed / Study docs") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Include subdomains (*.domain.com)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = includeSubdomains,
                        onCheckedChange = { includeSubdomains = it }
                    )
                }

                Button(
                    onClick = {
                        onAddRule(patternInput, isAllowedSelected, includeSubdomains, noteInput)
                        if (patternInput.isNotBlank()) {
                            patternInput = ""
                            noteInput = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_website_rule_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isAllowedSelected) "Add to Allowed List" else "Add to Blocked List")
                }
            }
        }

        // Priority & Conflict Explanation Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = if (conflicts.isNotEmpty()) AmberWarning else ElectricBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (conflicts.isNotEmpty()) {
                            "Priority Resolution (${conflicts.size} overlapping rule${if (conflicts.size > 1) "s" else ""})"
                        } else {
                            "Rule Priority Policy"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "1. Explicit Allow rules override general Block rules.\n2. More specific subdomains/paths override broader domain rules.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                conflicts.forEach { conflict ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "${conflict.allowRule} vs ${conflict.blockRule} -> ${conflict.winner}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberWarning,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = conflict.explanation,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Blocked Websites List
        WebsiteRuleGroupCard(
            title = "Blocked Websites (${blockedRules.size})",
            emptyMessage = "No blocked websites configured.",
            rules = blockedRules,
            accentColor = CrimsonBlock,
            canModify = canModifyBlockRules,
            onToggleEnabled = { rule -> onUpdateRule(rule.copy(isEnabled = !rule.isEnabled)) },
            onEdit = { editingRule = it },
            onDelete = onDeleteRule
        )

        // Allowed Productive Websites List
        WebsiteRuleGroupCard(
            title = "Allowed Productive Websites (${allowedRules.size})",
            emptyMessage = "No explicitly allowed websites configured.",
            rules = allowedRules,
            accentColor = SoftGreen,
            canModify = true,
            onToggleEnabled = { rule -> onUpdateRule(rule.copy(isEnabled = !rule.isEnabled)) },
            onEdit = { editingRule = it },
            onDelete = onDeleteRule
        )
    }

    editingRule?.let { rule ->
        EditWebsiteRuleDialog(
            rule = rule,
            onDismiss = { editingRule = null },
            onSave = { updated ->
                onUpdateRule(updated)
                editingRule = null
            }
        )
    }
}

@Composable
private fun WebsiteRuleGroupCard(
    title: String,
    emptyMessage: String,
    rules: List<WebsiteRuleEntity>,
    accentColor: androidx.compose.ui.graphics.Color,
    canModify: Boolean,
    onToggleEnabled: (WebsiteRuleEntity) -> Unit,
    onEdit: (WebsiteRuleEntity) -> Unit,
    onDelete: (WebsiteRuleEntity) -> Unit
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
                color = accentColor
            )

            if (rules.isEmpty()) {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                rules.forEach { rule ->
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
                                    text = rule.pattern,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val meta = buildString {
                                    append(if (rule.includeSubdomains) "Includes subdomains" else "Exact host only")
                                    if (rule.note.isNotBlank()) append(" • ${rule.note}")
                                }
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = rule.isEnabled,
                                    onCheckedChange = { onToggleEnabled(rule) },
                                    enabled = canModify || !rule.isEnabled
                                )
                                IconButton(
                                    onClick = { onEdit(rule) },
                                    enabled = canModify
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edit ${rule.pattern}"
                                    )
                                }
                                IconButton(
                                    onClick = { onDelete(rule) },
                                    enabled = canModify
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Delete ${rule.pattern}",
                                        tint = if (canModify) CrimsonBlock else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditWebsiteRuleDialog(
    rule: WebsiteRuleEntity,
    onDismiss: () -> Unit,
    onSave: (WebsiteRuleEntity) -> Unit
) {
    var pattern by remember { mutableStateOf(rule.pattern) }
    var note by remember { mutableStateOf(rule.note) }
    var isAllowed by remember { mutableStateOf(rule.isAllowed) }
    var includeSubdomains by remember { mutableStateOf(rule.includeSubdomains) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Website Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text("Domain or URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isAllowed,
                        onClick = { isAllowed = false },
                        label = { Text("Block") }
                    )
                    FilterChip(
                        selected = isAllowed,
                        onClick = { isAllowed = true },
                        label = { Text("Allow") }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Include subdomains", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = includeSubdomains, onCheckedChange = { includeSubdomains = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        rule.copy(
                            pattern = pattern,
                            note = note,
                            isAllowed = isAllowed,
                            includeSubdomains = includeSubdomains
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
