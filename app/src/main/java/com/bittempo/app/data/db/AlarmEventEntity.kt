package com.bittempo.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bittempo.app.domain.model.AlarmEvent
import com.bittempo.app.domain.model.AlarmEventStatus
import com.bittempo.app.domain.model.TaskType
import java.time.LocalDate

@Entity(
    tableName = "alarm_events",
    indices = [
        Index(value = ["eventKey"], unique = true),
        Index(value = ["dateIso"]),
        Index(value = ["alarmId"]),
    ],
)
data class AlarmEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val eventKey: String,
    val alarmId: Long?,
    val presetId: Long?,
    val alarmName: String,
    val taskType: String,
    val status: String,
    val isSnooze: Boolean,
    val scheduledDateIso: String,
    val scheduledAtWallMs: Long,
    val occurredAtWallMs: Long,
    val dateIso: String,
    val intervalDays: Int,
) {
    fun toDomain(): AlarmEvent = AlarmEvent(
        id = id,
        eventKey = eventKey,
        alarmId = alarmId,
        presetId = presetId,
        alarmName = alarmName,
        taskType = TaskType.fromName(taskType),
        status = AlarmEventStatus.fromName(status),
        isSnooze = isSnooze,
        scheduledDate = runCatching { LocalDate.parse(scheduledDateIso) }.getOrElse { LocalDate.now() },
        scheduledAtWallMs = scheduledAtWallMs,
        occurredAtWallMs = occurredAtWallMs,
        date = runCatching { LocalDate.parse(dateIso) }.getOrElse { LocalDate.now() },
        intervalDays = intervalDays.coerceAtLeast(1),
    )

    companion object {
        fun fromDomain(event: AlarmEvent): AlarmEventEntity = AlarmEventEntity(
            id = event.id,
            eventKey = event.eventKey,
            alarmId = event.alarmId,
            presetId = event.presetId,
            alarmName = event.alarmName,
            taskType = event.taskType.name,
            status = event.status.name,
            isSnooze = event.isSnooze,
            scheduledDateIso = event.scheduledDate.toString(),
            scheduledAtWallMs = event.scheduledAtWallMs,
            occurredAtWallMs = event.occurredAtWallMs,
            dateIso = event.date.toString(),
            intervalDays = event.intervalDays.coerceAtLeast(1),
        )
    }
}
