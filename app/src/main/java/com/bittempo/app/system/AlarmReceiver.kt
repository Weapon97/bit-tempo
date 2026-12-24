package com.bittempo.app.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat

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
                    val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
                        this.action = AlarmRingingService.ACTION_TRIGGER
                        putExtra(AlarmRingingService.EXTRA_ALARM_ID, alarmId)
                        putExtra(AlarmRingingService.EXTRA_IS_SNOOZE, isSnooze)
                        if (scheduledAtMs > 0L) {
                            putExtra(AlarmRingingService.EXTRA_SCHEDULED_AT_MS, scheduledAtMs)
                        }
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)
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
