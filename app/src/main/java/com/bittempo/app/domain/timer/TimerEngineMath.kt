package com.bittempo.app.domain.timer

import com.bittempo.app.domain.model.TempoCueMode
import com.bittempo.app.domain.model.TempoRepProgress
import com.bittempo.app.domain.model.TempoSubPhase
import com.bittempo.app.domain.model.TimerCue
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerRunSnapshot
import com.bittempo.app.domain.model.TimerRuntimeState
import java.util.UUID

data class TimerStepResult(
    val state: TimerRuntimeState,
    val cue: TimerCue? = null,
    val phaseChanged: Boolean = false,
    val tempoSpeech: String? = null,
)

object TimerEngineMath {

    fun totalWorkSec(workSec: Int, sets: Int): Long = workSec.toLong() * sets.toLong()

    fun totalRestSec(restSec: Int, sets: Int): Long = restSec.toLong() * (sets - 1).coerceAtLeast(0).toLong()

    fun totalDurationSec(prepareSec: Int, workSec: Int, restSec: Int, sets: Int, cooldownSec: Int = 0): Long =
        prepareSec.toLong() + totalWorkSec(workSec, sets) + totalRestSec(restSec, sets) + cooldownSec.toLong()

    private fun buildPhaseSpeech(
        snapshot: TimerRunSnapshot,
        cue: TimerCue,
        currentSet: Int,
    ): String? {
        if (!snapshot.voiceAnnounceEnabled) return null
        return when (cue) {
            TimerCue.PREPARE_START -> {
                val dur = formatDurationChinese(snapshot.prepareSec.toLong())
                if (snapshot.prepareSec >= 60) "热身准备，$dur" else "准备，$dur"
            }
            TimerCue.WORK_START -> {
                when {
                    snapshot.isFreeRepsMode -> "第${currentSet}组，${snapshot.effectiveWorkLabel}，目标${snapshot.targetReps}次"
                    snapshot.isTempoRepsMode -> {
                        if (snapshot.tempoCueMode == TempoCueMode.VOICE) null
                        else "第${currentSet}组，${snapshot.effectiveWorkLabel}"
                    }
                    else -> {
                        val dur = formatDurationChinese(snapshot.workSec.toLong())
                        when {
                            snapshot.sets == 1 -> "开始${snapshot.effectiveWorkLabel}，$dur"
                            currentSet == snapshot.sets -> "最后一组，${snapshot.effectiveWorkLabel}，$dur"
                            else -> "第${currentSet}组，${snapshot.effectiveWorkLabel}，$dur"
                        }
                    }
                }
            }
            TimerCue.REST_START -> "${snapshot.effectiveRestLabel}，${formatDurationChinese(snapshot.restSec.toLong())}"
            TimerCue.COOLDOWN_START -> "开始放松，${formatDurationChinese(snapshot.cooldownSec.toLong())}"
            TimerCue.FINISHED -> "训练完成，干得漂亮"
            else -> null
        }
    }

    fun start(
        snapshot: TimerRunSnapshot,
        nowElapsedMs: Long,
        nowWallMs: Long,
        taskId: String = UUID.randomUUID().toString(),
    ): TimerStepResult {
        val initialPhase: TimerPhase
        val initialDurationSec: Int
        val initialCue: TimerCue
        var initialTempoBeatKey = -1
        var initialSpeech: String? = null

        if (snapshot.prepareSec > 0) {
            initialPhase = TimerPhase.PREPARE
            initialDurationSec = snapshot.prepareSec
            initialCue = TimerCue.PREPARE_START
        } else {
            initialPhase = TimerPhase.WORK
            initialDurationSec = snapshot.effectiveWorkSec
            initialCue = TimerCue.WORK_START
            if (snapshot.isTempoRepsMode) {
                initialTempoBeatKey = 0
                if (snapshot.tempoCueMode == TempoCueMode.VOICE) {
                    initialSpeech = if (snapshot.tempoConfig.repPrepSec > 0) "第1次，准备" else "${snapshot.tempoConfig.repActionSec}"
                }
            }
        }
        if (initialSpeech == null) {
            initialSpeech = buildPhaseSpeech(snapshot, initialCue, currentSet = 1)
        }

        val isFreeRepsStart = initialPhase == TimerPhase.WORK && snapshot.isFreeRepsMode
        val durationMs = if (isFreeRepsStart) 0L else initialDurationSec * 1000L
        val endElapsedMs = if (isFreeRepsStart) 0L else nowElapsedMs + durationMs
        // If phase duration is <= 3s, mark that initial second as already cued so the phase-start cue
        // takes priority and we don't overlap with a countdown tick at t = 0.
        val initialMask = if (!isFreeRepsStart && initialDurationSec in 1..3) (1 shl initialDurationSec) else 0

        val state = TimerRuntimeState(
            taskId = taskId,
            snapshot = snapshot,
            phase = initialPhase,
            pausedFromPhase = null,
            currentSet = 1,
            completedSets = 0,
            phaseDurationMs = durationMs,
            phaseEndElapsedMs = endElapsedMs,
            remainingMs = durationMs,
            cuedCountdownMask = initialMask,
            startedAtWallMs = nowWallMs,
            pausedAtElapsedMs = null,
            accumulatedPauseMs = 0L,
            lastTempoBeatKey = initialTempoBeatKey,
            completedRepsBySet = emptyMap(),
            phaseStartElapsedMs = nowElapsedMs,
            elapsedInPhaseMs = 0L,
            accumulatedActualWorkMs = 0L,
        )
        return TimerStepResult(
            state = state,
            cue = initialCue,
            phaseChanged = true,
            tempoSpeech = initialSpeech,
        )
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

        // Free-reps WORK is open-ended count-up: never auto-completes on tick.
        if (current.phase == TimerPhase.WORK && snapshot.isFreeRepsMode) {
            val elapsed = (nowElapsedMs - current.phaseStartElapsedMs).coerceAtLeast(0L)
            return TimerStepResult(
                state = current.copy(elapsedInPhaseMs = elapsed, remainingMs = 0L),
                cue = null,
                phaseChanged = false,
            )
        }

        var phase = current.phase
        var currentSet = current.currentSet
        var completedSets = current.completedSets
        var phaseDurationMs = current.phaseDurationMs
        var phaseStartElapsedMs = current.phaseStartElapsedMs
        var phaseEndElapsedMs = current.phaseEndElapsedMs
        var cuedMask = current.cuedCountdownMask
        var lastTempoBeatKey = current.lastTempoBeatKey
        var completedRepsBySet = current.completedRepsBySet
        var latestTransitionCue: TimerCue? = null
        var emittedSpeech: String? = null
        var phaseChanged = false

        while (phase.isRunning && !(phase == TimerPhase.WORK && snapshot.isFreeRepsMode) && nowElapsedMs >= phaseEndElapsedMs) {
            phaseChanged = true
            when (phase) {
                TimerPhase.PREPARE -> {
                    phase = TimerPhase.WORK
                    currentSet = 1
                    phaseStartElapsedMs = phaseEndElapsedMs
                    if (snapshot.isFreeRepsMode) {
                        phaseDurationMs = 0L
                        phaseEndElapsedMs = 0L
                        lastTempoBeatKey = -1
                        emittedSpeech = null
                    } else {
                        phaseDurationMs = snapshot.effectiveWorkSec * 1000L
                        phaseEndElapsedMs += phaseDurationMs
                        lastTempoBeatKey = if (snapshot.isTempoRepsMode) 0 else -1
                        emittedSpeech = if (snapshot.isTempoRepsMode && snapshot.tempoCueMode == TempoCueMode.VOICE) {
                            if (snapshot.tempoConfig.repPrepSec > 0) "第1次，准备" else "${snapshot.tempoConfig.repActionSec}"
                        } else null
                    }
                    latestTransitionCue = TimerCue.WORK_START
                    if (emittedSpeech == null) {
                        emittedSpeech = buildPhaseSpeech(snapshot, TimerCue.WORK_START, currentSet)
                    }
                }
                TimerPhase.WORK -> {
                    val finishedSet = currentSet
                    completedSets = finishedSet
                    if (snapshot.isRepsMode && !completedRepsBySet.containsKey(finishedSet)) {
                        completedRepsBySet = completedRepsBySet + (finishedSet to snapshot.targetReps)
                    }
                    if (finishedSet >= snapshot.sets) {
                        if (snapshot.cooldownSec > 0) {
                            phase = TimerPhase.COOLDOWN
                            phaseStartElapsedMs = phaseEndElapsedMs
                            phaseDurationMs = snapshot.cooldownSec * 1000L
                            phaseEndElapsedMs += phaseDurationMs
                            latestTransitionCue = TimerCue.COOLDOWN_START
                            lastTempoBeatKey = -1
                            emittedSpeech = buildPhaseSpeech(snapshot, TimerCue.COOLDOWN_START, currentSet)
                        } else {
                            phase = TimerPhase.FINISHED
                            phaseDurationMs = 0L
                            phaseStartElapsedMs = nowElapsedMs
                            phaseEndElapsedMs = nowElapsedMs
                            latestTransitionCue = TimerCue.FINISHED
                            lastTempoBeatKey = -1
                            emittedSpeech = buildPhaseSpeech(snapshot, TimerCue.FINISHED, currentSet)
                        }
                    } else if (snapshot.restSec > 0) {
                        phase = TimerPhase.REST
                        phaseStartElapsedMs = phaseEndElapsedMs
                        phaseDurationMs = snapshot.restSec * 1000L
                        phaseEndElapsedMs += phaseDurationMs
                        latestTransitionCue = TimerCue.REST_START
                        lastTempoBeatKey = -1
                        emittedSpeech = buildPhaseSpeech(snapshot, TimerCue.REST_START, currentSet)
                    } else {
                        currentSet += 1
                        phase = TimerPhase.WORK
                        phaseStartElapsedMs = phaseEndElapsedMs
                        phaseDurationMs = snapshot.effectiveWorkSec * 1000L
                        phaseEndElapsedMs += phaseDurationMs
                        latestTransitionCue = TimerCue.WORK_START
                        lastTempoBeatKey = if (snapshot.isTempoRepsMode) 0 else -1
                        emittedSpeech = if (snapshot.isTempoRepsMode && snapshot.tempoCueMode == TempoCueMode.VOICE) {
                            if (snapshot.tempoConfig.repPrepSec > 0) "第1次，准备" else "${snapshot.tempoConfig.repActionSec}"
                        } else {
                            buildPhaseSpeech(snapshot, TimerCue.WORK_START, currentSet)
                        }
                    }
                }
                TimerPhase.REST -> {
                    currentSet += 1
                    phase = TimerPhase.WORK
                    phaseStartElapsedMs = phaseEndElapsedMs
                    if (snapshot.isFreeRepsMode) {
                        phaseDurationMs = 0L
                        phaseEndElapsedMs = 0L
                        lastTempoBeatKey = -1
                        emittedSpeech = null
                    } else {
                        phaseDurationMs = snapshot.effectiveWorkSec * 1000L
                        phaseEndElapsedMs += phaseDurationMs
                        lastTempoBeatKey = if (snapshot.isTempoRepsMode) 0 else -1
                        emittedSpeech = if (snapshot.isTempoRepsMode && snapshot.tempoCueMode == TempoCueMode.VOICE) {
                            if (snapshot.tempoConfig.repPrepSec > 0) "第1次，准备" else "${snapshot.tempoConfig.repActionSec}"
                        } else null
                    }
                    latestTransitionCue = TimerCue.WORK_START
                    if (emittedSpeech == null) {
                        emittedSpeech = buildPhaseSpeech(snapshot, TimerCue.WORK_START, currentSet)
                    }
                }
                TimerPhase.COOLDOWN -> {
                    phase = TimerPhase.FINISHED
                    phaseDurationMs = 0L
                    phaseStartElapsedMs = nowElapsedMs
                    phaseEndElapsedMs = nowElapsedMs
                    latestTransitionCue = TimerCue.FINISHED
                    lastTempoBeatKey = -1
                    emittedSpeech = buildPhaseSpeech(snapshot, TimerCue.FINISHED, currentSet)
                }
                else -> break
            }
            cuedMask = 0
        }

        val isFreeRepsWorkNow = phase == TimerPhase.WORK && snapshot.isFreeRepsMode
        val remainingMs = if (phase.isRunning && !isFreeRepsWorkNow) {
            (phaseEndElapsedMs - nowElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val elapsedInPhaseMs = if (isFreeRepsWorkNow) {
            (nowElapsedMs - phaseStartElapsedMs).coerceAtLeast(0L)
        } else if (phase.isRunning) {
            (phaseDurationMs - remainingMs).coerceAtLeast(0L)
        } else {
            0L
        }

        var emittedCue: TimerCue? = latestTransitionCue

        if (phase.isRunning && !isFreeRepsWorkNow) {
            val isTempoRepsWork = phase == TimerPhase.WORK && snapshot.isTempoRepsMode
            val displaySec = displaySeconds(remainingMs)
            if (isTempoRepsWork) {
                if (!phaseChanged) {
                    val elapsedMs = (phaseDurationMs - remainingMs).coerceIn(0L, (phaseDurationMs - 1L).coerceAtLeast(0L))
                    val beatKey = (elapsedMs / 1000L).toInt()
                    if (beatKey > lastTempoBeatKey) {
                        lastTempoBeatKey = beatKey
                        if (snapshot.tempoCueMode != TempoCueMode.SILENT) {
                            val repProg = computeTempoRepProgress(snapshot, phaseDurationMs, remainingMs)
                            if (repProg != null) {
                                when {
                                    repProg.subPhase == TempoSubPhase.PREP && repProg.subPhaseElapsedSec == 0 -> {
                                        emittedCue = TimerCue.TEMPO_REP_PREP
                                        emittedSpeech = "第${repProg.currentRep}次，准备"
                                    }
                                    repProg.subPhase == TempoSubPhase.ACTION && repProg.subPhaseElapsedSec == 0 -> {
                                        emittedCue = TimerCue.TEMPO_REP_ACTION
                                        emittedSpeech = "${repProg.subPhaseRemainingSec}"
                                    }
                                    repProg.subPhase == TempoSubPhase.ACTION && repProg.subPhaseElapsedSec > 0 -> {
                                        emittedCue = TimerCue.TEMPO_SEC_TICK
                                        emittedSpeech = "${repProg.subPhaseRemainingSec}"
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (phaseChanged) {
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
            lastTempoBeatKey = lastTempoBeatKey,
            completedRepsBySet = completedRepsBySet,
            phaseStartElapsedMs = phaseStartElapsedMs,
            elapsedInPhaseMs = elapsedInPhaseMs,
        )
        return TimerStepResult(
            state = nextState,
            cue = emittedCue,
            phaseChanged = phaseChanged,
            tempoSpeech = emittedSpeech,
        )
    }

    fun pause(current: TimerRuntimeState, nowElapsedMs: Long): TimerStepResult {
        if (!current.phase.isRunning) return TimerStepResult(current)
        val snap = current.snapshot
        if (current.phase == TimerPhase.WORK && snap?.isFreeRepsMode == true) {
            val elapsed = (nowElapsedMs - current.phaseStartElapsedMs).coerceAtLeast(0L)
            val pausedState = current.copy(
                phase = TimerPhase.PAUSED,
                pausedFromPhase = TimerPhase.WORK,
                remainingMs = 0L,
                elapsedInPhaseMs = elapsed,
                pausedAtElapsedMs = nowElapsedMs,
            )
            return TimerStepResult(state = pausedState, cue = TimerCue.PAUSE_RESUME, phaseChanged = true)
        }
        // Settle exact progress up to the moment of pausing
        val settled = tick(current, nowElapsedMs)
        if (!settled.state.phase.isRunning) {
            return settled
        }
        if (settled.state.phase == TimerPhase.WORK && snap?.isFreeRepsMode == true) {
            val pausedState = settled.state.copy(
                phase = TimerPhase.PAUSED,
                pausedFromPhase = TimerPhase.WORK,
                remainingMs = 0L,
                pausedAtElapsedMs = nowElapsedMs,
            )
            return TimerStepResult(state = pausedState, cue = TimerCue.PAUSE_RESUME, phaseChanged = true)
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
        if (resumePhase == TimerPhase.WORK && current.snapshot?.isFreeRepsMode == true) {
            val resumedState = current.copy(
                phase = TimerPhase.WORK,
                pausedFromPhase = null,
                phaseStartElapsedMs = nowElapsedMs - current.elapsedInPhaseMs,
                phaseEndElapsedMs = 0L,
                remainingMs = 0L,
                pausedAtElapsedMs = null,
                accumulatedPauseMs = current.accumulatedPauseMs + pauseDelta,
            )
            return TimerStepResult(state = resumedState, cue = TimerCue.PAUSE_RESUME, phaseChanged = true)
        }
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
     * Computes the recovered runtime state after the app process was terminated and restarted.
     *
     * - Already-paused tasks stay paused as-is (when pausedFromPhase is valid).
     * - Running tasks that expired or skipped an unstarted work set while the process was dead
     *   return null so callers discard the stale row instead of fast-forwarding to FINISHED and
     *   fabricating a completed workout log.
     * - Running tasks still in progress are settled to [nowElapsedMs] and restored as PAUSED so
     *   they never silently run in the background or fail Android 12+ foreground-service checks
     *   when the process is woken by system broadcasts (e.g. MY_PACKAGE_REPLACED / BOOT_COMPLETED).
     */
    fun recoverPersisted(
        restoredRaw: TimerRuntimeState,
        savedPhaseEndElapsedMs: Long,
        savedPhaseEndWallMs: Long,
        savedPhaseStartElapsedMs: Long,
        savedPhaseStartWallMs: Long,
        nowElapsedMs: Long,
        nowWallMs: Long,
    ): TimerRuntimeState? {
        val snapshot = restoredRaw.snapshot ?: return null
        if (restoredRaw.phase == TimerPhase.PAUSED) {
            return if (restoredRaw.pausedFromPhase != null) restoredRaw else null
        }
        if (!restoredRaw.phase.isRunning) {
            return null
        }

        val isFreeWork = restoredRaw.phase == TimerPhase.WORK && snapshot.isFreeRepsMode
        val adjusted = if (isFreeWork) {
            val wallElapsed = (nowWallMs - savedPhaseStartWallMs).coerceAtLeast(0L)
            val monotonicElapsed = nowElapsedMs - savedPhaseStartElapsedMs
            val isSameBoot = savedPhaseStartElapsedMs in 1..nowElapsedMs &&
                (wallElapsed - monotonicElapsed) <= 60_000L
            val startElapsed = if (isSameBoot) {
                savedPhaseStartElapsedMs
            } else {
                nowElapsedMs - wallElapsed
            }
            restoredRaw.copy(phaseStartElapsedMs = startElapsed)
        } else {
            val monotonicEndDelta = savedPhaseEndElapsedMs - nowElapsedMs
            val wallEndDelta = savedPhaseEndWallMs - nowWallMs
            val isSameBoot = savedPhaseEndElapsedMs > 0L &&
                monotonicEndDelta <= restoredRaw.phaseDurationMs + 10_000L &&
                nowElapsedMs >= savedPhaseEndElapsedMs - restoredRaw.phaseDurationMs - 10_000L &&
                (monotonicEndDelta - wallEndDelta) <= 60_000L
            val adjustedEndElapsed = if (isSameBoot) {
                savedPhaseEndElapsedMs
            } else {
                nowElapsedMs + wallEndDelta
            }
            restoredRaw.copy(phaseEndElapsedMs = adjustedEndElapsed)
        }

        val settled = tick(adjusted, nowElapsedMs)
        if (!settled.state.phase.isRunning) {
            return null
        }
        val maxAllowedCompletedSets = restoredRaw.completedSets + if (restoredRaw.phase == TimerPhase.WORK) 1 else 0
        if (settled.state.completedSets > maxAllowedCompletedSets) {
            return null
        }
        val paused = pause(settled.state, nowElapsedMs).state
        return if (paused.phase == TimerPhase.PAUSED) {
            paused.copy(pausedAtElapsedMs = null)
        } else {
            null
        }
    }

    /**
     * Completes the active free-reps WORK set and immediately starts the REST countdown
     * (or jumps to next WORK set / FINISHED when restSec == 0 or on the final set).
     */
    fun completeCurrentSet(current: TimerRuntimeState, nowElapsedMs: Long): TimerStepResult {
        val snapshot = current.snapshot ?: return TimerStepResult(current)
        if (!snapshot.isFreeRepsMode) return TimerStepResult(current)
        val inFreeWork = current.phase == TimerPhase.WORK ||
            (current.phase == TimerPhase.PAUSED && current.pausedFromPhase == TimerPhase.WORK)
        if (!inFreeWork) return TimerStepResult(current)

        val setWorkMs = if (current.phase == TimerPhase.WORK) {
            (nowElapsedMs - current.phaseStartElapsedMs).coerceAtLeast(0L)
        } else {
            current.elapsedInPhaseMs.coerceAtLeast(0L)
        }
        val nextAccumWork = current.accumulatedActualWorkMs + setWorkMs
        val finishedSet = current.currentSet
        val nextRepsMap = if (!current.completedRepsBySet.containsKey(finishedSet)) {
            current.completedRepsBySet + (finishedSet to snapshot.targetReps)
        } else {
            current.completedRepsBySet
        }

        return when {
            finishedSet >= snapshot.sets && snapshot.cooldownSec > 0 -> {
                val cooldownMs = snapshot.cooldownSec * 1000L
                val initialMask = if (snapshot.cooldownSec in 1..3) (1 shl snapshot.cooldownSec) else 0
                TimerStepResult(
                    state = current.copy(
                        phase = TimerPhase.COOLDOWN,
                        pausedFromPhase = null,
                        completedSets = finishedSet,
                        phaseDurationMs = cooldownMs,
                        phaseStartElapsedMs = nowElapsedMs,
                        phaseEndElapsedMs = nowElapsedMs + cooldownMs,
                        remainingMs = cooldownMs,
                        elapsedInPhaseMs = 0L,
                        cuedCountdownMask = initialMask,
                        pausedAtElapsedMs = null,
                        accumulatedActualWorkMs = nextAccumWork,
                        completedRepsBySet = nextRepsMap,
                    ),
                    cue = TimerCue.COOLDOWN_START,
                    phaseChanged = true,
                    tempoSpeech = buildPhaseSpeech(snapshot, TimerCue.COOLDOWN_START, finishedSet),
                )
            }
            finishedSet >= snapshot.sets -> TimerStepResult(
                state = current.copy(
                    phase = TimerPhase.FINISHED,
                    pausedFromPhase = null,
                    completedSets = finishedSet,
                    phaseDurationMs = 0L,
                    phaseStartElapsedMs = nowElapsedMs,
                    phaseEndElapsedMs = nowElapsedMs,
                    remainingMs = 0L,
                    elapsedInPhaseMs = 0L,
                    pausedAtElapsedMs = null,
                    accumulatedActualWorkMs = nextAccumWork,
                    completedRepsBySet = nextRepsMap,
                ),
                cue = TimerCue.FINISHED,
                phaseChanged = true,
                tempoSpeech = buildPhaseSpeech(snapshot, TimerCue.FINISHED, finishedSet),
            )
            snapshot.restSec > 0 -> {
                val restMs = snapshot.restSec * 1000L
                val initialMask = if (snapshot.restSec in 1..3) (1 shl snapshot.restSec) else 0
                TimerStepResult(
                    state = current.copy(
                        phase = TimerPhase.REST,
                        pausedFromPhase = null,
                        completedSets = finishedSet,
                        phaseDurationMs = restMs,
                        phaseStartElapsedMs = nowElapsedMs,
                        phaseEndElapsedMs = nowElapsedMs + restMs,
                        remainingMs = restMs,
                        elapsedInPhaseMs = 0L,
                        cuedCountdownMask = initialMask,
                        pausedAtElapsedMs = null,
                        accumulatedActualWorkMs = nextAccumWork,
                        completedRepsBySet = nextRepsMap,
                    ),
                    cue = TimerCue.REST_START,
                    phaseChanged = true,
                    tempoSpeech = buildPhaseSpeech(snapshot, TimerCue.REST_START, finishedSet),
                )
            }
            else -> TimerStepResult(
                state = current.copy(
                    phase = TimerPhase.WORK,
                    pausedFromPhase = null,
                    currentSet = finishedSet + 1,
                    completedSets = finishedSet,
                    phaseDurationMs = 0L,
                    phaseStartElapsedMs = nowElapsedMs,
                    phaseEndElapsedMs = 0L,
                    remainingMs = 0L,
                    elapsedInPhaseMs = 0L,
                    cuedCountdownMask = 0,
                    pausedAtElapsedMs = null,
                    accumulatedActualWorkMs = nextAccumWork,
                    completedRepsBySet = nextRepsMap,
                ),
                cue = TimerCue.WORK_START,
                phaseChanged = true,
                tempoSpeech = buildPhaseSpeech(snapshot, TimerCue.WORK_START, finishedSet + 1),
            )
        }
    }

    fun actualTotalDurationSec(state: TimerRuntimeState): Long {
        val snap = state.snapshot ?: return 0L
        return if (snap.isFreeRepsMode) {
            snap.prepareSec.toLong() + snap.totalRestSec + snap.cooldownSec.toLong() + (state.accumulatedActualWorkMs / 1000L)
        } else {
            snap.totalDurationSec
        }
    }

    fun updateCompletedReps(
        current: TimerRuntimeState,
        setNumber: Int,
        reps: Int,
    ): TimerRuntimeState {
        if (setNumber < 1) return current
        val clamped = reps.coerceIn(0, 200)
        return current.copy(
            completedRepsBySet = current.completedRepsBySet + (setNumber to clamped),
        )
    }

    fun computeTempoRepProgress(
        snapshot: TimerRunSnapshot,
        phaseDurationMs: Long,
        remainingMs: Long,
    ): TempoRepProgress? {
        if (!snapshot.isTempoRepsMode || phaseDurationMs <= 0L) return null
        val totalReps = snapshot.targetReps.coerceAtLeast(1)
        val repPrepSec = snapshot.tempoConfig.repPrepSec.coerceAtLeast(0)
        val repActionSec = snapshot.tempoConfig.repActionSec.coerceAtLeast(1)
        val cycleSec = repPrepSec + repActionSec

        val elapsedMs = (phaseDurationMs - remainingMs).coerceIn(0L, (phaseDurationMs - 1L).coerceAtLeast(0L))
        val elapsedWholeSec = (elapsedMs / 1000L).toInt()
        val repIdx = (elapsedWholeSec / cycleSec).coerceIn(0, totalReps - 1)
        val secInCycle = elapsedWholeSec % cycleSec

        return if (repPrepSec > 0 && secInCycle < repPrepSec) {
            TempoRepProgress(
                currentRep = repIdx + 1,
                totalReps = totalReps,
                subPhase = TempoSubPhase.PREP,
                subPhaseRemainingSec = (repPrepSec - secInCycle).coerceAtLeast(1),
                subPhaseElapsedSec = secInCycle,
                subPhaseDurationSec = repPrepSec,
            )
        } else {
            val actionElapsed = secInCycle - repPrepSec
            TempoRepProgress(
                currentRep = repIdx + 1,
                totalReps = totalReps,
                subPhase = TempoSubPhase.ACTION,
                subPhaseRemainingSec = (repActionSec - actionElapsed).coerceAtLeast(1),
                subPhaseElapsedSec = actionElapsed,
                subPhaseDurationSec = repActionSec,
            )
        }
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
        val perSetWorkMs = snapshot.effectiveWorkSec.toLong() * 1000L
        val cooldownMs = snapshot.cooldownSec.toLong() * 1000L
        return when (activePhase) {
            TimerPhase.PREPARE -> {
                currentRemaining + (snapshot.totalWorkSec + snapshot.totalRestSec) * 1000L + cooldownMs
            }
            TimerPhase.WORK -> {
                val futureSets = (snapshot.sets - state.currentSet).coerceAtLeast(0).toLong()
                val futureWork = futureSets * perSetWorkMs
                val futureRest = futureSets * snapshot.restSec * 1000L
                currentRemaining + futureWork + futureRest + cooldownMs
            }
            TimerPhase.REST -> {
                val remainingSets = (snapshot.sets - state.currentSet).coerceAtLeast(0).toLong()
                val futureWork = remainingSets * perSetWorkMs
                val futureRest = (remainingSets - 1L).coerceAtLeast(0L) * snapshot.restSec * 1000L
                currentRemaining + futureWork + futureRest + cooldownMs
            }
            TimerPhase.COOLDOWN -> currentRemaining
            TimerPhase.IDLE, TimerPhase.PAUSED, TimerPhase.FINISHED -> 0L
        }
    }

    fun nextPhaseLabel(state: TimerRuntimeState): String {
        val snapshot = state.snapshot ?: return ""
        val workName = snapshot.effectiveWorkLabel
        val restName = snapshot.effectiveRestLabel
        val workDesc = if (snapshot.isRepsMode) {
            "目标 ${snapshot.targetReps} 次"
        } else {
            "$workName ${formatDurationChinese(snapshot.workSec.toLong())}"
        }
        return when (state.effectivePhase) {
            TimerPhase.PREPARE -> "即将开始第 1 组 · $workDesc"
            TimerPhase.WORK -> {
                if (state.currentSet >= snapshot.sets) {
                    when {
                        snapshot.cooldownSec > 0 -> "接下来放松 ${formatDurationChinese(snapshot.cooldownSec.toLong())}"
                        snapshot.isFreeRepsMode -> "最后一组 · 完成后点击下方结束"
                        else -> "最后一组 · 即将完成"
                    }
                } else if (snapshot.restSec > 0) {
                    if (snapshot.isFreeRepsMode) {
                        "做完本组点击完成，进入$restName ${formatDurationChinese(snapshot.restSec.toLong())}"
                    } else {
                        "接下来$restName ${formatDurationChinese(snapshot.restSec.toLong())}"
                    }
                } else {
                    if (snapshot.isFreeRepsMode) {
                        "做完本组点击进入第 ${state.currentSet + 1} 组"
                    } else {
                        "接下来第 ${state.currentSet + 1} 组 · $workDesc"
                    }
                }
            }
            TimerPhase.REST -> "接下来第 ${state.currentSet + 1} 组 · $workDesc"
            TimerPhase.COOLDOWN -> "即将结束"
            TimerPhase.FINISHED -> "全部完成"
            else -> ""
        }
    }

    fun formatCompactDuration(seconds: Int): String {
        val clamped = seconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val secs = clamped % 60
        return buildString {
            if (hours > 0) append("${hours}小时")
            if (minutes > 0) append("${minutes}分")
            if (secs > 0 || isEmpty()) append("${secs}秒")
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
