package com.bittempo.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TaskType
import java.time.LocalDate
import java.time.LocalTime

@Entity(
    tableName = "periodic_alarms",
    foreignKeys = [
        ForeignKey(
            entity = TimerPresetEntity::class,
            parentColumns = ["id"],
            childColumns = ["timerPresetId"],
            onDelete = ForeignKey.SET_NULL,
        )
    ],
    indices = [Index("timerPresetId")],
)
data class PeriodicAlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val remark: String,
    val alarmTimeHour: Int,
    val alarmTimeMinute: Int,
    val startDateIso: String,
    val intervalDays: Int,
    val enabled: Boolean,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val ringtoneUri: String?,
    val snoozeMinutes: Int,
    val snoozeUntil: Long?,
    val skippedDateIso: String?,
    val timerPresetId: Long?,
    val nextTriggerAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
    val taskType: String = "LIFE",
) {
    fun toDomain(): PeriodicAlarm = PeriodicAlarm(
        id = id,
        name = name,
        remark = remark,
        alarmTime = LocalTime.of(alarmTimeHour.coerceIn(0, 23), alarmTimeMinute.coerceIn(0, 59)),
        startDate = runCatching { LocalDate.parse(startDateIso) }.getOrElse { LocalDate.now() },
        intervalDays = intervalDays.coerceAtLeast(1),
        enabled = enabled,
        soundEnabled = soundEnabled,
        vibrationEnabled = vibrationEnabled,
        ringtoneUri = ringtoneUri,
        snoozeMinutes = snoozeMinutes.coerceAtLeast(0),
        snoozeUntil = snoozeUntil,
        skippedDate = skippedDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        timerPresetId = timerPresetId,
        nextTriggerAt = nextTriggerAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        taskType = TaskType.fromName(taskType),
    )

    companion object {
        fun fromDomain(alarm: PeriodicAlarm): PeriodicAlarmEntity = PeriodicAlarmEntity(
            id = alarm.id,
            name = alarm.name,
            remark = alarm.remark,
            alarmTimeHour = alarm.alarmTime.hour,
            alarmTimeMinute = alarm.alarmTime.minute,
            startDateIso = alarm.startDate.toString(),
            intervalDays = alarm.intervalDays.coerceAtLeast(1),
            enabled = alarm.enabled,
            soundEnabled = alarm.soundEnabled,
            vibrationEnabled = alarm.vibrationEnabled,
            ringtoneUri = alarm.ringtoneUri,
            snoozeMinutes = alarm.snoozeMinutes.coerceAtLeast(0),
            snoozeUntil = alarm.snoozeUntil,
            skippedDateIso = alarm.skippedDate?.toString(),
            timerPresetId = alarm.timerPresetId,
            nextTriggerAt = alarm.nextTriggerAt,
            createdAt = alarm.createdAt,
            updatedAt = alarm.updatedAt,
            taskType = alarm.taskType.name,
        )
    }
}
