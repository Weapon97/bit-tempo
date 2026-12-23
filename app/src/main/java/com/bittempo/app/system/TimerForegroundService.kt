package com.bittempo.app.system

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.bittempo.app.BitTempoApp
import com.bittempo.app.MainActivity
import com.bittempo.app.R
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.timer.TimerEngineMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TimerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotifiedSecond = -1
    private var lastNotifiedPhase: TimerPhase? = null

    private val app: BitTempoApp
        get() = application as BitTempoApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureCreated(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = app.timerController
        when (intent?.action) {
            ACTION_PAUSE -> controller.pause()
            ACTION_RESUME -> controller.resume()
            ACTION_COMPLETE_SET -> controller.completeCurrentSet()
            ACTION_STOP -> {
                releaseWakeLock()
                tickJob?.cancel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val state = controller.state.value
        if (state.snapshot == null || !state.phase.isActiveTask) {
            releaseWakeLock()
            tickJob?.cancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundCompat(buildRunningNotification(state))
        if (state.phase.isRunning) {
            acquireWakeLock(state)
            ensureTickerLoop()
        } else {
            // Paused: release WakeLock while preserving notification with Resume action
            releaseWakeLock()
            tickJob?.cancel()
            tickJob = null
        }
        return START_NOT_STICKY
    }

    private fun ensureTickerLoop() {
        if (tickJob?.isActive == true) return
        tickJob = serviceScope.launch {
            while (isActive) {
                val updated = app.timerController.tickNow()
                when {
                    updated.phase == TimerPhase.FINISHED -> {
                        postCompletionNotification(updated)
                        releaseWakeLock()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        break
                    }
                    updated.phase == TimerPhase.IDLE -> {
                        releaseWakeLock()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        break
                    }
                    updated.phase == TimerPhase.PAUSED -> {
                        releaseWakeLock()
                        updateNotification(updated)
                        break
                    }
                    updated.phase.isRunning -> {
                        val displaySec = if (updated.phase == TimerPhase.WORK && updated.snapshot?.isFreeRepsMode == true) {
                            (updated.elapsedInPhaseMs / 1000L).toInt()
                        } else {
                            TimerEngineMath.displaySeconds(updated.remainingMs)
                        }
                        if (displaySec != lastNotifiedSecond || updated.phase != lastNotifiedPhase) {
                            lastNotifiedSecond = displaySec
                            lastNotifiedPhase = updated.phase
                            updateNotification(updated)
                        }
                    }
                }
                delay(100L)
            }
        }
    }

    private fun updateNotification(state: TimerRuntimeState) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NotificationChannels.NOTIF_ID_TIMER_RUNNING, buildRunningNotification(state))
    }

    private fun buildRunningNotification(state: TimerRuntimeState): Notification {
        val snap = state.snapshot
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_TIMER_EXECUTION
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            7001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val isFreeRepsWork = snap != null && snap.isFreeRepsMode && state.effectivePhase == TimerPhase.WORK
        val phaseName = when (state.phase) {
            TimerPhase.PREPARE -> "准备"
            TimerPhase.WORK -> if (isFreeRepsWork) "自由按次" else (snap?.effectiveWorkLabel ?: "动作")
            TimerPhase.REST -> snap?.effectiveRestLabel ?: "休息"
            TimerPhase.COOLDOWN -> "放松中"
            TimerPhase.PAUSED -> "已暂停"
            else -> "计时"
        }
        val setText = snap?.let { "第 ${state.currentSet}/${it.sets} 组" } ?: ""
        val title: String
        val content: String
        if (isFreeRepsWork) {
            val elapsedText = TimerEngineMath.formatClock(state.elapsedInPhaseMs / 1000L)
            title = "${snap.presetName} · 目标 ${snap.targetReps} 次"
            content = "$setText · 已用 $elapsedText · $phaseName"
        } else {
            val displaySec = TimerEngineMath.displaySeconds(state.remainingMs).toLong()
            val timeText = TimerEngineMath.formatClock(displaySec)
            val repText = if (snap != null && snap.isTempoRepsMode && state.phase == TimerPhase.WORK) {
                TimerEngineMath.computeTempoRepProgress(snap, state.phaseDurationMs, state.remainingMs)?.let { rep ->
                    "第 ${rep.currentRep}/${rep.totalReps} 次"
                }.orEmpty()
            } else {
                ""
            }
            val nextText = TimerEngineMath.nextPhaseLabel(state)
            title = "${snap?.presetName ?: "间歇计时"} · $phaseName $timeText"
            content = listOf(setText, repText, nextText).filter { it.isNotBlank() }.joinToString(" · ")
        }

        val builder = NotificationCompat.Builder(this, NotificationChannels.TIMER_RUNNING)
            .setSmallIcon(R.drawable.ic_stat_bittempo)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPi)

        if (state.phase.isRunning) {
            if (isFreeRepsWork) {
                val completePi = PendingIntent.getService(
                    this,
                    7004,
                    Intent(this, TimerForegroundService::class.java).apply { action = ACTION_COMPLETE_SET },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val completeLabel = if (state.currentSet >= snap.sets && snap.cooldownSec == 0) "完成训练" else "完成本组"
                builder.addAction(0, completeLabel, completePi)
            }
            val pausePi = PendingIntent.getService(
                this,
                7002,
                Intent(this, TimerForegroundService::class.java).apply { action = ACTION_PAUSE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "暂停", pausePi)
        } else if (state.phase == TimerPhase.PAUSED) {
            val resumePi = PendingIntent.getService(
                this,
                7003,
                Intent(this, TimerForegroundService::class.java).apply { action = ACTION_RESUME },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "继续", resumePi)
            // Anti-accidental-end: opens execution screen to confirm finish rather than instantly killing
            builder.addAction(0, "查看/结束", openPi)
        }

        return builder.build()
    }

    private fun postCompletionNotification(state: TimerRuntimeState) {
        val snap = state.snapshot ?: return
        val openPi = PendingIntent.getActivity(
            this,
            7010,
            Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_TIMER_EXECUTION
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val totalText = TimerEngineMath.formatClock(TimerEngineMath.actualTotalDurationSec(state))
        val notification = NotificationCompat.Builder(this, NotificationChannels.TIMER_COMPLETED)
            .setSmallIcon(R.drawable.ic_stat_bittempo)
            .setContentTitle("已完成 · ${snap.presetName}")
            .setContentText("共完成 ${snap.sets} 组，总计时 $totalText")
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPi)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NotificationChannels.NOTIF_ID_TIMER_COMPLETED, notification)
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationChannels.NOTIF_ID_TIMER_RUNNING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NotificationChannels.NOTIF_ID_TIMER_RUNNING, notification)
        }
    }

    private fun acquireWakeLock(state: TimerRuntimeState) {
        val timeout = if (state.phase == TimerPhase.WORK && state.snapshot?.isFreeRepsMode == true) {
            600_000L
        } else {
            val remainingTotal = TimerEngineMath.totalRemainingMs(state).coerceAtLeast(60_000L)
            remainingTotal + 120_000L
        }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (wakeLock == null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BitTempo:TimerActive").apply {
                setReferenceCounted(false)
            }
        }
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            wakeLock?.acquire(timeout)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
    }

    override fun onDestroy() {
        tickJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_OR_SYNC = "com.bittempo.app.timer.START_OR_SYNC"
        const val ACTION_PAUSE = "com.bittempo.app.timer.PAUSE"
        const val ACTION_RESUME = "com.bittempo.app.timer.RESUME"
        const val ACTION_COMPLETE_SET = "com.bittempo.app.timer.COMPLETE_SET"
        const val ACTION_STOP = "com.bittempo.app.timer.STOP"
    }
}
