package com.bittempo.app.domain.workout

import com.bittempo.app.domain.model.DurationSource
import com.bittempo.app.domain.model.LifeTimerLog
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.model.WorkoutLog
import com.bittempo.app.domain.timer.TimerEngineMath
import java.time.Instant
import java.time.ZoneId

val TimerRuntimeState.actualTotalReps: Int?
    get() {
        val run = snapshot?.takeIf { it.isRepsMode } ?: return null
        return (1..run.sets).sumOf { completedRepsBySet[it] ?: run.targetReps }
    }

/** Record the run as it finished, independent of when the results screen is visited. */
fun TimerRuntimeState.completedWorkout(
    finishedAt: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): WorkoutLog? {
    val run = snapshot ?: return null
    if (!run.isWorkout || phase != TimerPhase.FINISHED) return null
    val duration = TimerEngineMath.actualTotalDurationSec(this)
    return WorkoutLog(
        presetId = run.presetId.takeIf { it > 0 },
        presetName = run.presetName,
        date = Instant.ofEpochMilli(finishedAt).atZone(zone).toLocalDate(),
        completedAtWallMs = finishedAt,
        exerciseMode = run.exerciseMode,
        completedSets = completedSets,
        targetValue = if (run.isRepsMode) run.targetReps else run.workSec,
        actualTotalReps = actualTotalReps,
        totalDurationSec = duration,
        durationSource = if (duration > 0L) DurationSource.MEASURED else DurationSource.UNKNOWN,
        hasRecordedTime = true,
    )
}

/** Record a normal life-timer completion for the unified calendar, never mixed into workout_logs. */
fun TimerRuntimeState.completedLifeTimer(
    finishedAt: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): LifeTimerLog? {
    val run = snapshot ?: return null
    if (run.isWorkout || phase != TimerPhase.FINISHED) return null
    val runKey = taskId.ifBlank { "life-${run.presetId}-$finishedAt" }
    return LifeTimerLog(
        runTaskId = runKey,
        presetId = run.presetId.takeIf { it > 0L },
        presetName = run.presetName,
        sourceAlarmId = run.sourceAlarmId,
        date = Instant.ofEpochMilli(finishedAt).atZone(zone).toLocalDate(),
        completedAtWallMs = finishedAt,
        totalDurationSec = TimerEngineMath.actualTotalDurationSec(this),
        completedSets = completedSets.coerceAtLeast(1),
    )
}
