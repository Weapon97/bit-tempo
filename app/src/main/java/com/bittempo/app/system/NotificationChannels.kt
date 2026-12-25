package com.bittempo.app.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import com.bittempo.app.R

object NotificationChannels {
    const val ALARM_PREPARING = "bittempo_alarm_preparing"
    private const val LEGACY_ALARM_RINGING = "bittempo_alarm_ringing"
    const val ALARM_RINGING = "bittempo_alarm_ringing_v2"
    const val ALARM_MISSED = "bittempo_alarm_missed"
    const val TIMER_RUNNING = "bittempo_timer_running"
    const val TIMER_COMPLETED = "bittempo_timer_completed"

    const val NOTIF_ID_ALARM_PREPARING = 1000
    const val NOTIF_ID_ALARM_RINGING = 1001
    const val NOTIF_ID_ALARM_MISSED_BASE = 2000
    const val NOTIF_ID_TIMER_RUNNING = 3001
    const val NOTIF_ID_TIMER_COMPLETED = 3002

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Remove the old silent channel once so notification settings don't show duplicates.
        if (manager.getNotificationChannel(LEGACY_ALARM_RINGING) != null) {
            manager.deleteNotificationChannel(LEGACY_ALARM_RINGING)
        }

        // Foreground service anchor channel: low priority so it never competes with the full-screen alarm.
        val preparing = NotificationChannel(
            ALARM_PREPARING,
            "闹钟后台运行",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "闹钟响铃期间维持前台播放服务"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        // Bind a bundled 100ms digital-silence WAV so Android 10/11 & OEM SystemUIs (e.g. ColorOS)
        // classify the notification as interruptive (note_interruptive=1) and honor fullScreenIntent
        // & heads-up banners without producing double sound alongside MediaPlayer.
        val silentAlarmSound = Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.silent_alarm_channel}"
        )
        val alarmAudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alarmRinging = NotificationChannel(
            ALARM_RINGING,
            "周期闹钟响铃",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "用于周期闹钟到点时的全屏锁屏提醒"
            setSound(silentAlarmSound, alarmAudioAttributes)
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val alarmMissed = NotificationChannel(
            ALARM_MISSED,
            "未处理的闹钟提醒",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "闹钟超时自动停止后保留的未处理通知"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val timerRunning = NotificationChannel(
            TIMER_RUNNING,
            "间歇计时进行中",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "后台或锁屏执行间歇计时时的常驻进度通知"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val timerCompleted = NotificationChannel(
            TIMER_COMPLETED,
            "间歇计时完成",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "间歇计时全部组数完成时的提醒通知"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannels(
            listOf(preparing, alarmRinging, alarmMissed, timerRunning, timerCompleted)
        )
    }
}
