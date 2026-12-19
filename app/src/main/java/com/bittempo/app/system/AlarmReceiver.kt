package com.bittempo.app.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_ALARM_TRIGGER && action != ACTION_SNOOZE_TRIGGER) return

        val alarmId = intent.getLongExtra(EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0L) return
        val isSnooze = action == ACTION_SNOOZE_TRIGGER || intent.getBooleanExtra(EXTRA_IS_SNOOZE, false)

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
            }
            ContextCompat.startForegroundService(context, serviceIntent)
        } finally {
            runCatching { if (handoffLock.isHeld) handoffLock.release() }
        }
    }

    companion object {
        const val ACTION_ALARM_TRIGGER = "com.bittempo.app.receiver.ALARM_TRIGGER"
        const val ACTION_SNOOZE_TRIGGER = "com.bittempo.app.receiver.SNOOZE_TRIGGER"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    }
}
