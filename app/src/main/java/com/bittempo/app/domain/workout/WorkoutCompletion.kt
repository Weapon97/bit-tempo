package com.bittempo.app.domain.workout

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
    return WorkoutLog(
        presetId = run.presetId.takeIf { it > 0 },
        presetName = run.presetName,
        date = Instant.ofEpochMilli(finishedAt).atZone(zone).toLocalDate(),
        completedAtWallMs = finishedAt,
        exerciseMode = run.exerciseMode,
        completedSets = completedSets,
        targetValue = if (run.isRepsMode) run.targetReps else run.workSec,
        actualTotalReps = actualTotalReps,
        totalDurationSec = TimerEngineMath.actualTotalDurationSec(this),
    )
}
