package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.RuleEvaluationResult
import com.example.domain.FocusProtectionEngine
import com.example.ui.components.DistractionBlockedScreen
import com.example.ui.theme.SoftGreen

private data class StudyBookmark(val title: String, val url: String)

private val DefaultStudyBookmarks = listOf(
    StudyBookmark("Khan Academy", "https://www.khanacademy.org"),
    StudyBookmark("Wikipedia", "https://en.wikipedia.org"),
    StudyBookmark("Classroom", "https://classroom.google.com"),
    StudyBookmark("YouTube Edu", "https://www.youtube.com/results?search_query=mathematics+lecture")
)

private class FocusGuardJsBridge(
    private val onMetadataReceived: (url: String, title: String, channel: String) -> Unit
) {
    @JavascriptInterface
    fun reportYouTubeState(url: String, title: String, channel: String) {
        onMetadataReceived(url, title, channel)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StudyBrowserScreen(
    isProtectionActive: Boolean,
    remainingSeconds: Int,
    evaluateUrl: (url: String, title: String, channel: String) -> RuleEvaluationResult,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestProtectionActive by rememberUpdatedState(isProtectionActive)
    val latestEvaluateUrl by rememberUpdatedState(evaluateUrl)

    var currentUrl by remember { mutableStateOf("https://en.wikipedia.org") }
    var addressInput by remember { mutableStateOf("https://en.wikipedia.org") }
    var pageProgress by remember { mutableIntStateOf(100) }
    var blockedState by remember { mutableStateOf<Pair<String, RuleEvaluationResult>?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun evaluateAndBlockIfNeeded(url: String, title: String, channel: String): Boolean {
        if (!latestProtectionActive || url.isBlank()) return false
        val result = latestEvaluateUrl(url, title, channel)
        if (result.isBlocked) {
            webViewRef?.post {
                webViewRef?.stopLoading()
                blockedState = url to result
            }
            return true
        }
        return false
    }

    fun inspectYouTubeDom(view: WebView?) {
        view?.evaluateJavascript(
            """
            (function(){
              var readYouTube = function() {
                var titleEl = document.querySelector(
                  'h1.ytd-watch-metadata yt-formatted-string, h2.slim-video-information-title, ytm-slim-video-information-renderer .slim-video-information-title, ytm-video-description-header-renderer .title, .reel-player-header-renderer h2, .ytShortsVideoTitleViewModelShortsVideoTitle, h1.title'
                );
                var title = (titleEl && titleEl.textContent) ? titleEl.textContent.trim() : document.title;
                var chEl = document.querySelector(
                  'ytd-channel-name a, #channel-name a, ytm-slim-owner-renderer a, .slim-owner-channel-name a, .slim-owner-channel-name, ytm-reel-channel-bar-renderer a, .reel-player-header-renderer a, a[href^="/@"]'
                );
                var ch = chEl ? ((chEl.textContent || '') + ' ' + (chEl.getAttribute('href') || '')) : '';
                if (window.FocusGuardBridge) {
                  window.FocusGuardBridge.reportYouTubeState(window.location.href, title || '', ch.trim());
                }
              };
              if (!window.__fgInstalled) {
                window.__fgInstalled = true;
                window.addEventListener('yt-navigate-finish', function(){ setTimeout(readYouTube, 350); });
                new MutationObserver(function(){ setTimeout(readYouTube, 450); })
                  .observe(document.documentElement, { childList: true, subtree: true });
                setInterval(readYouTube, 2000);
              }
              readYouTube();
            })();
            """.trimIndent(),
            null
        )
    }

    fun navigateTo(rawUrl: String) {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return
        val normalized = if (clean.startsWith("http://") || clean.startsWith("https://")) {
            clean
        } else if (clean.contains(".")) {
            "https://$clean"
        } else {
            "https://en.wikipedia.org/wiki/Special:Search?search=${clean.replace(" ", "+")}"
        }
        if (latestProtectionActive) {
            val check = latestEvaluateUrl(normalized, "", "")
            if (check.isBlocked) {
                blockedState = normalized to check
                return
            }
        }
        blockedState = null
        currentUrl = normalized
        addressInput = normalized
        webViewRef?.loadUrl(normalized)
    }

    LaunchedEffect(isProtectionActive) {
        if (isProtectionActive) {
            val check = latestEvaluateUrl(currentUrl, webViewRef?.title.orEmpty(), "")
            if (check.isBlocked) {
                webViewRef?.stopLoading()
                blockedState = currentUrl to check
            } else if (FocusProtectionEngine.isYouTubeUrl(currentUrl)) {
                inspectYouTubeDom(webViewRef)
            }
        }
    }

    BackHandler {
        if (blockedState != null) {
            blockedState = null
        } else if (webViewRef?.canGoBack() == true) {
            webViewRef?.goBack()
        } else {
            onClose()
        }
    }

    if (blockedState != null) {
        val (target, evaluation) = blockedState!!
        DistractionBlockedScreen(
            blockedTarget = target,
            evaluation = evaluation,
            remainingSeconds = remainingSeconds,
            onReturnToStudy = {
                blockedState = null
                navigateTo("https://en.wikipedia.org")
            },
            modifier = modifier
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Top Browser Controls
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = {
                        if (webViewRef?.canGoBack() == true) webViewRef?.goBack() else onClose()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    OutlinedTextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { navigateTo(addressInput) }),
                        placeholder = { Text("Search or enter study URL") }
                    )
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reload page")
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Study Browser")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = if (isProtectionActive) SoftGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isProtectionActive) "Focus Guard ACTIVE" else "Standby Mode",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isProtectionActive) SoftGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(DefaultStudyBookmarks) { bookmark ->
                            AssistChip(
                                onClick = { navigateTo(bookmark.url) },
                                label = { Text(bookmark.title, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                if (pageProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { pageProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                }
            }
        }

        // WebView Surface
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        addJavascriptInterface(
                            FocusGuardJsBridge { url, title, channel ->
                                evaluateAndBlockIfNeeded(url, title, channel)
                            },
                            "FocusGuardBridge"
                        )
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val nextUrl = request?.url?.toString().orEmpty()
                                if (evaluateAndBlockIfNeeded(nextUrl, "", "")) {
                                    return true
                                }
                                addressInput = nextUrl
                                currentUrl = nextUrl
                                return false
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean
                            ) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                val updatedUrl = url.orEmpty()
                                if (updatedUrl.isNotBlank()) {
                                    currentUrl = updatedUrl
                                    addressInput = updatedUrl
                                    if (!evaluateAndBlockIfNeeded(updatedUrl, view?.title.orEmpty(), "")) {
                                        if (FocusProtectionEngine.isYouTubeUrl(updatedUrl)) {
                                            inspectYouTubeDom(view)
                                        }
                                    }
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                val loadedUrl = url.orEmpty()
                                if (loadedUrl.isNotBlank()) {
                                    addressInput = loadedUrl
                                    currentUrl = loadedUrl
                                    if (!evaluateAndBlockIfNeeded(loadedUrl, view?.title.orEmpty(), "")) {
                                        if (FocusProtectionEngine.isYouTubeUrl(loadedUrl)) {
                                            inspectYouTubeDom(view)
                                        }
                                    }
                                }
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                pageProgress = newProgress
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                super.onReceivedTitle(view, title)
                                if (!title.isNullOrBlank()) {
                                    evaluateAndBlockIfNeeded(currentUrl, title, "")
                                }
                            }
                        }
                        loadUrl(currentUrl)
                        webViewRef = this
                    }
                }
            )
        }
    }
}
