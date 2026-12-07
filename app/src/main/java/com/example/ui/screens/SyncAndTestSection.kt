package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.FocusSettings
import com.example.data.model.RuleEvaluationResult
import com.example.ui.theme.CrimsonBlock
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SoftGreen

@Composable
fun SyncAndTestSection(
    settings: FocusSettings,
    isProtectionActive: Boolean,
    buildSyncJson: () -> String,
    onRegenerateToken: () -> Unit,
    onEvaluateTarget: (url: String, title: String, channel: String) -> RuleEvaluationResult,
    onPreviewBlockingScreen: (target: String, result: RuleEvaluationResult) -> Unit,
    onOpenStudyBrowser: () -> Unit
) {
    val context = LocalContext.current

    var testUrl by remember { mutableStateOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ") }
    var testTitle by remember { mutableStateOf("Epic Gaming Funny Reaction Highlights") }
    var testChannel by remember { mutableStateOf("") }
    var lastEvaluation by remember { mutableStateOf<RuleEvaluationResult?>(null) }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val payload = buildSyncJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Sync bundle exported!", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // In-App Study Browser Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Built-In Study Browser",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Browse Khan Academy, Wikipedia, Google Classroom, and educational YouTube lectures with live Focus Guard protection and automatic distraction blocking.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onOpenStudyBrowser,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Public, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Launch Study Browser")
                }
            }
        }

        // Chrome Extension Synchronization Card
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
                    text = "Chrome Extension Sync",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Use the included Manifest V3 Chrome extension (chrome-extension/ folder) on desktop Chrome or Chromebook. Connect via the Localhost Sync Bridge or import a Sync Bundle.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Localhost Bridge: http://127.0.0.1:${settings.syncPort}/api/v1/sync",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (settings.localSyncEnabled) SoftGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pairing Token: ${settings.syncToken.ifBlank { "Generating..." }}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Focus Guard Token", settings.syncToken))
                                        Toast.makeText(context, "Token copied", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy pairing token")
                                }
                                IconButton(onClick = onRegenerateToken) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Regenerate pairing token")
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val json = buildSyncJson()
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Focus Guard Sync Bundle", json))
                            Toast.makeText(context, "Sync JSON copied to clipboard", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy JSON")
                    }
                    OutlinedButton(
                        onClick = { exportDocumentLauncher.launch("focus-guard-sync.json") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export File")
                    }
                }
            }
        }

        // Live Rule Simulator & Blocker Preview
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Science, contentDescription = null, tint = ElectricBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Rule Simulator & Blocker Preview",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                OutlinedTextField(
                    value = testUrl,
                    onValueChange = { testUrl = it },
                    label = { Text("URL to test") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tester_url_input")
                )

                OutlinedTextField(
                    value = testTitle,
                    onValueChange = { testTitle = it },
                    label = { Text("YouTube Video Title (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tester_title_input")
                )

                OutlinedTextField(
                    value = testChannel,
                    onValueChange = { testChannel = it },
                    label = { Text("YouTube Channel Name or ID (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tester_channel_input")
                )

                Button(
                    onClick = {
                        lastEvaluation = onEvaluateTarget(testUrl, testTitle, testChannel)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tester_evaluate_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Test Against Protection Rules")
                }

                lastEvaluation?.let { result ->
                    val statusColor = if (result.isBlocked) CrimsonBlock else SoftGreen
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (result.isBlocked) {
                                    "WOULD BLOCK (${result.category})"
                                } else {
                                    "ALLOWED (${result.category})"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = statusColor,
                                modifier = Modifier.testTag("tester_result_label")
                            )
                            Text(
                                text = result.reason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isProtectionActive) {
                                    "Protection is currently ACTIVE."
                                } else {
                                    "Protection is on STANDBY (enforced once Focus session starts)."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (result.isBlocked) {
                                OutlinedButton(
                                    onClick = { onPreviewBlockingScreen(testUrl, result) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.Shield, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Preview Blocking Screen")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
