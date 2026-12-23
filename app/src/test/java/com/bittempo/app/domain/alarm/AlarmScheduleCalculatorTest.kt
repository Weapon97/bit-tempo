package com.bittempo.app.domain.alarm

import com.bittempo.app.domain.model.PeriodicAlarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmScheduleCalculatorTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun instantOf(y: Int, m: Int, d: Int, h: Int, min: Int, sec: Int = 0) =
        ZonedDateTime.of(LocalDateTime.of(y, m, d, h, min, sec), zone).toInstant()

    @Test
    fun at01_every2DaysFromDec20() {
        val list = AlarmScheduleCalculator.computeUpcomingOccurrences(
            startDate = LocalDate.of(2026, 12, 20),
            alarmTime = LocalTime.of(18, 30),
            intervalDays = 2,
            now = instantOf(2026, 12, 20, 17, 0),
            count = 3,
            zone = zone,
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 22),
                LocalDate.of(2026, 12, 24),
            ),
            list.map { it.toLocalDate() },
        )
    }

    @Test
    fun at02_every3DaysFromDec20() {
        val list = AlarmScheduleCalculator.computeUpcomingOccurrences(
            startDate = LocalDate.of(2026, 12, 20),
            alarmTime = LocalTime.of(8, 0),
            intervalDays = 3,
            now = instantOf(2026, 12, 20, 7, 0),
            count = 3,
            zone = zone,
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 23),
                LocalDate.of(2026, 12, 26),
            ),
            list.map { it.toLocalDate() },
        )
    }

    @Test
    fun at03_futureStartDateStartsOnStartDate() {
        val next = AlarmScheduleCalculator.computeNextOccurrence(
            startDate = LocalDate.of(2026, 12, 25),
            alarmTime = LocalTime.of(18, 30),
            intervalDays = 2,
            now = instantOf(2026, 12, 20, 12, 0),
            zone = zone,
        )
        assertEquals(LocalDate.of(2026, 12, 25), next.toLocalDate())
        assertEquals(LocalTime.of(18, 30), next.toLocalTime())
    }

    @Test
    fun at04_pastStartDateFindsNearestFutureCycle() {
        val next = AlarmScheduleCalculator.computeNextOccurrence(
            startDate = LocalDate.of(2026, 12, 20),
            alarmTime = LocalTime.of(18, 30),
            intervalDays = 2,
            now = instantOf(2026, 12, 25, 9, 0),
            zone = zone,
        )
        assertEquals(LocalDate.of(2026, 12, 26), next.toLocalDate())
    }

    @Test
    fun at05_todayTimePassedJumpsToNextCycle() {
        val next = AlarmScheduleCalculator.computeNextOccurrence(
            startDate = LocalDate.of(2026, 12, 20),
            alarmTime = LocalTime.of(18, 30),
            intervalDays = 2,
            now = instantOf(2026, 12, 20, 19, 0),
            zone = zone,
        )
        assertEquals(LocalDate.of(2026, 12, 22), next.toLocalDate())

        // Exact trigger timestamp itself should advance to next cycle
        val afterExactTrigger = AlarmScheduleCalculator.computeNextOccurrence(
            startDate = LocalDate.of(2026, 12, 20),
            alarmTime = LocalTime.of(18, 30),
            intervalDays = 2,
            now = instantOf(2026, 12, 22, 18, 30),
            zone = zone,
        )
        assertEquals(LocalDate.of(2026, 12, 24), afterExactTrigger.toLocalDate())
    }

    @Test
    fun at06_crossMonthJan31Plus2IsFeb2() {
        val next = AlarmScheduleCalculator.computeNextOccurrence(
            startDate = LocalDate.of(2026, 1, 31),
            alarmTime = LocalTime.of(9, 0),
            intervalDays = 2,
            now = instantOf(2026, 1, 31, 9, 1),
            zone = zone,
        )
        assertEquals(LocalDate.of(2026, 2, 2), next.toLocalDate())
    }

    @Test
    fun at07_crossYearDec30Plus2IsJan1() {
        val next = AlarmScheduleCalculator.computeNextOccurrence(
            startDate = LocalDate.of(2026, 12, 30),
            alarmTime = LocalTime.of(18, 30),
            intervalDays = 2,
            now = instantOf(2026, 12, 30, 19, 0),
            zone = zone,
        )
        assertEquals(LocalDate.of(2027, 1, 1), next.toLocalDate())
    }

    @Test
    fun at08_leapDay2028Feb27Plus2IsFeb29AndMar2() {
        val list = AlarmScheduleCalculator.computeUpcomingOccurrences(
            startDate = LocalDate.of(2028, 2, 27),
            alarmTime = LocalTime.of(10, 0),
            intervalDays = 2,
            now = instantOf(2028, 2, 27, 10, 1),
            count = 2,
            zone = zone,
        )
        assertEquals(
            listOf(LocalDate.of(2028, 2, 29), LocalDate.of(2028, 3, 2)),
            list.map { it.toLocalDate() },
        )
    }

    @Test
    fun at09_at10_skipAndUndoRestoreOriginalCycle() {
        val baseAlarm = PeriodicAlarm(
            id = 1,
            alarmTime = LocalTime.of(18, 30),
            startDate = LocalDate.of(2026, 12, 20),
            intervalDays = 2,
            skippedDate = LocalDate.of(2026, 12, 22),
        )
        val beforeSkip = instantOf(2026, 12, 21, 12, 0)
        val skipped = AlarmScheduleCalculator.computeEffectiveSchedule(baseAlarm, beforeSkip, zone)
        assertEquals(LocalDate.of(2026, 12, 24), skipped.triggerDateTime.toLocalDate())
        assertEquals(LocalDate.of(2026, 12, 22), skipped.activeSkippedDate)

        // Undo skip before 12/22 18:30 -> restores 12/22
        val undone = AlarmScheduleCalculator.computeEffectiveSchedule(
            baseAlarm.copy(skippedDate = null),
            beforeSkip,
            zone,
        )
        assertEquals(LocalDate.of(2026, 12, 22), undone.triggerDateTime.toLocalDate())
        assertNull(undone.activeSkippedDate)

        // After 12/22 18:30 has passed -> skip marker automatically inactive
        val afterSkippedTime = instantOf(2026, 12, 22, 18, 31)
        val expiredSkip = AlarmScheduleCalculator.computeEffectiveSchedule(baseAlarm, afterSkippedTime, zone)
        assertEquals(LocalDate.of(2026, 12, 24), expiredSkip.triggerDateTime.toLocalDate())
        assertNull(expiredSkip.activeSkippedDate)
    }

    @Test
    fun at11_disableAndReenableDoesNotBackfillAndPreservesCycle() {
        val alarm = PeriodicAlarm(
            id = 1,
            alarmTime = LocalTime.of(18, 30),
            startDate = LocalDate.of(2026, 12, 20),
            intervalDays = 2,
        )
        // Re-enabled on Dec 23 -> next is Dec 24 (Dec 22 missed while disabled is not backfilled)
        val schedule = AlarmScheduleCalculator.computeEffectiveSchedule(
            alarm,
            instantOf(2026, 12, 23, 10, 0),
            zone,
        )
        assertEquals(LocalDate.of(2026, 12, 24), schedule.triggerDateTime.toLocalDate())
    }

    @Test
    fun at12_snoozeDoesNotShiftNextCycleAndDeduplicatesIfAtOrAfterNextNormal() {
        val snoozeTime = instantOf(2026, 12, 20, 18, 40).toEpochMilli()
        val alarm = PeriodicAlarm(
            id = 1,
            alarmTime = LocalTime.of(18, 30),
            startDate = LocalDate.of(2026, 12, 20),
            intervalDays = 2,
            snoozeUntil = snoozeTime,
        )
        val effective = AlarmScheduleCalculator.computeEffectiveSchedule(
            alarm,
            instantOf(2026, 12, 20, 18, 31),
            zone,
        )
        assertTrue(effective.isSnooze)
        assertEquals(snoozeTime, effective.triggerAtMillis)
        // Next normal occurrence remains 12/22 18:30, unchanged by snooze
        assertEquals(LocalDate.of(2026, 12, 22), effective.nextNormalDateTime.toLocalDate())
        assertEquals(LocalTime.of(18, 30), effective.nextNormalDateTime.toLocalTime())

        // If snooze >= next normal, drop snooze and use normal
        val overlappingSnooze = instantOf(2026, 12, 22, 18, 30).toEpochMilli()
        val dedup = AlarmScheduleCalculator.computeEffectiveSchedule(
            alarm.copy(snoozeUntil = overlappingSnooze),
            instantOf(2026, 12, 22, 18, 25),
            zone,
        )
        assertFalse(dedup.isSnooze)
        assertEquals(LocalDate.of(2026, 12, 22), dedup.triggerDateTime.toLocalDate())
    }

    @Test
    fun postponingAfterSkipUsesTheNextActualTrainingDay() {
        val alarm = PeriodicAlarm(
            alarmTime = LocalTime.of(18, 30),
            startDate = LocalDate.of(2026, 12, 20),
            intervalDays = 2,
            skippedDate = LocalDate.of(2026, 12, 22),
        )
        val now = instantOf(2026, 12, 21, 12, 0)
        val postponed = AlarmScheduleCalculator.computePostponedStartDate(alarm, now = now, zone = zone)
        assertEquals(LocalDate.of(2026, 12, 25), postponed)
    }

    @Test
    fun postponeByOneDay_shiftsNextOccurrenceAndPreservesIntervalSpacing() {
        val everyOtherDay = PeriodicAlarm(
            id = 10,
            alarmTime = LocalTime.of(18, 30),
            startDate = LocalDate.of(2026, 12, 20),
            intervalDays = 2,
        )
        // Next normal from Dec 20 19:00 is Dec 22 -> postpone 1 day -> Dec 23, then Dec 25
        val newStart = AlarmScheduleCalculator.computePostponedStartDate(
            alarm = everyOtherDay,
            postponeDays = 1,
            now = instantOf(2026, 12, 20, 19, 0),
            zone = zone,
        )
        assertEquals(LocalDate.of(2026, 12, 23), newStart)

        val upcoming = AlarmScheduleCalculator.computeUpcomingOccurrences(
            startDate = newStart,
            alarmTime = everyOtherDay.alarmTime,
            intervalDays = everyOtherDay.intervalDays,
            now = instantOf(2026, 12, 20, 19, 0),
            count = 2,
            zone = zone,
        )
        assertEquals(
            listOf(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 25)),
            upcoming.map { it.toLocalDate() },
        )
    }
}
