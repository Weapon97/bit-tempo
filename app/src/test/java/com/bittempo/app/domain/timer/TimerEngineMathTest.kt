package com.bittempo.app.domain.timer

import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TempoConfig
import com.bittempo.app.domain.model.TempoCueMode
import com.bittempo.app.domain.model.TempoSubPhase
import com.bittempo.app.domain.model.TimerCue
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerRunSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimerEngineMathTest {

    private fun barHangSnapshot(
        prepareSec: Int = 5,
        workSec: Int = 30,
        restSec: Int = 60,
        sets: Int = 5,
    ) = TimerRunSnapshot(
        presetId = 1,
        presetName = "吊单杠·基础训练",
        sourceAlarmId = null,
        prepareSec = prepareSec,
        workSec = workSec,
        restSec = restSec,
        sets = sets,
        soundEnabled = true,
        vibrationEnabled = true,
        countdownEnabled = true,
        keepScreenOn = true,
    )

    @Test
    fun tt02_tt03_tt04_tt16_fullBarHangCycleMatchesPrdExactly() {
        val snap = barHangSnapshot()
        assertEquals(150L, snap.totalWorkSec)
        assertEquals(240L, snap.totalRestSec)
        assertEquals(395L, snap.totalDurationSec)
        assertEquals("06:35", TimerEngineMath.formatClock(snap.totalDurationSec))

        var t = 10_000L
        var step = TimerEngineMath.start(snap, nowElapsedMs = t, nowWallMs = 1_000_000L)
        assertEquals(TimerPhase.PREPARE, step.state.phase)
        assertEquals(TimerCue.PREPARE_START, step.cue)

        var workTransitions = 0
        var restTransitions = 0
        var finishedCount = 0

        // Tick every 250ms through entire 395s workout
        for (elapsed in 1..400 * 4) {
            t += 250L
            step = TimerEngineMath.tick(step.state, t)
            if (step.phaseChanged) {
                when (step.state.phase) {
                    TimerPhase.WORK -> workTransitions++
                    TimerPhase.REST -> restTransitions++
                    TimerPhase.FINISHED -> finishedCount++
                    else -> {}
                }
            }
            // Check exact PRD example: Set 2/5 WORK at 00:27 remaining -> total remaining 04:57 (297s)
            if (step.state.phase == TimerPhase.WORK &&
                step.state.currentSet == 2 &&
                TimerEngineMath.displaySeconds(step.state.remainingMs) == 27 &&
                step.state.remainingMs == 27_000L
            ) {
                val totalRemSec = TimerEngineMath.displaySeconds(TimerEngineMath.totalRemainingMs(step.state))
                assertEquals("04:57", TimerEngineMath.formatClock(totalRemSec.toLong()))
            }
        }

        assertEquals(5, workTransitions)
        assertEquals(4, restTransitions)
        assertEquals(1, finishedCount)
        assertEquals(TimerPhase.FINISHED, step.state.phase)
        assertEquals(5, step.state.completedSets)
        assertEquals(0L, TimerEngineMath.totalRemainingMs(step.state))
    }

    @Test
    fun tt05_prepareZeroStartsDirectlyInWork() {
        val snap = barHangSnapshot(prepareSec = 0)
        val start = TimerEngineMath.start(snap, nowElapsedMs = 0L, nowWallMs = 0L)
        assertEquals(TimerPhase.WORK, start.state.phase)
        assertEquals(1, start.state.currentSet)
        assertEquals(TimerCue.WORK_START, start.cue)
    }

    @Test
    fun tt06_restZeroTransitionsDirectlyBetweenWorkSets() {
        val snap = barHangSnapshot(prepareSec = 0, workSec = 10, restSec = 0, sets = 3)
        var step = TimerEngineMath.start(snap, nowElapsedMs = 0L, nowWallMs = 0L)
        step = TimerEngineMath.tick(step.state, 10_000L)
        assertEquals(TimerPhase.WORK, step.state.phase)
        assertEquals(2, step.state.currentSet)
        assertEquals(1, step.state.completedSets)
        assertEquals(TimerCue.WORK_START, step.cue)

        step = TimerEngineMath.tick(step.state, 30_000L)
        assertEquals(TimerPhase.FINISHED, step.state.phase)
        assertEquals(3, step.state.completedSets)
        assertEquals(TimerCue.FINISHED, step.cue)
    }

    @Test
    fun tt07_singleSetFinishesDirectlyWithoutRest() {
        val snap = barHangSnapshot(prepareSec = 0, workSec = 10, restSec = 60, sets = 1)
        assertEquals(10L, snap.totalDurationSec)
        assertEquals(0L, snap.totalRestSec)
        var step = TimerEngineMath.start(snap, nowElapsedMs = 0L, nowWallMs = 0L)
        step = TimerEngineMath.tick(step.state, 10_000L)
        assertEquals(TimerPhase.FINISHED, step.state.phase)
        assertEquals(TimerCue.FINISHED, step.cue)
    }

    @Test
    fun tt08_tt09_countdown321AndNoOverlapOnShortPhase() {
        val snap = barHangSnapshot(prepareSec = 5, workSec = 3, restSec = 2, sets = 2)
        var step = TimerEngineMath.start(snap, nowElapsedMs = 0L, nowWallMs = 0L)
        assertEquals(TimerCue.PREPARE_START, step.cue)

        // At 1s (4s left): no cue
        step = TimerEngineMath.tick(step.state, 1_000L)
        assertNull(step.cue)
        // At 2s (3s left): countdown 3
        step = TimerEngineMath.tick(step.state, 2_000L)
        assertEquals(TimerCue.COUNTDOWN_TICK, step.cue)
        // At 2.5s (still 3s display): no duplicate cue
        step = TimerEngineMath.tick(step.state, 2_500L)
        assertNull(step.cue)
        // At 3s (2s left): countdown 2
        step = TimerEngineMath.tick(step.state, 3_000L)
        assertEquals(TimerCue.COUNTDOWN_TICK, step.cue)
        // At 4s (1s left): countdown 1
        step = TimerEngineMath.tick(step.state, 4_000L)
        assertEquals(TimerCue.COUNTDOWN_TICK, step.cue)

        // At 5s: enters 3s WORK -> WORK_START takes priority, NO duplicate 3s countdown tick
        step = TimerEngineMath.tick(step.state, 5_000L)
        assertEquals(TimerPhase.WORK, step.state.phase)
        assertEquals(TimerCue.WORK_START, step.cue)
        // At 5.2s (still 3s display): suppressed because 3s was masked on phase start
        step = TimerEngineMath.tick(step.state, 5_200L)
        assertNull(step.cue)
        // At 6s (2s left): countdown 2
        step = TimerEngineMath.tick(step.state, 6_000L)
        assertEquals(TimerCue.COUNTDOWN_TICK, step.cue)
        // At 7s (1s left): countdown 1
        step = TimerEngineMath.tick(step.state, 7_000L)
        assertEquals(TimerCue.COUNTDOWN_TICK, step.cue)
        // At 8s: enters 2s REST -> REST_START
        step = TimerEngineMath.tick(step.state, 8_000L)
        assertEquals(TimerPhase.REST, step.state.phase)
        assertEquals(TimerCue.REST_START, step.cue)
    }

    @Test
    fun tt10_tt11_pauseAndResumePreservesRemainingAndDoesNotReplayCountdown() {
        val snap = barHangSnapshot(prepareSec = 5, workSec = 10, restSec = 0, sets = 1)
        var step = TimerEngineMath.start(snap, nowElapsedMs = 0L, nowWallMs = 0L)
        // Trigger 3s countdown at t = 2000ms
        step = TimerEngineMath.tick(step.state, 2_000L)
        assertEquals(TimerCue.COUNTDOWN_TICK, step.cue)

        // Pause at t = 2400ms (2600ms remaining -> still displays 3s)
        step = TimerEngineMath.pause(step.state, 2_400L)
        assertEquals(TimerPhase.PAUSED, step.state.phase)
        assertEquals(TimerPhase.PREPARE, step.state.pausedFromPhase)
        assertEquals(2_600L, step.state.remainingMs)

        // Wait 30s while paused -> remaining must not change
        val pausedTick = TimerEngineMath.tick(step.state, 32_400L)
        assertEquals(2_600L, pausedTick.state.remainingMs)

        // Resume at t = 32_400ms -> restores PREPARE, does NOT replay 3s cue at t = 32_500ms
        step = TimerEngineMath.resume(pausedTick.state, 32_400L)
        assertEquals(TimerPhase.PREPARE, step.state.phase)
        step = TimerEngineMath.tick(step.state, 32_500L)
        assertNull(step.cue)

        // At t = 33_000ms (2000ms left) -> plays 2s countdown cue normally
        step = TimerEngineMath.tick(step.state, 33_000L)
        assertEquals(TimerCue.COUNTDOWN_TICK, step.cue)
    }

    @Test
    fun tt14_lagCatchUpRecoversAccuratePhaseWithoutReplayingStaleCues() {
        val snap = barHangSnapshot(prepareSec = 5, workSec = 30, restSec = 60, sets = 5)
        val start = TimerEngineMath.start(snap, nowElapsedMs = 0L, nowWallMs = 0L)
        // Simulate background jump directly to t = 100s (5s prep + 30s work1 + 60s rest1 = 95s -> 5s into work2)
        val recovered = TimerEngineMath.tick(start.state, 100_000L)
        assertEquals(TimerPhase.WORK, recovered.state.phase)
        assertEquals(2, recovered.state.currentSet)
        assertEquals(1, recovered.state.completedSets)
        assertEquals(25_000L, recovered.state.remainingMs)
        assertEquals(TimerCue.WORK_START, recovered.cue)
    }

    @Test
    fun repsMode_tempoProgressCuesAndSetRepsAdjustment() {
        val snap = TimerRunSnapshot(
            presetId = 9,
            presetName = "离心引体",
            sourceAlarmId = 42,
            prepareSec = 0,
            workSec = 30,
            restSec = 60,
            sets = 2,
            soundEnabled = true,
            vibrationEnabled = true,
            countdownEnabled = true,
            keepScreenOn = true,
            taskType = TaskType.WORKOUT,
            exerciseMode = ExerciseMode.REPS,
            targetReps = 3,
            tempoConfig = TempoConfig(repPrepSec = 2, repActionSec = 4),
            tempoCueMode = TempoCueMode.BEEP,
            progressionStep = 1,
        )
        // 3 reps * (2s prep + 4s action) = 18s per set -> 18*2 + 60 = 96s total
        assertEquals(18, snap.effectiveWorkSec)
        assertEquals(36L, snap.totalWorkSec)
        assertEquals(96L, snap.totalDurationSec)

        var step = TimerEngineMath.start(snap, nowElapsedMs = 0L, nowWallMs = 0L)
        assertEquals(TimerPhase.WORK, step.state.phase)
        assertEquals(TimerCue.WORK_START, step.cue)

        // Sub-second tick at 500ms stays in beat 0 (rep 1 PREP) with no duplicate cue
        step = TimerEngineMath.tick(step.state, 500L)
        assertNull(step.cue)
        val p0 = TimerEngineMath.computeTempoRepProgress(snap, step.state.phaseDurationMs, step.state.remainingMs)!!
        assertEquals(1, p0.currentRep)
        assertEquals(TempoSubPhase.PREP, p0.subPhase)
        assertEquals(2, p0.subPhaseRemainingSec)

        // t = 2000ms -> rep 1 ACTION starts
        step = TimerEngineMath.tick(step.state, 2_000L)
        assertEquals(TimerCue.TEMPO_REP_ACTION, step.cue)
        val pAction = TimerEngineMath.computeTempoRepProgress(snap, step.state.phaseDurationMs, step.state.remainingMs)!!
        assertEquals(1, pAction.currentRep)
        assertEquals(TempoSubPhase.ACTION, pAction.subPhase)
        assertEquals(4, pAction.subPhaseRemainingSec)

        // t = 3000ms -> ACTION second tick
        step = TimerEngineMath.tick(step.state, 3_000L)
        assertEquals(TimerCue.TEMPO_SEC_TICK, step.cue)

        // t = 6000ms -> rep 2 PREP starts
        step = TimerEngineMath.tick(step.state, 6_000L)
        assertEquals(TimerCue.TEMPO_REP_PREP, step.cue)
        val pRep2 = TimerEngineMath.computeTempoRepProgress(snap, step.state.phaseDurationMs, step.state.remainingMs)!!
        assertEquals(2, pRep2.currentRep)
        assertEquals(TempoSubPhase.PREP, pRep2.subPhase)

        // t = 18000ms -> enters REST with set 1 recorded at default 3 reps
        step = TimerEngineMath.tick(step.state, 18_000L)
        assertEquals(TimerPhase.REST, step.state.phase)
        assertEquals(1, step.state.completedSets)
        assertEquals(3, step.state.completedRepsBySet[1])

        // Adjust set 1 reps down to 2
        val adjusted = TimerEngineMath.updateCompletedReps(step.state, 1, 2)
        assertEquals(2, adjusted.completedRepsBySet[1])
    }

    @Test
    fun freeRepsMode_manualCompleteTriggersRestAndPreservesElapsedAcrossPause() {
        val snap = TimerRunSnapshot(
            presetId = 10,
            presetName = "自由引体",
            sourceAlarmId = null,
            prepareSec = 5,
            workSec = 30,
            restSec = 60,
            sets = 2,
            soundEnabled = true,
            vibrationEnabled = true,
            countdownEnabled = true,
            keepScreenOn = true,
            taskType = TaskType.WORKOUT,
            exerciseMode = ExerciseMode.REPS,
            targetReps = 8,
            tempoEnabled = false,
            progressionStep = 1,
        )
        assertEquals(0, snap.effectiveWorkSec)
        assertEquals(65L, snap.totalDurationSec) // 5s prep + 60s rest

        var step = TimerEngineMath.start(snap, nowElapsedMs = 0L, nowWallMs = 0L)
        assertEquals(TimerPhase.PREPARE, step.state.phase)

        // Finish 5s prepare -> enters free-reps WORK without infinite loop
        step = TimerEngineMath.tick(step.state, 5_000L)
        assertEquals(TimerPhase.WORK, step.state.phase)
        assertEquals(1, step.state.currentSet)
        assertEquals(TimerCue.WORK_START, step.cue)

        // Tick 12s into WORK -> still WORK, elapsed 12s, no cue
        step = TimerEngineMath.tick(step.state, 17_000L)
        assertEquals(TimerPhase.WORK, step.state.phase)
        assertEquals(12_000L, step.state.elapsedInPhaseMs)
        assertNull(step.cue)

        // Pause 10s -> elapsed preserved at 12s
        step = TimerEngineMath.pause(step.state, 17_000L)
        assertEquals(TimerPhase.PAUSED, step.state.phase)
        assertEquals(12_000L, step.state.elapsedInPhaseMs)
        step = TimerEngineMath.resume(step.state, 27_000L)
        assertEquals(TimerPhase.WORK, step.state.phase)
        step = TimerEngineMath.tick(step.state, 35_000L) // +8s -> 20s total work in set 1
        assertEquals(20_000L, step.state.elapsedInPhaseMs)

        // Manual complete set 1 -> enters 60s REST countdown with default 8 reps
        step = TimerEngineMath.completeCurrentSet(step.state, 35_000L)
        assertEquals(TimerPhase.REST, step.state.phase)
        assertEquals(1, step.state.completedSets)
        assertEquals(8, step.state.completedRepsBySet[1])
        assertEquals(20_000L, step.state.accumulatedActualWorkMs)
        assertEquals(TimerCue.REST_START, step.cue)

        // REST completes after 60s -> enters set 2 free-reps WORK
        step = TimerEngineMath.tick(step.state, 95_000L)
        assertEquals(TimerPhase.WORK, step.state.phase)
        assertEquals(2, step.state.currentSet)
        assertEquals(TimerCue.WORK_START, step.cue)
        assertEquals(0L, step.state.elapsedInPhaseMs)

        // Work 15s on set 2 then finish
        step = TimerEngineMath.completeCurrentSet(step.state, 110_000L)
        assertEquals(TimerPhase.FINISHED, step.state.phase)
        assertEquals(2, step.state.completedSets)
        assertEquals(8, step.state.completedRepsBySet[2])
        assertEquals(35_000L, step.state.accumulatedActualWorkMs)
        assertEquals(TimerCue.FINISHED, step.cue)
        // Actual total = 5s prep + 60s rest + 35s work = 100s
        assertEquals(100L, TimerEngineMath.actualTotalDurationSec(step.state))
    }

    @Test
    fun tempoVoiceMode_countsDownInExactSyncWithScreen() {
        val snap = TimerRunSnapshot(
            presetId = 11,
            presetName = "离心引体",
            sourceAlarmId = null,
            prepareSec = 0,
            workSec = 30,
            restSec = 60,
            sets = 1,
            soundEnabled = true,
            vibrationEnabled = true,
            countdownEnabled = true,
            keepScreenOn = true,
            taskType = TaskType.WORKOUT,
            exerciseMode = ExerciseMode.REPS,
            targetReps = 2,
            tempoConfig = TempoConfig(repPrepSec = 2, repActionSec = 4),
            tempoCueMode = TempoCueMode.VOICE,
            tempoEnabled = true,
        )
        var step = TimerEngineMath.start(snap, nowElapsedMs = 0L, nowWallMs = 0L)
        assertEquals("第1次，准备", step.tempoSpeech)

        step = TimerEngineMath.tick(step.state, 1_000L)
        assertNull(step.tempoSpeech)

        step = TimerEngineMath.tick(step.state, 2_000L)
        assertEquals("4", step.tempoSpeech)

        step = TimerEngineMath.tick(step.state, 3_000L)
        assertEquals("3", step.tempoSpeech)

        step = TimerEngineMath.tick(step.state, 4_000L)
        assertEquals("2", step.tempoSpeech)

        step = TimerEngineMath.tick(step.state, 5_000L)
        assertEquals("1", step.tempoSpeech)

        step = TimerEngineMath.tick(step.state, 6_000L)
        assertEquals("第2次，准备", step.tempoSpeech)
    }

    @Test
    fun intervalRunning_customLabelsCooldownAndVoiceAnnouncements() {
        val snap = TimerRunSnapshot(
            presetId = 12,
            presetName = "法特莱克快慢跑",
            sourceAlarmId = null,
            prepareSec = 180,
            workSec = 60,
            restSec = 120,
            sets = 2,
            soundEnabled = true,
            vibrationEnabled = true,
            countdownEnabled = true,
            keepScreenOn = true,
            taskType = TaskType.WORKOUT,
            exerciseMode = ExerciseMode.TIME,
            workLabel = "快跑",
            restLabel = "慢跑",
            cooldownSec = 180,
            voiceAnnounceEnabled = true,
        )
        // 180 prep + (60*2 work) + 120 rest + 180 cooldown = 600s
        assertEquals(600L, snap.totalDurationSec)

        var step = TimerEngineMath.start(snap, nowElapsedMs = 0L, nowWallMs = 0L)
        assertEquals(TimerPhase.PREPARE, step.state.phase)
        assertEquals("热身准备，3 分钟", step.tempoSpeech)
        assertEquals("即将开始第 1 组 · 快跑 1 分钟", TimerEngineMath.nextPhaseLabel(step.state))

        // Enter set 1 WORK (快跑)
        step = TimerEngineMath.tick(step.state, 180_000L)
        assertEquals(TimerPhase.WORK, step.state.phase)
        assertEquals("第1组，快跑，1 分钟", step.tempoSpeech)
        assertEquals("接下来慢跑 2 分钟", TimerEngineMath.nextPhaseLabel(step.state))
        assertEquals(420_000L, TimerEngineMath.totalRemainingMs(step.state))

        // Enter REST (慢跑)
        step = TimerEngineMath.tick(step.state, 240_000L)
        assertEquals(TimerPhase.REST, step.state.phase)
        assertEquals("慢跑，2 分钟", step.tempoSpeech)
        assertEquals("接下来第 2 组 · 快跑 1 分钟", TimerEngineMath.nextPhaseLabel(step.state))

        // Enter final set WORK (快跑)
        step = TimerEngineMath.tick(step.state, 360_000L)
        assertEquals(TimerPhase.WORK, step.state.phase)
        assertEquals("最后一组，快跑，1 分钟", step.tempoSpeech)
        assertEquals("接下来放松 3 分钟", TimerEngineMath.nextPhaseLabel(step.state))

        // Enter COOLDOWN (运动后放松)
        step = TimerEngineMath.tick(step.state, 420_000L)
        assertEquals(TimerPhase.COOLDOWN, step.state.phase)
        assertEquals(TimerCue.COOLDOWN_START, step.cue)
        assertEquals("开始放松，3 分钟", step.tempoSpeech)
        assertEquals("即将结束", TimerEngineMath.nextPhaseLabel(step.state))
        assertEquals(180_000L, TimerEngineMath.totalRemainingMs(step.state))

        // Finish
        step = TimerEngineMath.tick(step.state, 600_000L)
        assertEquals(TimerPhase.FINISHED, step.state.phase)
        assertEquals(TimerCue.FINISHED, step.cue)
        assertEquals("训练完成，干得漂亮", step.tempoSpeech)
        assertEquals(0L, TimerEngineMath.totalRemainingMs(step.state))
    }

    @Test
    fun recoverPersisted_expiredRunningWorkoutIsDiscardedInsteadOfFinishing() {
        // Reproduces Dec 23 bug: 5-set workout killed during Set 1 REST, process reopened 23 minutes later.
        val snap = barHangSnapshot(prepareSec = 5, workSec = 30, restSec = 60, sets = 5).copy(
            taskType = TaskType.WORKOUT,
        )
        val wallStart = 1_700_000_000_000L
        var step = TimerEngineMath.start(snap, nowElapsedMs = 100_000L, nowWallMs = wallStart)
        step = TimerEngineMath.tick(step.state, 105_000L) // WORK set 1
        step = TimerEngineMath.tick(step.state, 135_000L) // REST set 1 (ends at 195_000L)
        assertEquals(TimerPhase.REST, step.state.phase)
        assertEquals(1, step.state.completedSets)

        val savedEndWall = wallStart + 35_000L + 60_000L
        val recovered = TimerEngineMath.recoverPersisted(
            restoredRaw = step.state,
            savedPhaseEndElapsedMs = step.state.phaseEndElapsedMs,
            savedPhaseEndWallMs = savedEndWall,
            savedPhaseStartElapsedMs = step.state.phaseStartElapsedMs,
            savedPhaseStartWallMs = wallStart + 35_000L,
            nowElapsedMs = 135_000L + 23 * 60_000L,
            nowWallMs = wallStart + 35_000L + 23 * 60_000L,
        )
        assertNull(recovered)
    }

    @Test
    fun recoverPersisted_runningWorkoutSkippingUnstartedSetIsDiscarded() {
        val snap = barHangSnapshot(prepareSec = 5, workSec = 30, restSec = 60, sets = 5).copy(
            taskType = TaskType.WORKOUT,
        )
        val wallStart = 1_700_000_000_000L
        var step = TimerEngineMath.start(snap, nowElapsedMs = 100_000L, nowWallMs = wallStart)
        step = TimerEngineMath.tick(step.state, 105_000L)
        step = TimerEngineMath.tick(step.state, 135_000L) // Set 1 REST (ends 195s, Set 2 WORK ends 225s)

        val savedEndWall = wallStart + 95_000L
        // Reopened 100s later (at 235s): Set 2 WORK completely elapsed while process was dead
        val recovered = TimerEngineMath.recoverPersisted(
            restoredRaw = step.state,
            savedPhaseEndElapsedMs = step.state.phaseEndElapsedMs,
            savedPhaseEndWallMs = savedEndWall,
            savedPhaseStartElapsedMs = step.state.phaseStartElapsedMs,
            savedPhaseStartWallMs = wallStart + 35_000L,
            nowElapsedMs = 235_000L,
            nowWallMs = wallStart + 135_000L,
        )
        assertNull(recovered)
    }

    @Test
    fun recoverPersisted_shortInterruptionRestoresAsPausedWithRemainingTime() {
        val snap = barHangSnapshot(prepareSec = 5, workSec = 30, restSec = 60, sets = 5).copy(
            taskType = TaskType.WORKOUT,
        )
        val wallStart = 1_700_000_000_000L
        var step = TimerEngineMath.start(snap, nowElapsedMs = 100_000L, nowWallMs = wallStart)
        step = TimerEngineMath.tick(step.state, 105_000L)
        step = TimerEngineMath.tick(step.state, 135_000L) // Set 1 REST (60s)

        val savedEndWall = wallStart + 95_000L
        // Process restarts 20s later -> 40s left in Set 1 REST, restored as PAUSED
        val recovered = requireNotNull(
            TimerEngineMath.recoverPersisted(
                restoredRaw = step.state,
                savedPhaseEndElapsedMs = step.state.phaseEndElapsedMs,
                savedPhaseEndWallMs = savedEndWall,
                savedPhaseStartElapsedMs = step.state.phaseStartElapsedMs,
                savedPhaseStartWallMs = wallStart + 35_000L,
                nowElapsedMs = 155_000L,
                nowWallMs = wallStart + 55_000L,
            )
        )
        assertEquals(TimerPhase.PAUSED, recovered.phase)
        assertEquals(TimerPhase.REST, recovered.pausedFromPhase)
        assertEquals(40_000L, recovered.remainingMs)
        assertNull(recovered.pausedAtElapsedMs)

        // Resuming continues cleanly from 40s remaining
        val resumed = TimerEngineMath.resume(recovered, nowElapsedMs = 200_000L)
        assertEquals(TimerPhase.REST, resumed.state.phase)
        assertEquals(240_000L, resumed.state.phaseEndElapsedMs)
    }

    @Test
    fun recoverPersisted_alreadyPausedTaskStaysPausedAcrossLongDelay() {
        val snap = barHangSnapshot(prepareSec = 5, workSec = 30, restSec = 60, sets = 5).copy(
            taskType = TaskType.WORKOUT,
        )
        val wallStart = 1_700_000_000_000L
        var step = TimerEngineMath.start(snap, nowElapsedMs = 100_000L, nowWallMs = wallStart)
        step = TimerEngineMath.tick(step.state, 105_000L)
        step = TimerEngineMath.tick(step.state, 135_000L) // Set 1 REST
        val paused = TimerEngineMath.pause(step.state, 137_000L).state.copy(pausedAtElapsedMs = null)

        // Reopened 21 hours later -> remains PAUSED with exact 58s remaining
        val recovered = requireNotNull(
            TimerEngineMath.recoverPersisted(
                restoredRaw = paused,
                savedPhaseEndElapsedMs = paused.phaseEndElapsedMs,
                savedPhaseEndWallMs = wallStart + 95_000L,
                savedPhaseStartElapsedMs = paused.phaseStartElapsedMs,
                savedPhaseStartWallMs = wallStart + 35_000L,
                nowElapsedMs = 137_000L + 21 * 3_600_000L,
                nowWallMs = wallStart + 37_000L + 21 * 3_600_000L,
            )
        )
        assertEquals(TimerPhase.PAUSED, recovered.phase)
        assertEquals(TimerPhase.REST, recovered.pausedFromPhase)
        assertEquals(58_000L, recovered.remainingMs)
    }

    @Test
    fun recoverPersisted_postRebootWallClockFallbackDiscardsExpiredTimer() {
        val snap = barHangSnapshot(prepareSec = 0, workSec = 60, restSec = 0, sets = 1).copy(
            taskType = TaskType.WORKOUT,
        )
        val wallStart = 1_700_000_000_000L
        // Before reboot: uptime 60s, phase ends at monotonic 120s
        val started = TimerEngineMath.start(snap, nowElapsedMs = 60_000L, nowWallMs = wallStart).state
        // Phone rebooted (took 90s), new uptime is 80s (so monotonic 80s < 120s, but wall time is +170s!)
        val recovered = TimerEngineMath.recoverPersisted(
            restoredRaw = started,
            savedPhaseEndElapsedMs = started.phaseEndElapsedMs,
            savedPhaseEndWallMs = wallStart + 60_000L,
            savedPhaseStartElapsedMs = started.phaseStartElapsedMs,
            savedPhaseStartWallMs = wallStart,
            nowElapsedMs = 80_000L,
            nowWallMs = wallStart + 170_000L,
        )
        assertNull(recovered)
    }

    @Test
    fun recoverPersisted_freeRepsWorkRestoresAsPaused() {
        val snap = TimerRunSnapshot(
            presetId = 10,
            presetName = "自由引体",
            sourceAlarmId = null,
            prepareSec = 0,
            workSec = 30,
            restSec = 60,
            sets = 3,
            soundEnabled = true,
            vibrationEnabled = true,
            countdownEnabled = true,
            keepScreenOn = true,
            taskType = TaskType.WORKOUT,
            exerciseMode = ExerciseMode.REPS,
            targetReps = 8,
            tempoEnabled = false,
        )
        val wallStart = 1_700_000_000_000L
        val started = TimerEngineMath.start(snap, nowElapsedMs = 50_000L, nowWallMs = wallStart).state
        val recovered = requireNotNull(
            TimerEngineMath.recoverPersisted(
                restoredRaw = started,
                savedPhaseEndElapsedMs = 0L,
                savedPhaseEndWallMs = wallStart,
                savedPhaseStartElapsedMs = 50_000L,
                savedPhaseStartWallMs = wallStart,
                nowElapsedMs = 65_000L,
                nowWallMs = wallStart + 15_000L,
            )
        )
        assertEquals(TimerPhase.PAUSED, recovered.phase)
        assertEquals(TimerPhase.WORK, recovered.pausedFromPhase)
        assertEquals(15_000L, recovered.elapsedInPhaseMs)
    }
}
