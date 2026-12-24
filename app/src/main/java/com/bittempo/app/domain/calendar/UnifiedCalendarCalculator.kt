package com.bittempo.app.domain.calendar

import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.model.AlarmEvent
import com.bittempo.app.domain.model.AlarmEventStatus
import com.bittempo.app.domain.model.CalendarScene
import com.bittempo.app.domain.model.DurationSource
import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.LifeTimerLog
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.WorkoutLog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

data class WorkoutFilter(
    val presetId: Long? = null,
    val presetName: String? = null,
    val label: String = "全部训练",
) {
    val isSingleExercise: Boolean
        get() = presetId != null || presetName != null
}

enum class CalendarDotKind {
    LIFE_RECORD,
    LIFE_PLAN,
    WORKOUT_RECORD,
    WORKOUT_PLAN,
}

data class CalendarDayMarker(
    val dots: List<CalendarDotKind>,
    val lifeRecordCount: Int,
    val workoutRecordCount: Int,
    val pendingPlanCount: Int,
)

sealed interface CalendarTimelineItem {
    val itemKey: String
    val taskType: TaskType
    val date: LocalDate
    val sortTimeMs: Long?
    val tieOrder: Int

    data class PlannedReminder(
        val alarm: PeriodicAlarm,
        val linkedPreset: TimerPreset?,
        override val taskType: TaskType,
        override val date: LocalDate,
        val triggerAtWallMs: Long,
        val isSnooze: Boolean,
    ) : CalendarTimelineItem {
        override val itemKey: String = "plan-${alarm.id}-${if (isSnooze) "snooze" else "normal"}-$triggerAtWallMs"
        override val sortTimeMs: Long = triggerAtWallMs
        override val tieOrder: Int = 3
    }

    data class AlarmHistory(
        val event: AlarmEvent,
        val alarmExists: Boolean,
    ) : CalendarTimelineItem {
        override val itemKey: String = "alarm-event-${event.eventKey}"
        override val taskType: TaskType = event.taskType
        override val date: LocalDate = event.date
        override val sortTimeMs: Long = if (event.status == AlarmEventStatus.SKIPPED) {
            event.scheduledAtWallMs
        } else {
            event.occurredAtWallMs
        }
        override val tieOrder: Int = if (event.status == AlarmEventStatus.SKIPPED) 2 else 0
    }

    data class LifeTimerRecord(
        val log: LifeTimerLog,
    ) : CalendarTimelineItem {
        override val itemKey: String = "life-timer-${log.id}-${log.runTaskId}"
        override val taskType: TaskType = TaskType.LIFE
        override val date: LocalDate = log.date
        override val sortTimeMs: Long = log.completedAtWallMs
        override val tieOrder: Int = 1
    }

    data class WorkoutRecord(
        val log: WorkoutLog,
    ) : CalendarTimelineItem {
        override val itemKey: String = "workout-${log.id}"
        override val taskType: TaskType = TaskType.WORKOUT
        override val date: LocalDate = log.date
        override val sortTimeMs: Long? = if (log.hasRecordedTime) log.completedAtWallMs else null
        override val tieOrder: Int = 1
    }
}

data class DayWorkoutSummary(
    val sessionCount: Int,
    val totalKnownDurationSec: Long,
    val knownDurationCount: Int,
    val hasEstimated: Boolean,
    val hasUnknown: Boolean,
) {
    fun formatText(): String {
        if (knownDurationCount == 0) {
            return "$sessionCount 次训练 · 用时未记录"
        }
        val durationText = UnifiedCalendarCalculator.formatCalendarDuration(totalKnownDurationSec)
        val totalPrefix = if (hasEstimated) "共约" else "共"
        return if (hasUnknown) {
            "$sessionCount 次训练 · $totalPrefix $durationText（仅计 $knownDurationCount 条有用时记录）"
        } else {
            "$sessionCount 次训练 · $totalPrefix $durationText"
        }
    }
}

data class DayTimelineResult(
    val chronologicalItems: List<CalendarTimelineItem>,
    val workoutLogs: List<CalendarTimelineItem.WorkoutRecord>,
    val plannedReminders: List<CalendarTimelineItem.PlannedReminder>,
    val alarmHistory: List<CalendarTimelineItem.AlarmHistory>,
    val workoutSummary: DayWorkoutSummary?,
) {
    val isEmptyForWorkout: Boolean
        get() = workoutLogs.isEmpty() && plannedReminders.isEmpty() && alarmHistory.isEmpty()
}

private data class GeneratedRangeSchedule(
    val plannedByDate: Map<LocalDate, List<CalendarTimelineItem.PlannedReminder>>,
    val fallbackSkipsByDate: Map<LocalDate, List<CalendarTimelineItem.AlarmHistory>>,
)

object UnifiedCalendarCalculator {

    fun shiftMonthKeepingDay(
        currentDate: LocalDate,
        preferredDayOfMonth: Int,
        monthDelta: Long,
    ): LocalDate {
        val targetMonth = YearMonth.from(currentDate).plusMonths(monthDelta)
        val clampedDay = preferredDayOfMonth.coerceIn(1, targetMonth.lengthOfMonth())
        return targetMonth.atDay(clampedDay)
    }

    /**
     * Manual entry CTA label per PRD 6.5:
     * Driven by whether ANY workout exists on [selectedDate] (unfiltered),
     * so single-exercise filtering never mislabels a trained day as missed.
     */
    fun manualEntryButtonLabel(
        scene: CalendarScene,
        selectedDate: LocalDate,
        today: LocalDate,
        hasAnyWorkoutOnDate: Boolean,
    ): String? {
        if (scene != CalendarScene.WORKOUT) return null
        if (selectedDate.isAfter(today)) return null
        return when {
            hasAnyWorkoutOnDate -> "添加记录"
            selectedDate.isBefore(today) -> "补记训练"
            else -> "记录训练"
        }
    }

    fun isManualWorkoutTimeAllowed(
        targetDate: LocalDate,
        selectedTime: LocalTime,
        now: ZonedDateTime,
    ): Boolean {
        val today = now.toLocalDate()
        if (targetDate.isAfter(today)) return false
        if (targetDate == today && selectedTime.isAfter(now.toLocalTime())) return false
        return true
    }

    fun estimateManualWorkoutDuration(
        pickedPreset: TimerPreset?,
        exerciseMode: ExerciseMode,
        completedSets: Int,
        targetValue: Int,
    ): Pair<Long, DurationSource> {
        val sets = completedSets.coerceAtLeast(1)
        val target = targetValue.coerceAtLeast(1)
        return when (exerciseMode) {
            ExerciseMode.TIME -> {
                val estSec = if (pickedPreset != null && pickedPreset.exerciseMode == ExerciseMode.TIME) {
                    val prepare = pickedPreset.prepareSec.toLong()
                    val work = sets.toLong() * target.toLong()
                    val rest = pickedPreset.restSec.toLong() * (sets - 1).coerceAtLeast(0).toLong()
                    val cooldown = pickedPreset.cooldownSec.toLong()
                    prepare + work + rest + cooldown
                } else {
                    sets.toLong() * target.toLong()
                }
                if (estSec > 0L) estSec to DurationSource.ESTIMATED else 0L to DurationSource.UNKNOWN
            }
            ExerciseMode.REPS -> {
                if (pickedPreset != null && pickedPreset.isTempoRepsMode) {
                    val prepare = pickedPreset.prepareSec.toLong()
                    val perSetWork = target.toLong() * pickedPreset.tempoConfig.repCycleSec.toLong()
                    val work = sets.toLong() * perSetWork
                    val rest = pickedPreset.restSec.toLong() * (sets - 1).coerceAtLeast(0).toLong()
                    val cooldown = pickedPreset.cooldownSec.toLong()
                    val estSec = prepare + work + rest + cooldown
                    if (estSec > 0L) estSec to DurationSource.ESTIMATED else 0L to DurationSource.UNKNOWN
                } else {
                    0L to DurationSource.UNKNOWN
                }
            }
        }
    }

    fun formatCalendarDuration(totalSeconds: Long): String {
        val clamped = totalSeconds.coerceAtLeast(0L)
        val hours = clamped / 3600L
        val minutes = (clamped % 3600L) / 60L
        val seconds = clamped % 60L
        return when {
            hours > 0L && minutes > 0L && seconds > 0L -> "$hours 小时 $minutes 分 $seconds 秒"
            hours > 0L && minutes > 0L -> "$hours 小时 $minutes 分钟"
            hours > 0L && seconds > 0L -> "$hours 小时 $seconds 秒"
            hours > 0L -> "$hours 小时"
            minutes > 0L && seconds > 0L -> "$minutes 分 $seconds 秒"
            minutes > 0L -> "$minutes 分钟"
            else -> "$seconds 秒"
        }
    }

    fun buildWorkoutFilterOptions(
        workoutPresets: List<TimerPreset>,
        workoutLogs: List<WorkoutLog>,
    ): List<WorkoutFilter> {
        val list = mutableListOf(WorkoutFilter(null, null, "全部训练"))
        workoutPresets.forEach { preset ->
            list.add(WorkoutFilter(preset.id, preset.name, preset.name))
        }
        val activeIds = workoutPresets.map { it.id }.toSet()
        val archivedNames = workoutLogs
            .filter { it.presetId == null || it.presetId !in activeIds }
            .map { it.presetName }
            .distinct()
        archivedNames.forEach { name ->
            if (list.none { it.label == name }) {
                list.add(WorkoutFilter(null, name, name))
            }
        }
        return list
    }

    fun resolveEffectiveWorkoutFilter(
        selected: WorkoutFilter,
        options: List<WorkoutFilter>,
        presetsById: Map<Long, TimerPreset>,
    ): WorkoutFilter {
        return selected.presetId?.let { id ->
            options.firstOrNull { it.presetId == id }
                ?: presetsById[id]?.let { WorkoutFilter(id, it.name, it.name) }
        } ?: selected
    }

    fun filterWorkoutLogs(
        workoutLogs: List<WorkoutLog>,
        filter: WorkoutFilter,
    ): List<WorkoutLog> = when {
        filter.presetId != null -> workoutLogs.filter { it.presetId == filter.presetId }
        filter.presetName != null -> workoutLogs.filter { it.presetName == filter.presetName }
        else -> workoutLogs
    }

    fun filterWorkoutAlarms(
        alarms: List<PeriodicAlarm>,
        presetsById: Map<Long, TimerPreset>,
        filter: WorkoutFilter,
    ): List<PeriodicAlarm> = when {
        filter.presetId != null -> alarms.filter { it.enabled && it.timerPresetId == filter.presetId }
        filter.presetName != null -> emptyList()
        else -> alarms.filter { it.enabled && it.effectiveTaskType(presetsById[it.timerPresetId]) == TaskType.WORKOUT }
    }

    fun computeDayWorkoutSummary(logs: List<WorkoutLog>): DayWorkoutSummary? {
        if (logs.isEmpty()) return null
        var knownDurationSec = 0L
        var knownCount = 0
        var hasEstimated = false
        var hasUnknown = false

        for (log in logs) {
            val isKnown = log.durationSource != DurationSource.UNKNOWN && log.totalDurationSec > 0L
            if (isKnown) {
                knownDurationSec += log.totalDurationSec
                knownCount++
                if (log.durationSource == DurationSource.ESTIMATED) {
                    hasEstimated = true
                }
            } else {
                hasUnknown = true
            }
        }
        return DayWorkoutSummary(
            sessionCount = logs.size,
            totalKnownDurationSec = knownDurationSec,
            knownDurationCount = knownCount,
            hasEstimated = hasEstimated,
            hasUnknown = hasUnknown,
        )
    }

    fun computeMonthMarkers(
        month: YearMonth,
        scene: CalendarScene,
        workoutFilter: WorkoutFilter,
        alarms: List<PeriodicAlarm>,
        presetsById: Map<Long, TimerPreset>,
        workoutLogs: List<WorkoutLog>,
        alarmEvents: List<AlarmEvent>,
        lifeTimerLogs: List<LifeTimerLog>,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Map<LocalDate, CalendarDayMarker> {
        val start = month.atDay(1)
        val end = month.atEndOfMonth()
        val today = now.atZone(zone).toLocalDate()
        val alarmsById = alarms.associateBy { it.id }

        val schedule = generateRangeSchedule(
            rangeStart = start,
            rangeEnd = end,
            alarms = alarms,
            presetsById = presetsById,
            alarmEvents = alarmEvents,
            now = now,
            zone = zone,
        )

        val scopedWorkoutLogs = if (scene == CalendarScene.WORKOUT) {
            filterWorkoutLogs(workoutLogs, workoutFilter)
        } else {
            workoutLogs
        }
        val workoutsByDate = scopedWorkoutLogs
            .filter { !it.date.isBefore(start) && !it.date.isAfter(end) && !it.date.isAfter(today) }
            .groupBy { it.date }

        val lifeTimersByDate = lifeTimerLogs
            .filter { !it.date.isBefore(start) && !it.date.isAfter(end) && !it.date.isAfter(today) }
            .groupBy { it.date }

        val validAlarmEventsByDate = filterValidAlarmEvents(
            alarmEvents = alarmEvents,
            alarmsById = alarmsById,
            nowMs = now.toEpochMilli(),
            today = today,
        )
            .filter { !it.date.isBefore(start) && !it.date.isAfter(end) }
            .groupBy { it.date }

        val markers = mutableMapOf<LocalDate, CalendarDayMarker>()
        var day = start
        while (!day.isAfter(end)) {
            val dayLifeTimers = lifeTimersByDate[day].orEmpty()
            val dayAlarmEvents = validAlarmEventsByDate[day].orEmpty()
            val dayLifeTriggers = dayAlarmEvents.count {
                it.taskType == TaskType.LIFE && it.status == AlarmEventStatus.TRIGGERED
            }
            val lifeRecordCount = dayLifeTimers.size + dayLifeTriggers
            val workoutRecordCount = workoutsByDate[day]?.size ?: 0

            val dayPlans = schedule.plannedByDate[day].orEmpty()
            val lifePlanCount = dayPlans.count { it.taskType == TaskType.LIFE }
            val workoutPlanCount = dayPlans.count { plan ->
                plan.taskType == TaskType.WORKOUT && matchesWorkoutFilter(plan.alarm.timerPresetId, scene, workoutFilter)
            }

            val dots: List<CalendarDotKind>
            val visibleLifeCount: Int
            val visibleWorkoutCount: Int
            val visiblePendingCount: Int

            when (scene) {
                CalendarScene.ALL -> {
                    dots = buildList {
                        when {
                            lifeRecordCount > 0 -> add(CalendarDotKind.LIFE_RECORD)
                            lifePlanCount > 0 -> add(CalendarDotKind.LIFE_PLAN)
                        }
                        when {
                            workoutRecordCount > 0 -> add(CalendarDotKind.WORKOUT_RECORD)
                            workoutPlanCount > 0 -> add(CalendarDotKind.WORKOUT_PLAN)
                        }
                    }
                    visibleLifeCount = lifeRecordCount
                    visibleWorkoutCount = workoutRecordCount
                    visiblePendingCount = lifePlanCount + workoutPlanCount
                }
                CalendarScene.LIFE -> {
                    dots = when {
                        lifeRecordCount > 0 -> listOf(CalendarDotKind.LIFE_RECORD)
                        lifePlanCount > 0 -> listOf(CalendarDotKind.LIFE_PLAN)
                        else -> emptyList()
                    }
                    visibleLifeCount = lifeRecordCount
                    visibleWorkoutCount = 0
                    visiblePendingCount = lifePlanCount
                }
                CalendarScene.WORKOUT -> {
                    dots = when {
                        workoutRecordCount > 0 -> List(workoutRecordCount.coerceAtMost(3)) { CalendarDotKind.WORKOUT_RECORD }
                        workoutPlanCount > 0 -> listOf(CalendarDotKind.WORKOUT_PLAN)
                        else -> emptyList()
                    }
                    visibleLifeCount = 0
                    visibleWorkoutCount = workoutRecordCount
                    visiblePendingCount = workoutPlanCount
                }
            }

            if (dots.isNotEmpty() || visibleLifeCount > 0 || visibleWorkoutCount > 0 || visiblePendingCount > 0) {
                markers[day] = CalendarDayMarker(
                    dots = dots,
                    lifeRecordCount = visibleLifeCount,
                    workoutRecordCount = visibleWorkoutCount,
                    pendingPlanCount = visiblePendingCount,
                )
            }
            day = day.plusDays(1)
        }
        return markers
    }

    fun computeDayTimeline(
        date: LocalDate,
        scene: CalendarScene,
        workoutFilter: WorkoutFilter,
        alarms: List<PeriodicAlarm>,
        presetsById: Map<Long, TimerPreset>,
        workoutLogs: List<WorkoutLog>,
        alarmEvents: List<AlarmEvent>,
        lifeTimerLogs: List<LifeTimerLog>,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): DayTimelineResult {
        val today = now.atZone(zone).toLocalDate()
        val nowMs = now.toEpochMilli()
        val alarmsById = alarms.associateBy { it.id }

        val schedule = generateRangeSchedule(
            rangeStart = date,
            rangeEnd = date,
            alarms = alarms,
            presetsById = presetsById,
            alarmEvents = alarmEvents,
            now = now,
            zone = zone,
        )

        val validAlarmEvents = filterValidAlarmEvents(
            alarmEvents = alarmEvents.filter { it.date == date },
            alarmsById = alarmsById,
            nowMs = nowMs,
            today = today,
        )

        val allHistoryItems = validAlarmEvents.map { event ->
            CalendarTimelineItem.AlarmHistory(
                event = event,
                alarmExists = event.alarmId != null && alarmsById.containsKey(event.alarmId),
            )
        } + schedule.fallbackSkipsByDate[date].orEmpty()

        val allPlans = schedule.plannedByDate[date].orEmpty()
        val dayLifeLogs = if (!date.isAfter(today)) {
            lifeTimerLogs.filter { it.date == date }.map { CalendarTimelineItem.LifeTimerRecord(it) }
        } else {
            emptyList()
        }

        val scopedWorkoutLogs = if (!date.isAfter(today)) {
            val base = workoutLogs.filter { it.date == date }
            val filtered = if (scene == CalendarScene.WORKOUT) filterWorkoutLogs(base, workoutFilter) else base
            filtered.map { CalendarTimelineItem.WorkoutRecord(it) }
        } else {
            emptyList()
        }

        return when (scene) {
            CalendarScene.ALL -> {
                val combined = (allHistoryItems + dayLifeLogs + scopedWorkoutLogs + allPlans)
                    .sortedWith(ascendingTimelineComparator)
                DayTimelineResult(
                    chronologicalItems = combined,
                    workoutLogs = emptyList(),
                    plannedReminders = emptyList(),
                    alarmHistory = emptyList(),
                    workoutSummary = null,
                )
            }
            CalendarScene.LIFE -> {
                val lifeHistory = allHistoryItems.filter { it.taskType == TaskType.LIFE }
                val lifePlans = allPlans.filter { it.taskType == TaskType.LIFE }
                val combined = (lifeHistory + dayLifeLogs + lifePlans)
                    .sortedWith(ascendingTimelineComparator)
                DayTimelineResult(
                    chronologicalItems = combined,
                    workoutLogs = emptyList(),
                    plannedReminders = emptyList(),
                    alarmHistory = emptyList(),
                    workoutSummary = null,
                )
            }
            CalendarScene.WORKOUT -> {
                val sortedWorkouts = scopedWorkoutLogs.sortedWith(descendingWorkoutComparator)
                val filteredPlans = allPlans
                    .filter { plan ->
                        plan.taskType == TaskType.WORKOUT &&
                            matchesWorkoutFilter(plan.alarm.timerPresetId, scene, workoutFilter)
                    }
                    .sortedWith(compareBy<CalendarTimelineItem.PlannedReminder> { it.triggerAtWallMs }.thenBy { it.alarm.createdAt })
                val filteredHistory = allHistoryItems
                    .filter { hist ->
                        hist.taskType == TaskType.WORKOUT &&
                            matchesWorkoutFilter(hist.event.presetId, scene, workoutFilter)
                    }
                    .sortedWith(ascendingTimelineComparator)

                DayTimelineResult(
                    chronologicalItems = emptyList(),
                    workoutLogs = sortedWorkouts,
                    plannedReminders = filteredPlans,
                    alarmHistory = filteredHistory,
                    workoutSummary = computeDayWorkoutSummary(sortedWorkouts.map { it.log }),
                )
            }
        }
    }

    private fun matchesWorkoutFilter(
        presetId: Long?,
        scene: CalendarScene,
        workoutFilter: WorkoutFilter,
    ): Boolean {
        if (scene != CalendarScene.WORKOUT) return true
        return when {
            workoutFilter.presetId != null -> presetId == workoutFilter.presetId
            workoutFilter.presetName != null -> false
            else -> true
        }
    }

    private fun filterValidAlarmEvents(
        alarmEvents: List<AlarmEvent>,
        alarmsById: Map<Long, PeriodicAlarm>,
        nowMs: Long,
        today: LocalDate,
    ): List<AlarmEvent> = alarmEvents.filter { event ->
        when (event.status) {
            AlarmEventStatus.TRIGGERED -> !event.date.isAfter(today)
            AlarmEventStatus.SKIPPED -> {
                if (event.scheduledAtWallMs <= nowMs) {
                    // Past skipped rounds are immutable history
                    !event.date.isAfter(today)
                } else {
                    // Future skipped rounds must still match an enabled alarm's active skippedDate
                    val alarm = event.alarmId?.let { alarmsById[it] }
                    alarm != null && alarm.enabled && alarm.skippedDate == event.scheduledDate
                }
            }
        }
    }

    private fun generateRangeSchedule(
        rangeStart: LocalDate,
        rangeEnd: LocalDate,
        alarms: List<PeriodicAlarm>,
        presetsById: Map<Long, TimerPreset>,
        alarmEvents: List<AlarmEvent>,
        now: Instant,
        zone: ZoneId,
    ): GeneratedRangeSchedule {
        val today = now.atZone(zone).toLocalDate()
        if (rangeEnd.isBefore(today)) {
            return GeneratedRangeSchedule(emptyMap(), emptyMap())
        }

        val nowMs = now.toEpochMilli()
        val triggeredNormalRoundKeys = alarmEvents
            .asSequence()
            .filter { it.status == AlarmEventStatus.TRIGGERED && !it.isSnooze && it.alarmId != null }
            .map { it.alarmId!! to it.scheduledAtWallMs }
            .toSet()

        val persistedSkippedKeys = alarmEvents
            .asSequence()
            .filter { it.status == AlarmEventStatus.SKIPPED && it.alarmId != null }
            .map { it.alarmId!! to it.scheduledDate }
            .toSet()

        val plannedByDate = mutableMapOf<LocalDate, MutableList<CalendarTimelineItem.PlannedReminder>>()
        val fallbackSkipsByDate = mutableMapOf<LocalDate, MutableList<CalendarTimelineItem.AlarmHistory>>()

        for (alarm in alarms) {
            if (!alarm.enabled) continue
            val linkedPreset = alarm.timerPresetId?.let { presetsById[it] }
            val taskType = alarm.effectiveTaskType(linkedPreset)
            val activeSkip = if (
                AlarmScheduleCalculator.isSkippedDateActive(
                    startDate = alarm.startDate,
                    alarmTime = alarm.alarmTime,
                    intervalDays = alarm.intervalDays,
                    skippedDate = alarm.skippedDate,
                    now = now,
                    zone = zone,
                )
            ) alarm.skippedDate else null

            val interval = alarm.intervalDays.coerceAtLeast(1).toLong()
            val effectiveStart = maxOf(rangeStart, today, alarm.startDate)
            if (!effectiveStart.isAfter(rangeEnd)) {
                val daysSinceStart = ChronoUnit.DAYS.between(alarm.startDate, effectiveStart)
                val remainder = daysSinceStart % interval
                var day = if (remainder == 0L) effectiveStart else effectiveStart.plusDays(interval - remainder)

                while (!day.isAfter(rangeEnd)) {
                    val plannedMs = ZonedDateTime.of(day, alarm.alarmTime, zone).toInstant().toEpochMilli()
                    val alreadyTriggered = (alarm.id to plannedMs) in triggeredNormalRoundKeys
                    if (!alreadyTriggered && plannedMs > nowMs) {
                        if (day == activeSkip) {
                            if ((alarm.id to day) !in persistedSkippedKeys) {
                                val syntheticEvent = AlarmEvent(
                                    eventKey = "SKIPPED:${alarm.id}:$day",
                                    alarmId = alarm.id,
                                    presetId = linkedPreset?.id,
                                    alarmName = alarm.name,
                                    taskType = taskType,
                                    status = AlarmEventStatus.SKIPPED,
                                    isSnooze = false,
                                    scheduledDate = day,
                                    scheduledAtWallMs = plannedMs,
                                    occurredAtWallMs = plannedMs,
                                    date = day,
                                    intervalDays = alarm.intervalDays,
                                )
                                fallbackSkipsByDate.getOrPut(day) { mutableListOf() }.add(
                                    CalendarTimelineItem.AlarmHistory(
                                        event = syntheticEvent,
                                        alarmExists = true,
                                    )
                                )
                            }
                        } else {
                            plannedByDate.getOrPut(day) { mutableListOf() }.add(
                                CalendarTimelineItem.PlannedReminder(
                                    alarm = alarm,
                                    linkedPreset = linkedPreset,
                                    taskType = taskType,
                                    date = day,
                                    triggerAtWallMs = plannedMs,
                                    isSnooze = false,
                                )
                            )
                        }
                    }
                    day = day.plusDays(interval)
                }
            }

            // Include valid pending snooze separately without shifting normal cycle (PRD 6.4)
            val effective = AlarmScheduleCalculator.computeEffectiveSchedule(alarm, now, zone)
            if (effective.isSnooze) {
                val snoozeDate = effective.triggerDateTime.toLocalDate()
                if (!snoozeDate.isBefore(rangeStart) && !snoozeDate.isAfter(rangeEnd)) {
                    plannedByDate.getOrPut(snoozeDate) { mutableListOf() }.add(
                        CalendarTimelineItem.PlannedReminder(
                            alarm = alarm,
                            linkedPreset = linkedPreset,
                            taskType = taskType,
                            date = snoozeDate,
                            triggerAtWallMs = effective.triggerAtMillis,
                            isSnooze = true,
                        )
                    )
                }
            }
        }

        return GeneratedRangeSchedule(
            plannedByDate = plannedByDate,
            fallbackSkipsByDate = fallbackSkipsByDate,
        )
    }

    private val ascendingTimelineComparator = Comparator<CalendarTimelineItem> { a, b ->
        val timeA = a.sortTimeMs
        val timeB = b.sortTimeMs
        when {
            timeA == null && timeB == null -> a.itemKey.compareTo(b.itemKey)
            timeA == null -> 1
            timeB == null -> -1
            timeA != timeB -> timeA.compareTo(timeB)
            a.tieOrder != b.tieOrder -> a.tieOrder.compareTo(b.tieOrder)
            else -> a.itemKey.compareTo(b.itemKey)
        }
    }

    private val descendingWorkoutComparator = Comparator<CalendarTimelineItem.WorkoutRecord> { a, b ->
        val timeA = a.sortTimeMs
        val timeB = b.sortTimeMs
        when {
            timeA == null && timeB == null -> b.log.id.compareTo(a.log.id)
            timeA == null -> 1
            timeB == null -> -1
            timeA != timeB -> timeB.compareTo(timeA)
            else -> b.log.id.compareTo(a.log.id)
        }
    }
}
