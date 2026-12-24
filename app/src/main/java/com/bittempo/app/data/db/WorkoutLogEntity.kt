package com.bittempo.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bittempo.app.domain.model.DurationSource
import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.WorkoutFeedback
import com.bittempo.app.domain.model.WorkoutLog
import java.time.LocalDate

@Entity(
    tableName = "workout_logs",
    indices = [Index("dateIso"), Index("presetId")],
)
data class WorkoutLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val presetId: Long?,
    val presetName: String,
    val dateIso: String,
    val completedAtWallMs: Long,
    val exerciseMode: String,
    val completedSets: Int,
    val targetValue: Int,
    val actualTotalReps: Int?,
    val totalDurationSec: Long,
    val feedback: String?,
    val isManual: Boolean,
    val durationSource: String = DurationSource.MEASURED.name,
    val hasRecordedTime: Boolean = true,
) {
    fun toDomain(): WorkoutLog = WorkoutLog(
        id = id,
        presetId = presetId,
        presetName = presetName,
        date = runCatching { LocalDate.parse(dateIso) }.getOrElse { LocalDate.now() },
        completedAtWallMs = completedAtWallMs,
        exerciseMode = ExerciseMode.fromName(exerciseMode),
        completedSets = completedSets.coerceAtLeast(1),
        targetValue = targetValue.coerceAtLeast(1),
        actualTotalReps = actualTotalReps,
        totalDurationSec = totalDurationSec.coerceAtLeast(0L),
        feedback = feedback?.let { raw ->
            runCatching { WorkoutFeedback.valueOf(raw) }.getOrNull()
        },
        isManual = isManual,
        durationSource = DurationSource.fromName(durationSource),
        hasRecordedTime = hasRecordedTime,
    )

    companion object {
        fun fromDomain(log: WorkoutLog): WorkoutLogEntity = WorkoutLogEntity(
            id = log.id,
            presetId = log.presetId,
            presetName = log.presetName,
            dateIso = log.date.toString(),
            completedAtWallMs = log.completedAtWallMs,
            exerciseMode = log.exerciseMode.name,
            completedSets = log.completedSets.coerceAtLeast(1),
            targetValue = log.targetValue.coerceAtLeast(1),
            actualTotalReps = log.actualTotalReps,
            totalDurationSec = log.totalDurationSec.coerceAtLeast(0L),
            feedback = log.feedback?.name,
            isManual = log.isManual,
            durationSource = log.durationSource.name,
            hasRecordedTime = log.hasRecordedTime,
        )
    }
}
