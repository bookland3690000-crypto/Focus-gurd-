package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.FocusGuardApplication
import com.example.MainActivity
import com.example.R
import com.example.data.model.SessionType
import com.example.data.model.TimerSnapshot
import com.example.data.model.TimerStatus
import com.example.domain.StatisticsCalculator

class FocusTimerService : Service() {

    private val app: FocusGuardApplication
        get() = application as FocusGuardApplication

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = app.timerController
        when (intent?.action) {
            ACTION_PAUSE -> {
                controller.pause()
            }
            ACTION_RESUME -> {
                controller.startOrResume()
            }
            ACTION_STOP -> {
                controller.stop()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_FOREGROUND -> {
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_FOREGROUND, ACTION_SYNC, null -> {
                val snapshot = controller.timerSnapshot.value
                val protectionActive = controller.isProtectionActive.value
                if (snapshot.status == TimerStatus.RUNNING || snapshot.status == TimerStatus.PAUSED) {
                    val notification = buildOngoingNotification(this, snapshot, protectionActive)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        startForeground(
                            ONGOING_NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                        )
                    } else {
                        startForeground(ONGOING_NOTIFICATION_ID, notification)
                    }
                } else {
                    stopForegroundCompat()
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        }
        return START_STICKY
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(true)
        }
    }

    companion object {
        const val CHANNEL_TIMER_ID = "focus_guard_timer_channel"
        const val CHANNEL_ALERTS_ID = "focus_guard_alerts_channel"
        const val ONGOING_NOTIFICATION_ID = 1001
        const val COMPLETION_NOTIFICATION_ID = 1002

        const val ACTION_START_FOREGROUND = "com.example.action.START_FOREGROUND"
        const val ACTION_SYNC = "com.example.action.SYNC"
        const val ACTION_STOP_FOREGROUND = "com.example.action.STOP_FOREGROUND"
        const val ACTION_PAUSE = "com.example.action.PAUSE"
        const val ACTION_RESUME = "com.example.action.RESUME"
        const val ACTION_STOP = "com.example.action.STOP"

        fun ensureNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val timerChannel = NotificationChannel(
                CHANNEL_TIMER_ID,
                context.getString(R.string.notification_channel_timer_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_timer_desc)
                setShowBadge(false)
            }

            val alertsChannel = NotificationChannel(
                CHANNEL_ALERTS_ID,
                context.getString(R.string.notification_channel_alerts_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_alerts_desc)
                enableVibration(true)
            }

            manager.createNotificationChannel(timerChannel)
            manager.createNotificationChannel(alertsChannel)
        }

        fun buildOngoingNotification(
            context: Context,
            snapshot: TimerSnapshot,
            protectionActive: Boolean
        ): Notification {
            val openAppIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val clockText = StatisticsCalculator.formatTimerClock(snapshot.remainingSeconds)
            val statusSuffix = if (snapshot.status == TimerStatus.PAUSED) "Paused" else {
                if (protectionActive) "Protection ACTIVE" else "Break"
            }
            val title = "${snapshot.sessionType.label} • $clockText"
            val subtitle = "Focus Guard • $statusSuffix"

            val builder = NotificationCompat.Builder(context, CHANNEL_TIMER_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setContentIntent(openAppIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setPriority(NotificationCompat.PRIORITY_LOW)

            if (snapshot.status == TimerStatus.RUNNING) {
                val pauseIntent = PendingIntent.getService(
                    context,
                    1,
                    Intent(context, FocusTimerService::class.java).apply { action = ACTION_PAUSE },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "Pause", pauseIntent)
            } else if (snapshot.status == TimerStatus.PAUSED) {
                val resumeIntent = PendingIntent.getService(
                    context,
                    2,
                    Intent(context, FocusTimerService::class.java).apply { action = ACTION_RESUME },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "Resume", resumeIntent)
            }

            val stopIntent = PendingIntent.getService(
                context,
                3,
                Intent(context, FocusTimerService::class.java).apply { action = ACTION_STOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Stop", stopIntent)

            return builder.build()
        }

        fun postCompletionNotification(context: Context, completedType: SessionType) {
            runCatching {
                ensureNotificationChannels(context)
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val openAppIntent = PendingIntent.getActivity(
                    context,
                    10,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val (title, body) = when (completedType) {
                    SessionType.FOCUS -> "Focus Session Complete!" to "Great discipline. Time for a restorative break."
                    SessionType.SHORT_BREAK -> "Short Break Complete" to "Ready to start your next deep focus block."
                    SessionType.LONG_BREAK -> "Long Break Complete" to "Cycle refreshed. Let's get back to work."
                }
                val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setContentIntent(openAppIntent)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .build()
                manager.notify(COMPLETION_NOTIFICATION_ID, notification)
            }
        }
    }
}
