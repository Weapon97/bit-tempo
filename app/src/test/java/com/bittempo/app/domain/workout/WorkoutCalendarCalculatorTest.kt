package com.bittempo.app.domain.workout

import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.WorkoutFeedback
import com.bittempo.app.domain.model.WorkoutLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class WorkoutCalendarCalculatorTest {

    @Test
    fun cycleStreak_everyOtherDayPreservesStreakThroughRestDays() {
        val today = LocalDate.of(2026, 12, 21)
        // Trained Dec 16, Dec 18, Dec 20 (yesterday is rest gap of 1 day -> still active!)
        val dates = setOf(
            LocalDate.of(2026, 12, 16),
            LocalDate.of(2026, 12, 18),
            LocalDate.of(2026, 12, 20),
        )
        assertEquals(3, WorkoutCalendarCalculator.computeCycleStreak(dates, intervalDays = 2, today = today))

        // Gap > 2 days breaks streak at Dec 18
        val broken = setOf(
            LocalDate.of(2026, 12, 14), // gap 4 from Dec 18
            LocalDate.of(2026, 12, 18),
            LocalDate.of(2026, 12, 20),
        )
        assertEquals(2, WorkoutCalendarCalculator.computeCycleStreak(broken, intervalDays = 2, today = today))

        // Idle for 3 days (last Dec 18, today Dec 21 -> gap 3 > 2) resets to 0
        val stale = setOf(LocalDate.of(2026, 12, 18))
        assertEquals(0, WorkoutCalendarCalculator.computeCycleStreak(stale, intervalDays = 2, today = today))
    }

    @Test
    fun cycleStreak_dailyIntervalRequiresConsecutiveDays() {
        val today = LocalDate.of(2026, 12, 21)
        val dates = setOf(
            LocalDate.of(2026, 12, 19),
            LocalDate.of(2026, 12, 20),
            LocalDate.of(2026, 12, 21),
        )
        assertEquals(3, WorkoutCalendarCalculator.computeCycleStreak(dates, intervalDays = 1, today = today))

        val gapped = setOf(
            LocalDate.of(2026, 12, 18),
            LocalDate.of(2026, 12, 20),
            LocalDate.of(2026, 12, 21),
        )
        assertEquals(2, WorkoutCalendarCalculator.computeCycleStreak(gapped, intervalDays = 1, today = today))
    }

    @Test
    fun computePlannedDatesInMonth_respectsTodayAndSkippedDate() {
        val month = YearMonth.of(2026, 12)
        val today = LocalDate.of(2026, 12, 21)
        val alarm = PeriodicAlarm(
            id = 1,
            name = "吊单杠",
            alarmTime = LocalTime.of(18, 30),
            startDate = LocalDate.of(2026, 12, 20),
            intervalDays = 2,
            enabled = true,
            skippedDate = LocalDate.of(2026, 12, 24),
        )
        val planned = WorkoutCalendarCalculator.computePlannedDatesInMonth(month, listOf(alarm), today)
        // Expected: Dec 22, 26, 28, 30 (Dec 20 before today, Dec 24 skipped)
        assertFalse(LocalDate.of(2026, 12, 20) in planned)
        assertTrue(LocalDate.of(2026, 12, 22) in planned)
        assertFalse(LocalDate.of(2026, 12, 24) in planned)
        assertTrue(LocalDate.of(2026, 12, 26) in planned)
        assertTrue(LocalDate.of(2026, 12, 28) in planned)
        assertTrue(LocalDate.of(2026, 12, 30) in planned)
        assertEquals(4, planned.size)
    }

    @Test
    fun computeTrendPoints_sortsChronologicallyAndTrimsToMaxPoints() {
        val logs = (1..5).map { idx ->
            WorkoutLog(
                id = idx.toLong(),
                presetId = 1,
                presetName = "悬垂",
                date = LocalDate.of(2026, 12, 20 - idx), // inserted newest first
                completedAtWallMs = idx * 1000L,
                exerciseMode = ExerciseMode.TIME,
                completedSets = 5,
                targetValue = 40 - idx * 5,
                feedback = WorkoutFeedback.EASY,
            )
        }
        val points = WorkoutCalendarCalculator.computeTrendPoints(logs, maxPoints = 3)
        assertEquals(3, points.size)
        // Should be Dec 17 (25), Dec 18 (30), Dec 19 (35)
        assertEquals(listOf(LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 19)), points.map { it.date })
        assertEquals(listOf(25, 30, 35), points.map { it.value })
    }
}
