package com.bittempo.app.domain.timer

import com.bittempo.app.domain.model.TimerCue
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerRunSnapshot
import com.bittempo.app.domain.model.TimerRuntimeState
import java.util.UUID

data class TimerStepResult(
    val state: TimerRuntimeState,
    val cue: TimerCue? = null,
    val phaseChanged: Boolean = false,
)

object TimerEngineMath {

    fun totalWorkSec(workSec: Int, sets: Int): Long = workSec.toLong() * sets.toLong()

    fun totalRestSec(restSec: Int, sets: Int): Long = restSec.toLong() * (sets - 1).coerceAtLeast(0).toLong()

    fun totalDurationSec(prepareSec: Int, workSec: Int, restSec: Int, sets: Int): Long =
        prepareSec.toLong() + totalWorkSec(workSec, sets) + totalRestSec(restSec, sets)

    fun start(
        snapshot: TimerRunSnapshot,
        nowElapsedMs: Long,
        nowWallMs: Long,
        taskId: String = UUID.randomUUID().toString(),
    ): TimerStepResult {
        val initialPhase: TimerPhase
        val initialDurationSec: Int
        val initialCue: TimerCue

        if (snapshot.prepareSec > 0) {
            initialPhase = TimerPhase.PREPARE
            initialDurationSec = snapshot.prepareSec
            initialCue = TimerCue.PREPARE_START
        } else {
            initialPhase = TimerPhase.WORK
            initialDurationSec = snapshot.workSec
            initialCue = TimerCue.WORK_START
        }

        val durationMs = initialDurationSec * 1000L
        // If phase duration is <= 3s, mark that initial second as already cued so the phase-start cue
        // takes priority and we don't overlap with a countdown tick at t = 0.
        val initialMask = if (initialDurationSec in 1..3) (1 shl initialDurationSec) else 0

        val state = TimerRuntimeState(
            taskId = taskId,
            snapshot = snapshot,
            phase = initialPhase,
            pausedFromPhase = null,
            currentSet = 1,
            completedSets = 0,
            phaseDurationMs = durationMs,
            phaseEndElapsedMs = nowElapsedMs + durationMs,
            remainingMs = durationMs,
            cuedCountdownMask = initialMask,
            startedAtWallMs = nowWallMs,
            pausedAtElapsedMs = null,
            accumulatedPauseMs = 0L,
        )
        return TimerStepResult(state = state, cue = initialCue, phaseChanged = true)
    }

    /**
     * Advances running timer state purely from monotonic elapsed time [nowElapsedMs].
     * Guarantees zero cumulative drift and avoids replaying expired cues after lag spikes.
     */
    fun tick(current: TimerRuntimeState, nowElapsedMs: Long): TimerStepResult {
        val snapshot = current.snapshot ?: return TimerStepResult(current)
        if (!current.phase.isRunning) {
            return TimerStepResult(current)
        }

        var phase = current.phase
        var currentSet = current.currentSet
        var completedSets = current.completedSets
        var phaseDurationMs = current.phaseDurationMs
        var phaseEndElapsedMs = current.phaseEndElapsedMs
        var cuedMask = current.cuedCountdownMask
        var latestTransitionCue: TimerCue? = null
        var phaseChanged = false

        while (phase.isRunning && nowElapsedMs >= phaseEndElapsedMs) {
            phaseChanged = true
            when (phase) {
                TimerPhase.PREPARE -> {
                    phase = TimerPhase.WORK
                    currentSet = 1
                    phaseDurationMs = snapshot.workSec * 1000L
                    phaseEndElapsedMs += phaseDurationMs
                    latestTransitionCue = TimerCue.WORK_START
                }
                TimerPhase.WORK -> {
                    completedSets = currentSet
                    if (currentSet >= snapshot.sets) {
                        phase = TimerPhase.FINISHED
                        phaseDurationMs = 0L
                        phaseEndElapsedMs = nowElapsedMs
                        latestTransitionCue = TimerCue.FINISHED
                    } else if (snapshot.restSec > 0) {
                        phase = TimerPhase.REST
                        phaseDurationMs = snapshot.restSec * 1000L
                        phaseEndElapsedMs += phaseDurationMs
                        latestTransitionCue = TimerCue.REST_START
                    } else {
                        currentSet += 1
                        phase = TimerPhase.WORK
                        phaseDurationMs = snapshot.workSec * 1000L
                        phaseEndElapsedMs += phaseDurationMs
                        latestTransitionCue = TimerCue.WORK_START
                    }
                }
                TimerPhase.REST -> {
                    currentSet += 1
                    phase = TimerPhase.WORK
                    phaseDurationMs = snapshot.workSec * 1000L
                    phaseEndElapsedMs += phaseDurationMs
                    latestTransitionCue = TimerCue.WORK_START
                }
                else -> break
            }
            cuedMask = 0
        }

        val remainingMs = if (phase.isRunning) {
            (phaseEndElapsedMs - nowElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }

        var emittedCue: TimerCue? = latestTransitionCue

        if (phase.isRunning) {
            val displaySec = displaySeconds(remainingMs)
            if (phaseChanged) {
                // Suppress overlapping countdown tick at the exact instant of a phase change.
                // Also mark any seconds strictly higher than current displaySec as passed (lag catch-up).
                for (s in 3 downTo displaySec) {
                    if (s in 1..3) cuedMask = cuedMask or (1 shl s)
                }
            } else if (snapshot.countdownEnabled && displaySec in 1..3) {
                val bit = 1 shl displaySec
                if ((cuedMask and bit) == 0) {
                    // Mark this second (and any skipped higher countdown seconds) as cued
                    for (s in 3 downTo displaySec) {
                        cuedMask = cuedMask or (1 shl s)
                    }
                    emittedCue = TimerCue.COUNTDOWN_TICK
                }
            }
        }

        val nextState = current.copy(
            phase = phase,
            currentSet = currentSet,
            completedSets = completedSets,
            phaseDurationMs = phaseDurationMs,
            phaseEndElapsedMs = phaseEndElapsedMs,
            remainingMs = remainingMs,
            cuedCountdownMask = cuedMask,
        )
        return TimerStepResult(state = nextState, cue = emittedCue, phaseChanged = phaseChanged)
    }

    fun pause(current: TimerRuntimeState, nowElapsedMs: Long): TimerStepResult {
        if (!current.phase.isRunning) return TimerStepResult(current)
        // Settle exact progress up to the moment of pausing
        val settled = tick(current, nowElapsedMs)
        if (!settled.state.phase.isRunning) {
            return settled
        }
        val remaining = (settled.state.phaseEndElapsedMs - nowElapsedMs).coerceAtLeast(1L)
        val pausedState = settled.state.copy(
            phase = TimerPhase.PAUSED,
            pausedFromPhase = settled.state.phase,
            remainingMs = remaining,
            pausedAtElapsedMs = nowElapsedMs,
        )
        return TimerStepResult(state = pausedState, cue = TimerCue.PAUSE_RESUME, phaseChanged = true)
    }

    fun resume(current: TimerRuntimeState, nowElapsedMs: Long): TimerStepResult {
        if (current.phase != TimerPhase.PAUSED) return TimerStepResult(current)
        val resumePhase = current.pausedFromPhase ?: return TimerStepResult(current)
        val pauseDelta = current.pausedAtElapsedMs?.let { (nowElapsedMs - it).coerceAtLeast(0L) } ?: 0L
        val resumedState = current.copy(
            phase = resumePhase,
            pausedFromPhase = null,
            phaseEndElapsedMs = nowElapsedMs + current.remainingMs,
            pausedAtElapsedMs = null,
            accumulatedPauseMs = current.accumulatedPauseMs + pauseDelta,
        )
        return TimerStepResult(state = resumedState, cue = TimerCue.PAUSE_RESUME, phaseChanged = true)
    }

    /**
     * Rounds remaining milliseconds up to whole display seconds so a 30s phase shows
     * 00:30 at start and transitions cleanly through 00:03 -> 00:02 -> 00:01 -> next phase.
     */
    fun displaySeconds(remainingMs: Long): Int {
        if (remainingMs <= 0L) return 0
        return ((remainingMs + 999L) / 1000L).toInt()
    }

    /**
     * Computes exact remaining total milliseconds for the entire preset.
     */
    fun totalRemainingMs(state: TimerRuntimeState): Long {
        val snapshot = state.snapshot ?: return 0L
        val activePhase = state.effectivePhase
        val currentRemaining = state.remainingMs.coerceAtLeast(0L)
        return when (activePhase) {
            TimerPhase.PREPARE -> {
                currentRemaining + (snapshot.totalWorkSec + snapshot.totalRestSec) * 1000L
            }
            TimerPhase.WORK -> {
                val futureSets = (snapshot.sets - state.currentSet).coerceAtLeast(0).toLong()
                val futureWork = futureSets * snapshot.workSec * 1000L
                val futureRest = futureSets * snapshot.restSec * 1000L
                currentRemaining + futureWork + futureRest
            }
            TimerPhase.REST -> {
                val remainingSets = (snapshot.sets - state.currentSet).coerceAtLeast(0).toLong()
                val futureWork = remainingSets * snapshot.workSec * 1000L
                val futureRest = (remainingSets - 1L).coerceAtLeast(0L) * snapshot.restSec * 1000L
                currentRemaining + futureWork + futureRest
            }
            TimerPhase.IDLE, TimerPhase.PAUSED, TimerPhase.FINISHED -> 0L
        }
    }

    fun nextPhaseLabel(state: TimerRuntimeState): String {
        val snapshot = state.snapshot ?: return ""
        return when (state.effectivePhase) {
            TimerPhase.PREPARE -> "即将开始第 1 组 · 动作 ${formatDurationChinese(snapshot.workSec.toLong())}"
            TimerPhase.WORK -> {
                if (state.currentSet >= snapshot.sets) {
                    "最后一组 · 即将完成"
                } else if (snapshot.restSec > 0) {
                    "接下来休息 ${formatDurationChinese(snapshot.restSec.toLong())}"
                } else {
                    "接下来第 ${state.currentSet + 1} 组 · 动作 ${formatDurationChinese(snapshot.workSec.toLong())}"
                }
            }
            TimerPhase.REST -> "接下来第 ${state.currentSet + 1} 组 · 动作 ${formatDurationChinese(snapshot.workSec.toLong())}"
            TimerPhase.FINISHED -> "全部完成"
            else -> ""
        }
    }

    fun formatClock(totalSeconds: Long): String {
        val clamped = totalSeconds.coerceAtLeast(0L)
        val hours = clamped / 3600L
        val minutes = (clamped % 3600L) / 60L
        val seconds = clamped % 60L
        return if (hours > 0L) {
            String.format("%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    fun formatDurationChinese(totalSeconds: Long): String {
        val clamped = totalSeconds.coerceAtLeast(0L)
        val hours = clamped / 3600L
        val minutes = (clamped % 3600L) / 60L
        val seconds = clamped % 60L
        return buildString {
            if (hours > 0L) append("${hours} 小时 ")
            if (minutes > 0L) append("${minutes} 分钟 ")
            if (seconds > 0L || isEmpty()) append("${seconds} 秒")
        }.trim()
    }
}
