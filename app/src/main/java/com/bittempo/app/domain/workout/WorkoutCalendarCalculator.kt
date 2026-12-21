package com.bittempo.app.domain.workout

import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.WorkoutFeedback
import com.bittempo.app.domain.model.WorkoutLog
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class TrendPoint(
    val date: LocalDate,
    val value: Int,
    val feedback: WorkoutFeedback?,
)

data class CalendarMonthSummary(
    val monthActiveDays: Int,
    val monthSessionCount: Int,
    val cycleStreak: Int,
    val streakIntervalDays: Int,
    val totalSessionCount: Int,
)

object WorkoutCalendarCalculator {

    /**
     * Cycle-friendly streak calculation:
     * For an exercise done every N days (e.g. intervalDays = 2 for every other day),
     * rest days between sessions do NOT break the streak as long as gap <= intervalDays.
     */
    fun computeCycleStreak(
        completedDates: Set<LocalDate>,
        intervalDays: Int,
        today: LocalDate,
    ): Int {
        val safeGap = intervalDays.coerceAtLeast(1).toLong()
        val sortedDesc = completedDates
            .filter { !it.isAfter(today) }
            .sortedDescending()
        if (sortedDesc.isEmpty()) return 0

        if (ChronoUnit.DAYS.between(sortedDesc.first(), today) > safeGap) {
            return 0
        }

        var streak = 1
        var newer = sortedDesc.first()
        for (i in 1 until sortedDesc.size) {
            val older = sortedDesc[i]
            val gap = ChronoUnit.DAYS.between(older, newer)
            if (gap <= safeGap) {
                streak++
                newer = older
            } else {
                break
            }
        }
        return streak
    }

    /**
     * Returns future planned dates (including today if matching cycle) within [month]
     * for the given enabled workout alarms, respecting active skippedDate.
     */
    fun computePlannedDatesInMonth(
        month: YearMonth,
        alarms: List<PeriodicAlarm>,
        today: LocalDate,
    ): Set<LocalDate> {
        val startDay = month.atDay(1)
        val endDay = month.atEndOfMonth()
        val effectiveStart = if (startDay.isBefore(today)) today else startDay
        if (effectiveStart.isAfter(endDay)) return emptySet()

        val result = mutableSetOf<LocalDate>()
        for (alarm in alarms) {
            if (!alarm.enabled) continue
            val interval = alarm.intervalDays.coerceAtLeast(1).toLong()
            var day = effectiveStart
            while (!day.isAfter(endDay)) {
                val daysDiff = ChronoUnit.DAYS.between(alarm.startDate, day)
                if (daysDiff >= 0 && daysDiff % interval == 0L) {
                    if (alarm.skippedDate != day) {
                        result.add(day)
                    }
                }
                day = day.plusDays(1)
            }
        }
        return result
    }

    fun computeMonthSummary(
        allLogs: List<WorkoutLog>,
        month: YearMonth,
        intervalDays: Int,
        today: LocalDate,
    ): CalendarMonthSummary {
        val monthLogs = allLogs.filter { YearMonth.from(it.date) == month }
        val activeDays = monthLogs.map { it.date }.toSet().size
        val streak = computeCycleStreak(
            completedDates = allLogs.map { it.date }.toSet(),
            intervalDays = intervalDays,
            today = today,
        )
        return CalendarMonthSummary(
            monthActiveDays = activeDays,
            monthSessionCount = monthLogs.size,
            cycleStreak = streak,
            streakIntervalDays = intervalDays.coerceAtLeast(1),
            totalSessionCount = allLogs.size,
        )
    }

    fun computeTrendPoints(
        logs: List<WorkoutLog>,
        maxPoints: Int = 12,
    ): List<TrendPoint> {
        return logs
            .sortedWith(compareBy<WorkoutLog> { it.date }.thenBy { it.completedAtWallMs })
            .takeLast(maxPoints.coerceAtLeast(2))
            .map { log ->
                TrendPoint(
                    date = log.date,
                    value = log.targetValue,
                    feedback = log.feedback,
                )
            }
    }

    fun dominantFeedbackForDay(logs: List<WorkoutLog>): WorkoutFeedback? {
        return logs
            .sortedByDescending { it.completedAtWallMs }
            .firstOrNull { it.feedback != null }
            ?.feedback
    }
}
