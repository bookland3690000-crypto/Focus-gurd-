package com.example.service

import android.util.Log
import com.example.data.repository.FocusRepository
import com.example.domain.SyncPayloadBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Localhost-only HTTP sync bridge (127.0.0.1) allowing the Focus Guard Chrome extension
 * to securely synchronize active timer state and blocking rules using a pairing token.
 */
class LocalSyncBridgeServer(
    private val repository: FocusRepository,
    private val timerController: FocusTimerController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    fun startIfNeeded(port: Int) {
        if (isRunning) return
        serverJob = scope.launch {
            try {
                val socket = ServerSocket(port, 8, InetAddress.getByName("127.0.0.1"))
                serverSocket = socket
                isRunning = true
                while (isActive && !socket.isClosed) {
                    val client = socket.accept()
                    launch { handleClient(client) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Local sync bridge stopped: ${e.message}")
            } finally {
                isRunning = false
            }
        }
    }

    fun stop() {
        isRunning = false
        serverJob?.cancel()
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 3000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0) ?: "GET"
            val pathWithQuery = parts.getOrNull(1) ?: "/"

            val headers = mutableMapOf<String, String>()
            var line: String? = reader.readLine()
            while (!line.isNullOrEmpty()) {
                val idx = line.indexOf(':')
                if (idx > 0) {
                    headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
                line = reader.readLine()
            }

            if (method.equals("OPTIONS", ignoreCase = true)) {
                writeResponse(sock, 204, "text/plain", "")
                return
            }

            val path = pathWithQuery.substringBefore("?")
            val queryToken = pathWithQuery.substringAfter("?", "")
                .split("&")
                .firstOrNull { it.startsWith("token=") }
                ?.substringAfter("token=")
                .orEmpty()
            val headerToken = headers["x-focusguard-token"].orEmpty()
            val suppliedToken = headerToken.ifBlank { queryToken }

            val expectedToken = runBlocking { repository.preferences.ensureSyncToken() }

            when (path) {
                "/health" -> {
                    writeResponse(sock, 200, "application/json", """{"status":"ok","app":"Focus Guard"}""")
                }
                "/api/v1/sync" -> {
                    if (suppliedToken != expectedToken) {
                        writeResponse(sock, 401, "application/json", """{"error":"Unauthorized pairing token"}""")
                        return
                    }
                    val json = runBlocking {
                        SyncPayloadBuilder.buildSyncJson(
                            snapshot = timerController.timerSnapshot.value,
                            settings = repository.getSettingsOnce(),
                            protectionActive = timerController.isProtectionActive.value,
                            websiteRules = repository.getAllWebsiteRulesOnce(),
                            channelRules = repository.getAllChannelRulesOnce(),
                            videoRules = repository.getAllVideoRulesOnce(),
                            keywordRules = repository.getAllKeywordRulesOnce()
                        )
                    }
                    writeResponse(sock, 200, "application/json", json)
                }
                else -> {
                    writeResponse(sock, 404, "application/json", """{"error":"Not found"}""")
                }
            }
        }
    }

    private fun writeResponse(socket: Socket, statusCode: Int, contentType: String, body: String) {
        val statusText = when (statusCode) {
            200 -> "OK"
            204 -> "No Content"
            401 -> "Unauthorized"
            else -> "Not Found"
        }
        val bytes = body.toByteArray(Charsets.UTF_8)
        val writer = OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)
        writer.write("HTTP/1.1 $statusCode $statusText\r\n")
        writer.write("Content-Type: $contentType; charset=utf-8\r\n")
        writer.write("Content-Length: ${bytes.size}\r\n")
        writer.write("Access-Control-Allow-Origin: *\r\n")
        writer.write("Access-Control-Allow-Headers: Content-Type, X-FocusGuard-Token\r\n")
        writer.write("Access-Control-Allow-Methods: GET, OPTIONS\r\n")
        writer.write("Connection: close\r\n\r\n")
        writer.write(body)
        writer.flush()
    }

    companion object {
        private const val TAG = "LocalSyncBridgeServer"
    }
}
