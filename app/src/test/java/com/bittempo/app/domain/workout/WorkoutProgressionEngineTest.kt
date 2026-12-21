package com.bittempo.app.domain.workout

import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TempoConfig
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.WorkoutFeedback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutProgressionEngineTest {

    private fun timeWorkout(
        workSec: Int = 25,
        restSec: Int = 60,
        step: Int = 5,
        cap: Int? = null,
    ) = TimerPreset(
        id = 1,
        name = "主动悬垂",
        workSec = workSec,
        restSec = restSec,
        sets = 5,
        taskType = TaskType.WORKOUT,
        exerciseMode = ExerciseMode.TIME,
        progressionStep = step,
        maxTargetValue = cap,
    )

    private fun repsWorkout(
        targetReps: Int = 5,
        restSec: Int = 90,
        step: Int = 1,
        cap: Int? = null,
    ) = TimerPreset(
        id = 2,
        name = "离心引体",
        restSec = restSec,
        sets = 3,
        taskType = TaskType.WORKOUT,
        exerciseMode = ExerciseMode.REPS,
        targetReps = targetReps,
        tempoConfig = TempoConfig(repPrepSec = 2, repActionSec = 4),
        progressionStep = step,
        maxTargetValue = cap,
    )

    @Test
    fun timeMode_easyProgressesAndHitsCapWithHint() {
        val easy = WorkoutProgressionEngine.computeProgression(timeWorkout(workSec = 25, step = 5), WorkoutFeedback.EASY)
        assertEquals(30, easy.updatedPreset.workSec)
        assertFalse(easy.reachedCap)
        assertFalse(easy.recommendPostponeAlarm)

        val capped = WorkoutProgressionEngine.computeProgression(timeWorkout(workSec = 58, step = 5, cap = 60), WorkoutFeedback.EASY)
        assertEquals(60, capped.updatedPreset.workSec)
        assertTrue(capped.reachedCap)
        assertNotNull(capped.capHintText)
    }

    @Test
    fun timeMode_justRightKeepsCurrentParameters() {
        val preset = timeWorkout(workSec = 30, restSec = 60)
        val result = WorkoutProgressionEngine.computeProgression(preset, WorkoutFeedback.JUST_RIGHT)
        assertEquals(30, result.updatedPreset.workSec)
        assertEquals(60, result.updatedPreset.restSec)
        assertFalse(result.recommendPostponeAlarm)
    }

    @Test
    fun timeMode_hardReducesDurationOrIncreasesRestAtFloor() {
        val reduced = WorkoutProgressionEngine.computeProgression(timeWorkout(workSec = 25, step = 5), WorkoutFeedback.HARD)
        assertEquals(20, reduced.updatedPreset.workSec)
        assertEquals(60, reduced.updatedPreset.restSec)
        assertTrue(reduced.recommendPostponeAlarm)

        val floored = WorkoutProgressionEngine.computeProgression(timeWorkout(workSec = 5, restSec = 60, step = 5), WorkoutFeedback.HARD)
        assertEquals(5, floored.updatedPreset.workSec)
        assertEquals(75, floored.updatedPreset.restSec)
        assertTrue(floored.recommendPostponeAlarm)
    }

    @Test
    fun repsMode_easyJustRightHardAndFloor() {
        val easy = WorkoutProgressionEngine.computeProgression(repsWorkout(targetReps = 5, step = 1), WorkoutFeedback.EASY)
        assertEquals(6, easy.updatedPreset.targetReps)
        assertFalse(easy.reachedCap)

        val capped = WorkoutProgressionEngine.computeProgression(repsWorkout(targetReps = 7, step = 2, cap = 8), WorkoutFeedback.EASY)
        assertEquals(8, capped.updatedPreset.targetReps)
        assertTrue(capped.reachedCap)
        assertNotNull(capped.capHintText)

        val keep = WorkoutProgressionEngine.computeProgression(repsWorkout(targetReps = 5), WorkoutFeedback.JUST_RIGHT)
        assertEquals(5, keep.updatedPreset.targetReps)

        val reduced = WorkoutProgressionEngine.computeProgression(repsWorkout(targetReps = 5, step = 1), WorkoutFeedback.HARD)
        assertEquals(4, reduced.updatedPreset.targetReps)
        assertTrue(reduced.recommendPostponeAlarm)

        val floored = WorkoutProgressionEngine.computeProgression(repsWorkout(targetReps = 1, restSec = 90, step = 1), WorkoutFeedback.HARD)
        assertEquals(1, floored.updatedPreset.targetReps)
        assertEquals(105, floored.updatedPreset.restSec)
        assertTrue(floored.recommendPostponeAlarm)
    }

    @Test
    fun suggestFeedbackFromActualReps() {
        assertEquals(
            WorkoutFeedback.HARD,
            WorkoutProgressionEngine.suggestFeedbackFromReps(5, 3, mapOf(1 to 5, 2 to 4, 3 to 5)),
        )
        assertEquals(
            WorkoutFeedback.EASY,
            WorkoutProgressionEngine.suggestFeedbackFromReps(5, 3, mapOf(1 to 5, 2 to 6, 3 to 5)),
        )
        assertNull(
            WorkoutProgressionEngine.suggestFeedbackFromReps(5, 3, mapOf(1 to 5, 2 to 5, 3 to 5)),
        )
    }
}
