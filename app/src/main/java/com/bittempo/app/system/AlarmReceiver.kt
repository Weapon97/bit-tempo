package com.bittempo.app.system

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.bittempo.app.ui.alarms.AlarmRingingActivity

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)

        when (action) {
            ACTION_DISMISS_ALARM -> {
                AlarmRingingService.dismissAlarm(context, alarmId)
                return
            }
            ACTION_SNOOZE_ALARM -> {
                if (alarmId > 0L) {
                    AlarmRingingService.snoozeAlarm(context, alarmId)
                }
                return
            }
            ACTION_ALARM_TRIGGER, ACTION_SNOOZE_TRIGGER -> {
                if (alarmId <= 0L) return
                val isSnooze = action == ACTION_SNOOZE_TRIGGER || intent.getBooleanExtra(EXTRA_IS_SNOOZE, false)
                val scheduledAtMs = intent.getLongExtra(EXTRA_SCHEDULED_AT_MS, -1L)

                // Hold a brief WakeLock during handoff to foreground service
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                val handoffLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BitTempo:AlarmHandoff").apply {
                    setReferenceCounted(false)
                    acquire(10_000L)
                }
                try {
                    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                    val screenOffOrLocked = !pm.isInteractive || km.isKeyguardLocked
                    val launchOverLockScreen = screenOffOrLocked &&
                        PermissionStatusChecker.check(context).allowsLockScreenFallback

                    if (launchOverLockScreen) {
                        AlarmRingingService.markTriggerPending()
                    }

                    val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
                        this.action = AlarmRingingService.ACTION_TRIGGER
                        putExtra(AlarmRingingService.EXTRA_ALARM_ID, alarmId)
                        putExtra(AlarmRingingService.EXTRA_IS_SNOOZE, isSnooze)
                        if (scheduledAtMs > 0L) {
                            putExtra(AlarmRingingService.EXTRA_SCHEDULED_AT_MS, scheduledAtMs)
                        }
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)

                    // Attempt synchronous Activity launch over lock screen when the user granted
                    // overlay / background-popup permission (e.g. ColorOS / MIUI), while
                    // AlarmRingingService also posts the fullScreenIntent notification and wakes
                    // the screen as fallback.
                    if (launchOverLockScreen) {
                        val activityIntent = Intent(context, AlarmRingingActivity::class.java).apply {
                            addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
                            )
                        }
                        runCatching { context.startActivity(activityIntent) }
                    }
                } finally {
                    runCatching { if (handoffLock.isHeld) handoffLock.release() }
                }
            }
        }
    }

    companion object {
        const val ACTION_ALARM_TRIGGER = "com.bittempo.app.receiver.ALARM_TRIGGER"
        const val ACTION_SNOOZE_TRIGGER = "com.bittempo.app.receiver.SNOOZE_TRIGGER"
        const val ACTION_DISMISS_ALARM = "com.bittempo.app.receiver.DISMISS_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.bittempo.app.receiver.SNOOZE_ALARM"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
        const val EXTRA_SCHEDULED_AT_MS = "extra_scheduled_at_ms"
    }
}
