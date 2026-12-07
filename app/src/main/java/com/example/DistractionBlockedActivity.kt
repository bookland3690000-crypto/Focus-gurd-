package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.RuleEvaluationResult
import com.example.ui.components.DistractionBlockedScreen
import com.example.ui.theme.FocusGuardTheme

class DistractionBlockedActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        renderFromIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderFromIntent(intent)
    }

    private fun renderFromIntent(currentIntent: Intent?) {
        val target = currentIntent?.getStringExtra(EXTRA_TARGET).orEmpty()
        val reason = currentIntent?.getStringExtra(EXTRA_REASON)
            ?: "Blocked by Focus Guard distraction rules."
        val category = currentIntent?.getStringExtra(EXTRA_CATEGORY) ?: "Distraction"
        val sourcePkg = currentIntent?.getStringExtra(EXTRA_SOURCE_PACKAGE).orEmpty()

        val app = application as FocusGuardApplication

        setContent {
            val settings by app.timerController.settingsFlow.collectAsStateWithLifecycle()
            val snapshot by app.timerController.timerSnapshot.collectAsStateWithLifecycle()

            FocusGuardTheme(themeMode = settings.themeMode) {
                Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { innerPadding ->
                    DistractionBlockedScreen(
                        blockedTarget = target,
                        evaluation = RuleEvaluationResult(
                            isBlocked = true,
                            reason = reason,
                            category = category
                        ),
                        remainingSeconds = snapshot.remainingSeconds,
                        onReturnToStudy = {
                            val homeIntent = Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            startActivity(homeIntent)
                            finish()
                        },
                        onOpenSafeBrowser = if (sourcePkg.isNotBlank() && sourcePkg != "com.google.android.youtube") {
                            {
                                runCatching {
                                    val safeIntent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://en.wikipedia.org")
                                    ).apply {
                                        setPackage(sourcePkg)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    startActivity(safeIntent)
                                }
                                finish()
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_TARGET = "extra_target"
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_CATEGORY = "extra_category"
        const val EXTRA_SOURCE_PACKAGE = "extra_source_package"
    }
}
