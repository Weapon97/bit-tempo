package com.bittempo.app.domain.workout

import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRunSnapshot
import com.bittempo.app.domain.timer.TimerEngineMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class WorkoutCompletionTest {
    private val timed = TimerPreset(
        id = 42, name = "悬垂", prepareSec = 0, workSec = 10, sets = 1, taskType = TaskType.WORKOUT,
    )
    private val midnight = Instant.parse("2026-12-23T16:00:00Z").toEpochMilli()
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun start(preset: TimerPreset) = TimerEngineMath.start(
        TimerRunSnapshot.fromPreset(preset), nowElapsedMs = 0L, nowWallMs = midnight - 10_000,
    ).state

    @Test
    fun onlyFinishedWorkoutsCreateLogs() {
        val running = start(timed)
        assertNull(running.completedWorkout(midnight))
        assertNull(running.completedLifeTimer(midnight))
        assertNull(TimerEngineMath.pause(running, 5000).state.completedWorkout(midnight))
        val ordinary = TimerEngineMath.tick(start(timed.copy(taskType = TaskType.LIFE)), 10_000).state
        assertNull(ordinary.completedWorkout(midnight))
        assertFalse(ordinary.hasTimerEntry)

        val lifeLog = requireNotNull(ordinary.completedLifeTimer(midnight, zone))
        assertEquals(LocalDate.of(2026, 12, 24), lifeLog.date)
        assertEquals(42L, lifeLog.presetId)
        assertEquals("悬垂", lifeLog.presetName)
        assertEquals(10L, lifeLog.totalDurationSec)
        assertEquals(1, lifeLog.completedSets)
        assertTrue(lifeLog.runTaskId.isNotBlank())
    }

    @Test
    fun finishedRunKeepsAnEntryAndUsesTheLocalCompletionDate() {
        val finished = TimerEngineMath.tick(start(timed), 10_000).state
        assertTrue(finished.hasTimerEntry)
        assertFalse(finished.isActive)
        val log = requireNotNull(finished.completedWorkout(midnight, zone))
        assertEquals(LocalDate.of(2026, 12, 24), log.date)
        assertEquals(42L, log.presetId)
        assertEquals("悬垂", log.presetName)
        assertEquals(10L, log.totalDurationSec)
        assertEquals(1, log.completedSets)
        assertNull(log.feedback)
        assertNull(log.actualTotalReps)
    }

    @Test
    fun freeRepsSaveAfterCooldownAndSupportLastSetCorrection() {
        val preset = timed.copy(
            exerciseMode = ExerciseMode.REPS, tempoEnabled = false,
            sets = 2, targetReps = 5, restSec = 5, cooldownSec = 3,
        )
        val rest = TimerEngineMath.completeCurrentSet(start(preset), 12_000).state
        val corrected = TimerEngineMath.updateCompletedReps(rest, 1, 4)
        val second = TimerEngineMath.tick(corrected, 17_000).state
        val cooldown = TimerEngineMath.completeCurrentSet(second, 32_000).state
        assertNull(cooldown.completedWorkout(midnight))
        val finished = TimerEngineMath.tick(cooldown, 35_000).state
        val log = requireNotNull(finished.completedWorkout(midnight))
        assertEquals(35L, log.totalDurationSec)
        assertEquals(9, log.actualTotalReps)
        assertEquals(7, TimerEngineMath.updateCompletedReps(finished, 2, 3).actualTotalReps)
    }
}
