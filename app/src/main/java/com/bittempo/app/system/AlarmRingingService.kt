package com.bittempo.app.system

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import androidx.core.app.NotificationCompat
import com.bittempo.app.BitTempoApp
import com.bittempo.app.MainActivity
import com.bittempo.app.R
import com.bittempo.app.domain.model.RingingAlarmItem
import com.bittempo.app.ui.alarms.AlarmRingingActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AlarmRingingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null
    private var autoStopJob: Job? = null
    private var audioMuted = false

    private val app: BitTempoApp
        get() = application as BitTempoApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        NotificationChannels.ensureCreated(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TRIGGER -> {
                val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
                val isSnooze = intent.getBooleanExtra(EXTRA_IS_SNOOZE, false)
                val scheduledAtMs = intent.getLongExtra(EXTRA_SCHEDULED_AT_MS, -1L)
                // Keep the foreground service anchored on the low-priority channel (like ColorOS
                // system clock), and post the interruptive fullScreenIntent alert separately via
                // NotificationManager.notify() once Room loads the alarm payload.
                startForegroundCompat(
                    NotificationChannels.NOTIF_ID_ALARM_PREPARING,
                    buildPreparingNotification(),
                )
                if (alarmId > 0L) {
                    serviceScope.launch { handleTrigger(alarmId, isSnooze, scheduledAtMs) }
                } else if (_activeAlarms.value.isEmpty()) {
                    stopSelfSafely()
                }
            }
            ACTION_DISMISS -> {
                val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
                dismissAlarmInternal(alarmId)
            }
            ACTION_SNOOZE -> {
                val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
                serviceScope.launch { snoozeAlarmInternal(alarmId) }
            }
            ACTION_MUTE -> {
                muteAudioInternal()
            }
            else -> {
                if (_activeAlarms.value.isEmpty()) stopSelfSafely()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun handleTrigger(alarmId: Long, isSnooze: Boolean, scheduledAtMs: Long) {
        val settings = app.settingsRepository.getSnapshot()
        val item = app.repository.onAlarmTriggered(alarmId, isSnooze, settings.use24Hour, scheduledAtMs)
        if (item == null) {
            _isTriggerPending.value = false
            if (_activeAlarms.value.isEmpty()) stopSelfSafely()
            return
        }

        val current = _activeAlarms.value.filterNot { it.alarmId == item.alarmId }
        val updated = current + item
        _activeAlarms.value = updated
        _isRinging.value = true
        _isTriggerPending.value = false

        acquireWakeLock(settings.alarmAutoStopMinutes)

        // Post the high-priority fullScreenIntent alarm notification independently via
        // NotificationManager.notify() (mFgServiceShown=false) while keeping the foreground service
        // on NOTIF_ID_ALARM_PREPARING. This prevents Android 11 / ColorOS from suppressing the
        // full-screen intent or heads-up banner on foreground-service notifications.
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(
            NotificationChannels.NOTIF_ID_ALARM_RINGING,
            buildNotification(updated.firstOrNull()),
        )
        if (current.isEmpty()) launchLockedScreenFallback()

        // Start a single audio/vibration stream if not already playing (PRD Section 6: multi-alarm single ringtone)
        if (!audioMuted && mediaPlayer == null && updated.any { it.soundEnabled }) {
            val primarySoundAlarm = updated.first { it.soundEnabled }
            startRingtone(primarySoundAlarm.ringtoneUri)
        }
        if (!audioMuted && updated.any { it.vibrationEnabled }) {
            startVibration()
        }

        restartAutoStopTimer(settings.alarmAutoStopMinutes)
    }

    private fun launchLockedScreenFallback() {
        // Some OEMs allow a separate lock-screen launch. Never take over an
        // unlocked screen or override a disabled full-screen notification.
        if (AlarmRingingActivity.isShowing) return
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (power.isInteractive && !keyguard.isKeyguardLocked) return
        if (!PermissionStatusChecker.check(this).allowsLockScreenFallback) return
        if (!power.isInteractive) {
            wakeScreenBriefly(power)
        }
        val activityIntent = Intent(this, AlarmRingingActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
        }
        runCatching { startActivity(activityIntent) }
    }

    private fun startRingtone(ringtoneUriStr: String?) {
        stopRingtone()
        val candidates = buildList<Uri> {
            if (!ringtoneUriStr.isNullOrBlank()) {
                runCatching { Uri.parse(ringtoneUriStr) }.getOrNull()?.let { add(it) }
            }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let { add(it) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.let { add(it) }
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.let { add(it) }
        }

        for (uri in candidates) {
            val player = MediaPlayer()
            val prepared = runCatching {
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                player.setDataSource(this, uri)
                player.isLooping = true
                player.prepare()
                player.start()
                true
            }.getOrElse {
                runCatching { player.release() }
                false
            }
            if (prepared) {
                mediaPlayer = player
                return
            }
        }
    }

    private fun stopRingtone() {
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
        mediaPlayer = null
    }

    private fun startVibration() {
        val vibrator = app.soundEngine.getVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val pattern = longArrayOf(0, 600, 400, 600, 800)
        runCatching {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    private fun stopVibration() {
        runCatching { app.soundEngine.getVibrator()?.cancel() }
    }

    private fun muteAudioInternal() {
        audioMuted = true
        stopRingtone()
        stopVibration()
    }

    private fun dismissAlarmInternal(alarmId: Long) {
        val remaining = if (alarmId <= 0L) emptyList() else _activeAlarms.value.filterNot { it.alarmId == alarmId }
        _activeAlarms.value = remaining
        if (remaining.isEmpty()) {
            stopSelfSafely()
        } else {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(
                NotificationChannels.NOTIF_ID_ALARM_RINGING,
                buildNotification(remaining.first()),
            )
        }
    }

    private suspend fun snoozeAlarmInternal(alarmId: Long) {
        val target = _activeAlarms.value.firstOrNull { it.alarmId == alarmId }
        if (target != null && target.snoozeMinutes > 0) {
            app.repository.scheduleSnooze(target.alarmId, target.snoozeMinutes)
        }
        dismissAlarmInternal(alarmId)
    }

    private fun restartAutoStopTimer(minutes: Int) {
        autoStopJob?.cancel()
        val timeoutMs = minutes.coerceIn(1, 30) * 60_000L
        autoStopJob = serviceScope.launch {
            delay(timeoutMs)
            val unanswered = _activeAlarms.value
            if (unanswered.isNotEmpty()) {
                postMissedAlarmNotifications(unanswered)
            }
            _activeAlarms.value = emptyList()
            stopSelfSafely()
        }
    }

    private fun postMissedAlarmNotifications(items: List<RingingAlarmItem>) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        items.forEach { item ->
            val openPi = PendingIntent.getActivity(
                this,
                (item.alarmId.toInt() + 30_000),
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(this, NotificationChannels.ALARM_MISSED)
                .setSmallIcon(R.drawable.ic_stat_bittempo)
                .setContentTitle("未处理的闹钟：${item.alarmName}")
                .setContentText("已于 ${item.alarmTimeLabel} 自动停止响铃，下个周期照常提醒")
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .build()
            nm.notify(NotificationChannels.NOTIF_ID_ALARM_MISSED_BASE + item.alarmId.toInt(), notification)
        }
    }

    private fun buildPreparingNotification(): Notification =
        NotificationCompat.Builder(this, NotificationChannels.ALARM_PREPARING)
            .setSmallIcon(R.drawable.ic_stat_bittempo)
            .setContentTitle("周期闹钟响铃中")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

    private fun buildNotification(primary: RingingAlarmItem?): Notification {
        val fullScreenIntent = Intent(this, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            9001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissPi = PendingIntent.getBroadcast(
            this,
            9002,
            Intent(this, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_DISMISS_ALARM
                putExtra(AlarmReceiver.EXTRA_ALARM_ID, primary?.alarmId ?: -1L)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = primary?.let { "${it.alarmTimeLabel} · ${it.alarmName}" } ?: "周期闹钟响铃中"
        val text = when {
            primary == null -> "点击查看提醒"
            primary.linkedPreset != null -> "已关联「${primary.linkedPreset.name}」，点击开始计时或关闭"
            else -> "${primary.intervalLabel} · 点击查看提醒"
        }

        val dismissAction = NotificationCompat.Action.Builder(0, "关闭本次", dismissPi)
            .setAuthenticationRequired(false)
            .build()

        val builder = NotificationCompat.Builder(this, NotificationChannels.ALARM_RINGING)
            .setSmallIcon(R.drawable.ic_stat_bittempo)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPi)
            .setFullScreenIntent(fullScreenPi, true)
            .addAction(dismissAction)

        if (primary != null && primary.snoozeMinutes > 0) {
            val snoozePi = PendingIntent.getBroadcast(
                this,
                9003,
                Intent(this, AlarmReceiver::class.java).apply {
                    action = AlarmReceiver.ACTION_SNOOZE_ALARM
                    putExtra(AlarmReceiver.EXTRA_ALARM_ID, primary.alarmId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val snoozeAction = NotificationCompat.Action.Builder(0, "${primary.snoozeMinutes} 分钟后提醒", snoozePi)
                .setAuthenticationRequired(false)
                .build()
            builder.addAction(snoozeAction)
        }

        return builder.build()
    }

    private fun startForegroundCompat(notificationId: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(notificationId, notification)
        }
    }

    private fun acquireWakeLock(timeoutMinutes: Int) {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BitTempo:AlarmRinging").apply {
            setReferenceCounted(false)
            acquire((timeoutMinutes.coerceIn(1, 30) + 1) * 60_000L)
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenBriefly(pm: PowerManager) {
        releaseScreenWakeLock()
        runCatching {
            screenWakeLock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "BitTempo:AlarmScreenWake",
            ).apply {
                setReferenceCounted(false)
                acquire(5_000L)
            }
        }
    }

    private fun releaseScreenWakeLock() {
        runCatching {
            if (screenWakeLock?.isHeld == true) screenWakeLock?.release()
        }
        screenWakeLock = null
    }

    private fun releaseWakeLock() {
        releaseScreenWakeLock()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun stopSelfSafely() {
        autoStopJob?.cancel()
        stopRingtone()
        stopVibration()
        releaseWakeLock()
        _isRinging.value = false
        _isTriggerPending.value = false
        audioMuted = false
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NotificationChannels.NOTIF_ID_ALARM_PREPARING)
        nm.cancel(NotificationChannels.NOTIF_ID_ALARM_RINGING)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        autoStopJob?.cancel()
        stopRingtone()
        stopVibration()
        releaseWakeLock()
        _isRinging.value = false
        _isTriggerPending.value = false
        instance = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_TRIGGER = "com.bittempo.app.action.ALARM_TRIGGER"
        const val ACTION_DISMISS = "com.bittempo.app.action.ALARM_DISMISS"
        const val ACTION_SNOOZE = "com.bittempo.app.action.ALARM_SNOOZE"
        const val ACTION_MUTE = "com.bittempo.app.action.ALARM_MUTE"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
        const val EXTRA_SCHEDULED_AT_MS = "extra_scheduled_at_ms"

        private val _activeAlarms = MutableStateFlow<List<RingingAlarmItem>>(emptyList())
        val activeAlarmsFlow: StateFlow<List<RingingAlarmItem>> = _activeAlarms.asStateFlow()

        private val _isRinging = MutableStateFlow(false)
        val isRingingFlow: StateFlow<Boolean> = _isRinging.asStateFlow()

        private val _isTriggerPending = MutableStateFlow(false)
        val isTriggerPendingFlow: StateFlow<Boolean> = _isTriggerPending.asStateFlow()

        fun markTriggerPending() {
            _isTriggerPending.value = true
        }

        @Volatile
        private var instance: AlarmRingingService? = null

        fun muteAudio() {
            instance?.muteAudioInternal()
        }

        fun dismissAlarm(alarmId: Long) {
            val svc = instance
            if (svc != null) {
                svc.dismissAlarmInternal(alarmId)
            } else {
                _activeAlarms.value = _activeAlarms.value.filterNot { it.alarmId == alarmId }
                if (_activeAlarms.value.isEmpty()) _isRinging.value = false
            }
        }

        fun dismissAlarm(context: Context, alarmId: Long) {
            val svc = instance
            if (svc != null) {
                svc.dismissAlarmInternal(alarmId)
            } else {
                _activeAlarms.value = _activeAlarms.value.filterNot { it.alarmId == alarmId }
                if (_activeAlarms.value.isEmpty()) _isRinging.value = false
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NotificationChannels.NOTIF_ID_ALARM_PREPARING)
                nm.cancel(NotificationChannels.NOTIF_ID_ALARM_RINGING)
            }
        }

        fun snoozeAlarm(context: Context, alarmId: Long) {
            val svc = instance
            if (svc != null) {
                svc.serviceScope.launch { svc.snoozeAlarmInternal(alarmId) }
                return
            }
            val intent = Intent(context, AlarmRingingService::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(EXTRA_ALARM_ID, alarmId)
            }
            runCatching { context.startService(intent) }
        }
    }
}
