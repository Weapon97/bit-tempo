package com.bittempo.app.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.bittempo.app.MainActivity

class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExact(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }

    fun scheduleNormal(alarmId: Long, triggerAtMillis: Long): Boolean =
        scheduleInternal(alarmId = alarmId, triggerAtMillis = triggerAtMillis, isSnooze = false)

    fun scheduleSnooze(alarmId: Long, triggerAtMillis: Long): Boolean =
        scheduleInternal(alarmId = alarmId, triggerAtMillis = triggerAtMillis, isSnooze = true)

    fun cancelAllForAlarm(alarmId: Long) {
        cancelInternal(alarmId, isSnooze = false)
        cancelInternal(alarmId, isSnooze = true)
    }

    fun cancelSnooze(alarmId: Long) {
        cancelInternal(alarmId, isSnooze = true)
    }

    private fun scheduleInternal(alarmId: Long, triggerAtMillis: Long, isSnooze: Boolean): Boolean {
        if (!canScheduleExact()) return false
        val triggerPi = buildTriggerPendingIntent(alarmId, isSnooze, triggerAtMillis)
        val showPi = PendingIntent.getActivity(
            context,
            requestCode(alarmId, isSnooze) + 500_000,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return try {
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showPi)
            alarmManager.setAlarmClock(info, triggerPi)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun cancelInternal(alarmId: Long, isSnooze: Boolean) {
        val intent = buildTriggerIntent(alarmId, isSnooze)
        val existing = PendingIntent.getBroadcast(
            context,
            requestCode(alarmId, isSnooze),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    private fun buildTriggerPendingIntent(alarmId: Long, isSnooze: Boolean, triggerAtMillis: Long): PendingIntent {
        val intent = buildTriggerIntent(alarmId, isSnooze, triggerAtMillis)
        return PendingIntent.getBroadcast(
            context,
            requestCode(alarmId, isSnooze),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildTriggerIntent(alarmId: Long, isSnooze: Boolean, scheduledAtMillis: Long = -1L): Intent =
        Intent(context, AlarmReceiver::class.java).apply {
            action = if (isSnooze) AlarmReceiver.ACTION_SNOOZE_TRIGGER else AlarmReceiver.ACTION_ALARM_TRIGGER
            putExtra(AlarmReceiver.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmReceiver.EXTRA_IS_SNOOZE, isSnooze)
            if (scheduledAtMillis > 0L) {
                putExtra(AlarmReceiver.EXTRA_SCHEDULED_AT_MS, scheduledAtMillis)
            }
        }

    private fun requestCode(alarmId: Long, isSnooze: Boolean): Int {
        val base = ((alarmId and 0x1FFFFL).toInt()) * 2 + 10_000
        return if (isSnooze) base + 1 else base
    }
}
