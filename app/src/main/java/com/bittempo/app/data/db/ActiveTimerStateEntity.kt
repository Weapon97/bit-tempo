package com.bittempo.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TempoConfig
import com.bittempo.app.domain.model.TempoCueMode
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
    val taskType: String = "LIFE",
    val exerciseMode: String = "TIME",
    val targetReps: Int = 5,
    val repPrepSec: Int = 2,
    val repActionSec: Int = 4,
    val tempoCueMode: String = "BEEP",
    val progressionStep: Int = 5,
    val maxTargetValue: Int? = null,
    val lastTempoBeatKey: Int = -1,
    val completedRepsSerialized: String = "",
    val tempoEnabled: Boolean = true,
    val phaseStartElapsedMs: Long = 0L,
    val phaseStartWallMs: Long = 0L,
    val elapsedInPhaseMs: Long = 0L,
    val accumulatedActualWorkMs: Long = 0L,
    val workLabel: String = "动作",
    val restLabel: String = "休息",
    val cooldownSec: Int = 0,
    val voiceAnnounceEnabled: Boolean = false,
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
            taskType = TaskType.fromName(taskType),
            exerciseMode = ExerciseMode.fromName(exerciseMode),
            targetReps = targetReps.coerceIn(1, 200),
            tempoConfig = TempoConfig(
                repPrepSec = repPrepSec.coerceIn(0, 30),
                repActionSec = repActionSec.coerceIn(1, 60),
            ),
            tempoCueMode = TempoCueMode.fromName(tempoCueMode),
            progressionStep = progressionStep.coerceIn(1, 300),
            maxTargetValue = maxTargetValue?.takeIf { it >= 1 },
            tempoEnabled = tempoEnabled,
            workLabel = workLabel.trim().ifEmpty { "动作" }.take(10),
            restLabel = restLabel.trim().ifEmpty { "休息" }.take(10),
            cooldownSec = cooldownSec.coerceIn(0, 3600),
            voiceAnnounceEnabled = voiceAnnounceEnabled,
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
        lastTempoBeatKey = lastTempoBeatKey,
        completedRepsBySet = deserializeReps(completedRepsSerialized),
        phaseStartElapsedMs = phaseStartElapsedMs,
        elapsedInPhaseMs = elapsedInPhaseMs,
        accumulatedActualWorkMs = accumulatedActualWorkMs,
    )

    companion object {
        private fun serializeReps(map: Map<Int, Int>): String =
            map.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" }

        private fun deserializeReps(raw: String): Map<Int, Int> {
            if (raw.isBlank()) return emptyMap()
            return raw.split(",").mapNotNull { entry ->
                val parts = entry.split(":")
                if (parts.size != 2) return@mapNotNull null
                val setIdx = parts[0].toIntOrNull() ?: return@mapNotNull null
                val reps = parts[1].toIntOrNull() ?: return@mapNotNull null
                setIdx to reps
            }.toMap()
        }

        fun fromRuntimeState(state: TimerRuntimeState, nowElapsedMs: Long, nowWallMs: Long): ActiveTimerStateEntity? {
            val snap = state.snapshot ?: return null
            if (!state.phase.isActiveTask) return null
            val endWall = if (state.phase.isRunning) {
                nowWallMs + (state.phaseEndElapsedMs - nowElapsedMs).coerceAtLeast(0L)
            } else {
                nowWallMs + state.remainingMs.coerceAtLeast(0L)
            }
            val startWall = if (state.phase.isRunning && state.phase == TimerPhase.WORK && snap.isFreeRepsMode) {
                nowWallMs - state.elapsedInPhaseMs.coerceAtLeast(0L)
            } else {
                nowWallMs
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
                taskType = snap.taskType.name,
                exerciseMode = snap.exerciseMode.name,
                targetReps = snap.targetReps.coerceIn(1, 200),
                repPrepSec = snap.tempoConfig.repPrepSec.coerceIn(0, 30),
                repActionSec = snap.tempoConfig.repActionSec.coerceIn(1, 60),
                tempoCueMode = snap.tempoCueMode.name,
                progressionStep = snap.progressionStep.coerceIn(1, 300),
                maxTargetValue = snap.maxTargetValue?.takeIf { it >= 1 },
                lastTempoBeatKey = state.lastTempoBeatKey,
                completedRepsSerialized = serializeReps(state.completedRepsBySet),
                tempoEnabled = snap.tempoEnabled,
                phaseStartElapsedMs = state.phaseStartElapsedMs,
                phaseStartWallMs = startWall,
                elapsedInPhaseMs = state.elapsedInPhaseMs,
                accumulatedActualWorkMs = state.accumulatedActualWorkMs,
                workLabel = snap.workLabel.trim().ifEmpty { "动作" }.take(10),
                restLabel = snap.restLabel.trim().ifEmpty { "休息" }.take(10),
                cooldownSec = snap.cooldownSec.coerceIn(0, 3600),
                voiceAnnounceEnabled = snap.voiceAnnounceEnabled,
            )
        }
    }
}
