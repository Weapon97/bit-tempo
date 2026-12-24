package com.bittempo.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bittempo.app.domain.model.LifeTimerLog
import java.time.LocalDate

@Entity(
    tableName = "life_timer_logs",
    indices = [
        Index(value = ["runTaskId"], unique = true),
        Index(value = ["dateIso"]),
        Index(value = ["presetId"]),
    ],
)
data class LifeTimerLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val runTaskId: String,
    val presetId: Long?,
    val presetName: String,
    val sourceAlarmId: Long?,
    val dateIso: String,
    val completedAtWallMs: Long,
    val totalDurationSec: Long,
    val completedSets: Int,
) {
    fun toDomain(): LifeTimerLog = LifeTimerLog(
        id = id,
        runTaskId = runTaskId,
        presetId = presetId,
        presetName = presetName,
        sourceAlarmId = sourceAlarmId,
        date = runCatching { LocalDate.parse(dateIso) }.getOrElse { LocalDate.now() },
        completedAtWallMs = completedAtWallMs,
        totalDurationSec = totalDurationSec.coerceAtLeast(0L),
        completedSets = completedSets.coerceAtLeast(1),
    )

    companion object {
        fun fromDomain(log: LifeTimerLog): LifeTimerLogEntity = LifeTimerLogEntity(
            id = log.id,
            runTaskId = log.runTaskId,
            presetId = log.presetId,
            presetName = log.presetName,
            sourceAlarmId = log.sourceAlarmId,
            dateIso = log.date.toString(),
            completedAtWallMs = log.completedAtWallMs,
            totalDurationSec = log.totalDurationSec.coerceAtLeast(0L),
            completedSets = log.completedSets.coerceAtLeast(1),
        )
    }
}
