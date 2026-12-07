package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.model.NotificationSoundOption

object SessionAlertPlayer {

    fun playSessionEndAlert(context: Context, option: NotificationSoundOption) {
        if (option != NotificationSoundOption.SILENT) {
            runCatching {
                val type = when (option) {
                    NotificationSoundOption.CHIME -> RingtoneManager.TYPE_NOTIFICATION
                    NotificationSoundOption.BELL -> RingtoneManager.TYPE_ALARM
                    NotificationSoundOption.GENTLE_PULSE -> RingtoneManager.TYPE_NOTIFICATION
                    NotificationSoundOption.SILENT -> RingtoneManager.TYPE_NOTIFICATION
                }
                val uri = RingtoneManager.getDefaultUri(type)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (uri != null) {
                    val ringtone = RingtoneManager.getRingtone(context, uri)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        ringtone?.audioAttributes = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    }
                    ringtone?.play()
                }
            }
        }
        vibratePulse(context)
    }

    @Suppress("DEPRECATION")
    private fun vibratePulse(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                mgr?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 180, 100, 220), -1)
                )
            } else {
                vibrator.vibrate(longArrayOf(0, 180, 100, 220), -1)
            }
        }
    }
}
