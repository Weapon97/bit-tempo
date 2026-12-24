package com.bittempo.app.domain.alarm

import com.bittempo.app.domain.model.PeriodicAlarm
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class EffectiveSchedule(
    val triggerAtMillis: Long,
    val triggerDateTime: ZonedDateTime,
    val isSnooze: Boolean,
    val nextNormalDateTime: ZonedDateTime,
    val activeSkippedDate: LocalDate?,
)

object AlarmScheduleCalculator {

    private val time24Formatter = DateTimeFormatter.ofPattern("HH:mm")
    private val time12Formatter = DateTimeFormatter.ofPattern("a h:mm")

    /**
     * Finds the earliest scheduled occurrence on the cycle:
     *   date(N) = startDate + (N - 1) * intervalDays (N >= 1)
     * strictly after [now], optionally skipping [skipDate].
     */
    fun computeNextOccurrence(
        startDate: LocalDate,
        alarmTime: LocalTime,
        intervalDays: Int,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
        skipDate: LocalDate? = null,
    ): ZonedDateTime {
        val safeInterval = intervalDays.coerceAtLeast(1).toLong()
        val nowZoned = now.atZone(zone)
        val nowDate = nowZoned.toLocalDate()

        var step: Long = if (nowDate.isAfter(startDate)) {
            val daysDiff = ChronoUnit.DAYS.between(startDate, nowDate)
            ((daysDiff / safeInterval) - 1L).coerceAtLeast(0L)
        } else {
            0L
        }

        while (true) {
            val candidateDate = startDate.plusDays(step * safeInterval)
            val candidateZdt = ZonedDateTime.of(candidateDate, alarmTime, zone)
            if (candidateZdt.toInstant().isAfter(now)) {
                if (skipDate == null || candidateDate != skipDate) {
                    return candidateZdt
                }
            }
            step++
        }
    }

    /**
     * Checks whether [skippedDate] is still a valid future planned occurrence on this alarm's cycle.
     */
    fun isSkippedDateActive(
        startDate: LocalDate,
        alarmTime: LocalTime,
        intervalDays: Int,
        skippedDate: LocalDate?,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        if (skippedDate == null) return false
        val safeInterval = intervalDays.coerceAtLeast(1).toLong()
        val daysDiff = ChronoUnit.DAYS.between(startDate, skippedDate)
        if (daysDiff < 0 || daysDiff % safeInterval != 0L) return false
        val skippedZdt = ZonedDateTime.of(skippedDate, alarmTime, zone)
        return skippedZdt.toInstant().isAfter(now)
    }

    /**
     * Computes the effective next schedule taking into account skippedDate and snoozeUntil.
     * Per PRD 3.8: if snoozeUntil >= nextNormal, keep normal reminder to avoid duplicates.
     */
    fun computeEffectiveSchedule(
        alarm: PeriodicAlarm,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): EffectiveSchedule {
        val activeSkip = if (
            isSkippedDateActive(
                startDate = alarm.startDate,
                alarmTime = alarm.alarmTime,
                intervalDays = alarm.intervalDays,
                skippedDate = alarm.skippedDate,
                now = now,
                zone = zone,
            )
        ) alarm.skippedDate else null

        val nextNormal = computeNextOccurrence(
            startDate = alarm.startDate,
            alarmTime = alarm.alarmTime,
            intervalDays = alarm.intervalDays,
            now = now,
            zone = zone,
            skipDate = activeSkip,
        )
        val nextNormalMillis = nextNormal.toInstant().toEpochMilli()
        val nowMillis = now.toEpochMilli()

        val snooze = alarm.snoozeUntil
        if (snooze != null && snooze > nowMillis && snooze < nextNormalMillis) {
            return EffectiveSchedule(
                triggerAtMillis = snooze,
                triggerDateTime = Instant.ofEpochMilli(snooze).atZone(zone),
                isSnooze = true,
                nextNormalDateTime = nextNormal,
                activeSkippedDate = activeSkip,
            )
        }

        return EffectiveSchedule(
            triggerAtMillis = nextNormalMillis,
            triggerDateTime = nextNormal,
            isSnooze = false,
            nextNormalDateTime = nextNormal,
            activeSkippedDate = activeSkip,
        )
    }

    /**
     * Returns the next planned date ignoring any skip (useful to determine what date
     * clicking "跳过下一次" will skip).
     */
    fun computeNextUnskippedDate(
        alarm: PeriodicAlarm,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): LocalDate = computeNextOccurrence(
        startDate = alarm.startDate,
        alarmTime = alarm.alarmTime,
        intervalDays = alarm.intervalDays,
        now = now,
        zone = zone,
        skipDate = null,
    ).toLocalDate()

    /**
     * Postpones the next planned occurrence by [postponeDays] (default 1 day for fatigue recovery),
     * returning the new cycle startDate so subsequent intervals stay evenly spaced from the recovery day.
     */
    fun computePostponedStartDate(
        alarm: PeriodicAlarm,
        postponeDays: Int = 1,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): LocalDate {
        val nextNormalDate = computeNextOccurrence(
            startDate = alarm.startDate,
            alarmTime = alarm.alarmTime,
            intervalDays = alarm.intervalDays,
            now = now,
            zone = zone,
            skipDate = alarm.skippedDate,
        ).toLocalDate()
        return nextNormalDate.plusDays(postponeDays.coerceAtLeast(1).toLong())
    }

    /**
     * Resolves the planned cycle occurrence closest to [now] when a trigger intent lacks
     * an explicit scheduled timestamp (e.g. a pending alarm created before DB v6).
     */
    fun findTriggeredOccurrence(
        startDate: LocalDate,
        alarmTime: LocalTime,
        intervalDays: Int,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ZonedDateTime {
        val safeInterval = intervalDays.coerceAtLeast(1).toLong()
        val nowZdt = now.atZone(zone)
        val nowDate = nowZdt.toLocalDate()
        val nowMs = now.toEpochMilli()

        val candidates = (-1L..1L)
            .map { nowDate.plusDays(it) }
            .filter { day ->
                val diff = ChronoUnit.DAYS.between(startDate, day)
                diff >= 0 && diff % safeInterval == 0L
            }
            .map { day -> ZonedDateTime.of(day, alarmTime, zone) }

        return candidates.minByOrNull { kotlin.math.abs(it.toInstant().toEpochMilli() - nowMs) }
            ?: ZonedDateTime.of(nowDate, alarmTime, zone)
    }

    /**
     * Computes the next N planned occurrences starting from [now] (for preview).
     */
    fun computeUpcomingOccurrences(
        startDate: LocalDate,
        alarmTime: LocalTime,
        intervalDays: Int,
        now: Instant,
        count: Int = 3,
        zone: ZoneId = ZoneId.systemDefault(),
        skipDate: LocalDate? = null,
    ): List<ZonedDateTime> {
        val result = mutableListOf<ZonedDateTime>()
        var cursor = now
        repeat(count) {
            val next = computeNextOccurrence(
                startDate = startDate,
                alarmTime = alarmTime,
                intervalDays = intervalDays,
                now = cursor,
                zone = zone,
                skipDate = skipDate,
            )
            result.add(next)
            cursor = next.toInstant()
        }
        return result
    }

    fun formatIntervalLabel(intervalDays: Int): String = when (intervalDays) {
        1 -> "每天"
        2 -> "每 2 天（隔一天）"
        3 -> "每 3 天（隔两天）"
        else -> "每 $intervalDays 天"
    }

    fun formatTime(time: LocalTime, use24Hour: Boolean = true): String =
        if (use24Hour) time.format(time24Formatter) else time.format(time12Formatter)

    fun formatShortDate(date: LocalDate, referenceYear: Int = LocalDate.now().year): String {
        return if (date.year == referenceYear) {
            "${date.monthValue} 月 ${date.dayOfMonth} 日"
        } else {
            "${date.year} 年 ${date.monthValue} 月 ${date.dayOfMonth} 日"
        }
    }

    fun formatDateWithTime(
        dateTime: ZonedDateTime,
        use24Hour: Boolean = true,
        referenceYear: Int = LocalDate.now().year,
    ): String {
        return "${formatShortDate(dateTime.toLocalDate(), referenceYear)} ${formatTime(dateTime.toLocalTime(), use24Hour)}"
    }

    fun formatRelativeRemaining(targetMillis: Long, nowMillis: Long): String {
        val diffMillis = (targetMillis - nowMillis).coerceAtLeast(0L)
        val totalMinutes = (diffMillis + 59_999L) / 60_000L
        if (totalMinutes <= 1L) {
            return if (diffMillis < 60_000L) "不足 1 分钟" else "1 分钟"
        }
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60

        return buildString {
            if (days > 0) append("$days 天 ")
            if (hours > 0) append("$hours 小时 ")
            if (minutes > 0 && days == 0L) append("$minutes 分钟")
            else if (minutes > 0 && hours == 0L) append("$minutes 分钟")
        }.trim().ifEmpty { "不足 1 分钟" }
    }
}
