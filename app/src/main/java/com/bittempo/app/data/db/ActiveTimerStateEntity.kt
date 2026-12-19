package com.bittempo.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerRunSnapshot
import com.bittempo.app.domain.model.TimerRuntimeState

@Entity(tableName = "active_timer_state")
data class ActiveTimerStateEntity(
    @PrimaryKey val singletonId: Int = 1,
    val taskId: String,
    val presetId: Long,
    val presetName: String,
    val sourceAlarmId: Long?,
    val prepareSec: Int,
    val workSec: Int,
    val restSec: Int,
    val sets: Int,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val countdownEnabled: Boolean,
    val keepScreenOn: Boolean,
    val phase: String,
    val pausedFromPhase: String?,
    val currentSet: Int,
    val completedSets: Int,
    val phaseDurationMs: Long,
    val phaseEndElapsedMs: Long,
    val phaseEndWallMs: Long,
    val remainingMs: Long,
    val cuedCountdownMask: Int,
    val startedAtWallMs: Long,
    val accumulatedPauseMs: Long,
) {
    fun toRuntimeState(): TimerRuntimeState = TimerRuntimeState(
        taskId = taskId,
        snapshot = TimerRunSnapshot(
            presetId = presetId,
            presetName = presetName,
            sourceAlarmId = sourceAlarmId,
            prepareSec = prepareSec,
            workSec = workSec,
            restSec = restSec,
            sets = sets,
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled,
            countdownEnabled = countdownEnabled,
            keepScreenOn = keepScreenOn,
        ),
        phase = runCatching { TimerPhase.valueOf(phase) }.getOrElse { TimerPhase.IDLE },
        pausedFromPhase = pausedFromPhase?.let { runCatching { TimerPhase.valueOf(it) }.getOrNull() },
        currentSet = currentSet,
        completedSets = completedSets,
        phaseDurationMs = phaseDurationMs,
        phaseEndElapsedMs = phaseEndElapsedMs,
        remainingMs = remainingMs,
        cuedCountdownMask = cuedCountdownMask,
        startedAtWallMs = startedAtWallMs,
        pausedAtElapsedMs = null,
        accumulatedPauseMs = accumulatedPauseMs,
    )

    companion object {
        fun fromRuntimeState(state: TimerRuntimeState, nowElapsedMs: Long, nowWallMs: Long): ActiveTimerStateEntity? {
            val snap = state.snapshot ?: return null
            if (!state.phase.isActiveTask) return null
            val endWall = if (state.phase.isRunning) {
                nowWallMs + (state.phaseEndElapsedMs - nowElapsedMs).coerceAtLeast(0L)
            } else {
                nowWallMs + state.remainingMs.coerceAtLeast(0L)
            }
            return ActiveTimerStateEntity(
                singletonId = 1,
                taskId = state.taskId,
                presetId = snap.presetId,
                presetName = snap.presetName,
                sourceAlarmId = snap.sourceAlarmId,
                prepareSec = snap.prepareSec,
                workSec = snap.workSec,
                restSec = snap.restSec,
                sets = snap.sets,
                soundEnabled = snap.soundEnabled,
                vibrationEnabled = snap.vibrationEnabled,
                countdownEnabled = snap.countdownEnabled,
                keepScreenOn = snap.keepScreenOn,
                phase = state.phase.name,
                pausedFromPhase = state.pausedFromPhase?.name,
                currentSet = state.currentSet,
                completedSets = state.completedSets,
                phaseDurationMs = state.phaseDurationMs,
                phaseEndElapsedMs = state.phaseEndElapsedMs,
                phaseEndWallMs = endWall,
                remainingMs = state.remainingMs,
                cuedCountdownMask = state.cuedCountdownMask,
                startedAtWallMs = state.startedAtWallMs,
                accumulatedPauseMs = state.accumulatedPauseMs,
            )
        }
    }
}
