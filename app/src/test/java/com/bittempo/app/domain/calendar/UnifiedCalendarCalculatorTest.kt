package com.bittempo.app.domain.calendar

import com.bittempo.app.domain.model.AlarmEvent
import com.bittempo.app.domain.model.AlarmEventStatus
import com.bittempo.app.domain.model.CalendarScene
import com.bittempo.app.domain.model.DurationSource
import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.LifeTimerLog
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TempoConfig
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.WorkoutFeedback
import com.bittempo.app.domain.model.WorkoutLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

class UnifiedCalendarCalculatorTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun ms(date: LocalDate, hour: Int, minute: Int): Long =
        ZonedDateTime.of(date, LocalTime.of(hour, minute), zone).toInstant().toEpochMilli()

    @Test
    fun dc02_shiftMonthKeepingDay_clampsAtMonthEndAndRestoresPreferredDay() {
        val jan31 = LocalDate.of(2026, 1, 31)
        val feb = UnifiedCalendarCalculator.shiftMonthKeepingDay(jan31, preferredDayOfMonth = 31, monthDelta = 1)
        assertEquals(LocalDate.of(2026, 2, 28), feb)

        val mar = UnifiedCalendarCalculator.shiftMonthKeepingDay(feb, preferredDayOfMonth = 31, monthDelta = 1)
        assertEquals(LocalDate.of(2026, 3, 31), mar)

        val leapFeb = UnifiedCalendarCalculator.shiftMonthKeepingDay(
            LocalDate.of(2028, 1, 31),
            preferredDayOfMonth = 31,
            monthDelta = 1,
        )
        assertEquals(LocalDate.of(2028, 2, 29), leapFeb)
    }

    @Test
    fun dc03_allSceneShowsBlueSolidAndOrangeHollowAndAllThreeTimelineItems() {
        val today = LocalDate.of(2026, 12, 24)
        val now = ZonedDateTime.of(today, LocalTime.of(10, 0), zone).toInstant()

        val lifeAlarm = PeriodicAlarm(
            id = 1L,
            name = "晚间吃药",
            alarmTime = LocalTime.of(21, 0),
            startDate = today,
            intervalDays = 1,
            enabled = true,
            taskType = TaskType.LIFE,
        )
        val workoutAlarm = PeriodicAlarm(
            id = 2L,
            name = "吊单杠",
            alarmTime = LocalTime.of(18, 30),
            startDate = today,
            intervalDays = 2,
            enabled = true,
            taskType = TaskType.WORKOUT,
        )
        val lifeRecord = AlarmEvent(
            id = 10L,
            eventKey = "NORMAL:99:${ms(today, 8, 0)}",
            alarmId = 99L,
            presetId = null,
            alarmName = "浇花",
            taskType = TaskType.LIFE,
            status = AlarmEventStatus.TRIGGERED,
            isSnooze = false,
            scheduledDate = today,
            scheduledAtWallMs = ms(today, 8, 0),
            occurredAtWallMs = ms(today, 8, 0),
            date = today,
            intervalDays = 3,
        )

        val markers = UnifiedCalendarCalculator.computeMonthMarkers(
            month = YearMonth.of(2026, 12),
            scene = CalendarScene.ALL,
            workoutFilter = WorkoutFilter(),
            alarms = listOf(lifeAlarm, workoutAlarm),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(lifeRecord),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(
            listOf(CalendarDotKind.LIFE_RECORD, CalendarDotKind.WORKOUT_PLAN),
            markers[today]?.dots,
        )

        val timeline = UnifiedCalendarCalculator.computeDayTimeline(
            date = today,
            scene = CalendarScene.ALL,
            workoutFilter = WorkoutFilter(),
            alarms = listOf(lifeAlarm, workoutAlarm),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(lifeRecord),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(3, timeline.chronologicalItems.size)
        assertTrue(timeline.chronologicalItems[0] is CalendarTimelineItem.AlarmHistory)
        assertEquals("吊单杠", (timeline.chronologicalItems[1] as CalendarTimelineItem.PlannedReminder).alarm.name)
        assertEquals("晚间吃药", (timeline.chronologicalItems[2] as CalendarTimelineItem.PlannedReminder).alarm.name)
    }

    @Test
    fun dc04_dc05_triggeredReplacesPending_snoozeVisible_skippedDoesNotDrawDot() {
        val today = LocalDate.of(2026, 12, 24)
        val tomorrow = LocalDate.of(2026, 12, 25)
        val now = ZonedDateTime.of(today, LocalTime.of(8, 30), zone).toInstant()

        val snoozeAlarm = PeriodicAlarm(
            id = 1L,
            name = "浇花",
            alarmTime = LocalTime.of(8, 0),
            startDate = LocalDate.of(2026, 12, 24),
            intervalDays = 1,
            enabled = true,
            snoozeUntil = ms(today, 8, 40),
            skippedDate = tomorrow,
            taskType = TaskType.LIFE,
        )
        val triggeredMorning = AlarmEvent(
            id = 1L,
            eventKey = "NORMAL:1:${ms(today, 8, 0)}",
            alarmId = 1L,
            presetId = null,
            alarmName = "浇花",
            taskType = TaskType.LIFE,
            status = AlarmEventStatus.TRIGGERED,
            isSnooze = false,
            scheduledDate = today,
            scheduledAtWallMs = ms(today, 8, 0),
            occurredAtWallMs = ms(today, 8, 0),
            date = today,
            intervalDays = 1,
        )
        val skippedTomorrow = AlarmEvent(
            id = 2L,
            eventKey = "SKIPPED:1:$tomorrow",
            alarmId = 1L,
            presetId = null,
            alarmName = "浇花",
            taskType = TaskType.LIFE,
            status = AlarmEventStatus.SKIPPED,
            isSnooze = false,
            scheduledDate = tomorrow,
            scheduledAtWallMs = ms(tomorrow, 8, 0),
            occurredAtWallMs = now.toEpochMilli(),
            date = tomorrow,
            intervalDays = 1,
        )

        val markers = UnifiedCalendarCalculator.computeMonthMarkers(
            month = YearMonth.of(2026, 12),
            scene = CalendarScene.LIFE,
            workoutFilter = WorkoutFilter(),
            alarms = listOf(snoozeAlarm),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(triggeredMorning, skippedTomorrow),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        // Today has triggered life record -> blue solid; tomorrow only skipped -> NO dot; Dec 26 has plan -> blue hollow
        assertEquals(listOf(CalendarDotKind.LIFE_RECORD), markers[today]?.dots)
        assertNull(markers[tomorrow])
        assertEquals(listOf(CalendarDotKind.LIFE_PLAN), markers[LocalDate.of(2026, 12, 26)]?.dots)

        // Today timeline: 08:00 triggered + 08:40 pending snooze (no duplicate 08:00 pending)
        val todayTimeline = UnifiedCalendarCalculator.computeDayTimeline(
            date = today,
            scene = CalendarScene.LIFE,
            workoutFilter = WorkoutFilter(),
            alarms = listOf(snoozeAlarm),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(triggeredMorning, skippedTomorrow),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(2, todayTimeline.chronologicalItems.size)
        assertEquals(AlarmEventStatus.TRIGGERED, (todayTimeline.chronologicalItems[0] as CalendarTimelineItem.AlarmHistory).event.status)
        assertTrue((todayTimeline.chronologicalItems[1] as CalendarTimelineItem.PlannedReminder).isSnooze)

        // Tomorrow timeline: shows only SKIPPED, not pending
        val tomorrowTimeline = UnifiedCalendarCalculator.computeDayTimeline(
            date = tomorrow,
            scene = CalendarScene.LIFE,
            workoutFilter = WorkoutFilter(),
            alarms = listOf(snoozeAlarm),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(triggeredMorning, skippedTomorrow),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(1, tomorrowTimeline.chronologicalItems.size)
        assertEquals(AlarmEventStatus.SKIPPED, (tomorrowTimeline.chronologicalItems[0] as CalendarTimelineItem.AlarmHistory).event.status)
    }

    @Test
    fun dc06_lifeTimerAndReminderTriggerAppearSeparatelyInChronologicalOrder() {
        val today = LocalDate.of(2026, 12, 24)
        val now = ZonedDateTime.of(today, LocalTime.of(10, 0), zone).toInstant()

        val reminder = AlarmEvent(
            id = 1L,
            eventKey = "NORMAL:5:${ms(today, 9, 0)}",
            alarmId = 5L,
            presetId = 10L,
            alarmName = "番茄专注",
            taskType = TaskType.LIFE,
            status = AlarmEventStatus.TRIGGERED,
            scheduledDate = today,
            scheduledAtWallMs = ms(today, 9, 0),
            occurredAtWallMs = ms(today, 9, 0),
            date = today,
        )
        val timerLog = LifeTimerLog(
            id = 1L,
            runTaskId = "run-1",
            presetId = 10L,
            presetName = "番茄专注",
            sourceAlarmId = 5L,
            date = today,
            completedAtWallMs = ms(today, 9, 25),
            totalDurationSec = 1500L,
            completedSets = 1,
        )

        val timeline = UnifiedCalendarCalculator.computeDayTimeline(
            date = today,
            scene = CalendarScene.LIFE,
            workoutFilter = WorkoutFilter(presetId = 999L, presetName = "吊单杠", label = "吊单杠"),
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(reminder),
            lifeTimerLogs = listOf(timerLog),
            now = now,
            zone = zone,
        )
        // Workout filter does NOT affect LIFE scene (DC01), and trigger & completion are distinct items
        assertEquals(2, timeline.chronologicalItems.size)
        assertTrue(timeline.chronologicalItems[0] is CalendarTimelineItem.AlarmHistory)
        assertTrue(timeline.chronologicalItems[1] is CalendarTimelineItem.LifeTimerRecord)
        assertNull(timeline.workoutSummary)
    }

    @Test
    fun dc07_manualEntryLabelAndFutureTimeValidation() {
        val today = LocalDate.of(2026, 12, 24)
        val yesterday = LocalDate.of(2026, 12, 23)
        val tomorrow = LocalDate.of(2026, 12, 25)

        // ALL & LIFE never show manual button
        assertNull(UnifiedCalendarCalculator.manualEntryButtonLabel(CalendarScene.ALL, today, today, false))
        assertNull(UnifiedCalendarCalculator.manualEntryButtonLabel(CalendarScene.LIFE, yesterday, today, true))
        // WORKOUT future never shows manual button
        assertNull(UnifiedCalendarCalculator.manualEntryButtonLabel(CalendarScene.WORKOUT, tomorrow, today, false))
        // WORKOUT past/today empty vs non-empty
        assertEquals("补记训练", UnifiedCalendarCalculator.manualEntryButtonLabel(CalendarScene.WORKOUT, yesterday, today, false))
        assertEquals("记录训练", UnifiedCalendarCalculator.manualEntryButtonLabel(CalendarScene.WORKOUT, today, today, false))
        assertEquals("添加记录", UnifiedCalendarCalculator.manualEntryButtonLabel(CalendarScene.WORKOUT, yesterday, today, true))
        assertEquals("添加记录", UnifiedCalendarCalculator.manualEntryButtonLabel(CalendarScene.WORKOUT, today, today, true))

        // Future time validation
        val nowZdt = ZonedDateTime.of(today, LocalTime.of(14, 30, 15), zone)
        assertTrue(UnifiedCalendarCalculator.isManualWorkoutTimeAllowed(yesterday, LocalTime.of(23, 59), nowZdt))
        assertTrue(UnifiedCalendarCalculator.isManualWorkoutTimeAllowed(today, LocalTime.of(14, 30), nowZdt))
        assertFalse(UnifiedCalendarCalculator.isManualWorkoutTimeAllowed(today, LocalTime.of(14, 31), nowZdt))
        assertFalse(UnifiedCalendarCalculator.isManualWorkoutTimeAllowed(tomorrow, LocalTime.of(8, 0), nowZdt))
    }

    @Test
    fun dc08_multiSessionSameDay_dotsCappedAt3_descendingOrder_summaryAndFilter() {
        val today = LocalDate.of(2026, 12, 24)
        val now = ZonedDateTime.of(today, LocalTime.of(22, 0), zone).toInstant()

        val morningPullUp = WorkoutLog(
            id = 1L,
            presetId = 10L,
            presetName = "吊单杠",
            date = today,
            completedAtWallMs = ms(today, 8, 0),
            exerciseMode = ExerciseMode.TIME,
            completedSets = 5,
            targetValue = 30,
            totalDurationSec = 395L, // 06:35
            feedback = WorkoutFeedback.JUST_RIGHT,
            isManual = false,
            durationSource = DurationSource.MEASURED,
        )
        val noonPushUp = WorkoutLog(
            id = 3L, // added later at night with 12:30 time
            presetId = 20L,
            presetName = "俯卧撑",
            date = today,
            completedAtWallMs = ms(today, 12, 30),
            exerciseMode = ExerciseMode.REPS,
            completedSets = 3,
            targetValue = 20,
            actualTotalReps = 60,
            totalDurationSec = 320L, // 05:20
            feedback = WorkoutFeedback.EASY,
            isManual = false,
            durationSource = DurationSource.MEASURED,
        )
        val eveningPullUp = WorkoutLog(
            id = 2L,
            presetId = 10L,
            presetName = "吊单杠",
            date = today,
            completedAtWallMs = ms(today, 20, 30),
            exerciseMode = ExerciseMode.TIME,
            completedSets = 5,
            targetValue = 30,
            totalDurationSec = 395L, // 06:35
            feedback = WorkoutFeedback.HARD,
            isManual = false,
            durationSource = DurationSource.MEASURED,
        )

        val logs3 = listOf(morningPullUp, eveningPullUp, noonPushUp)
        val allWorkoutMarkers = UnifiedCalendarCalculator.computeMonthMarkers(
            month = YearMonth.of(2026, 12),
            scene = CalendarScene.WORKOUT,
            workoutFilter = WorkoutFilter(),
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = logs3,
            alarmEvents = emptyList(),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(3, allWorkoutMarkers[today]?.dots?.size)

        val allWorkoutDay = UnifiedCalendarCalculator.computeDayTimeline(
            date = today,
            scene = CalendarScene.WORKOUT,
            workoutFilter = WorkoutFilter(),
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = logs3,
            alarmEvents = emptyList(),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        // Descending order: 20:30 -> 12:30 -> 08:00
        assertEquals(listOf(2L, 3L, 1L), allWorkoutDay.workoutLogs.map { it.log.id })
        assertEquals("3 次训练 · 共 18 分 30 秒", allWorkoutDay.workoutSummary?.formatText())

        // Filter to 吊单杠 only -> 2 dots, 2 sessions, 13 分 10 秒
        val pullUpFilter = WorkoutFilter(presetId = 10L, presetName = "吊单杠", label = "吊单杠")
        val pullUpMarkers = UnifiedCalendarCalculator.computeMonthMarkers(
            month = YearMonth.of(2026, 12),
            scene = CalendarScene.WORKOUT,
            workoutFilter = pullUpFilter,
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = logs3,
            alarmEvents = emptyList(),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(2, pullUpMarkers[today]?.dots?.size)

        val pullUpDay = UnifiedCalendarCalculator.computeDayTimeline(
            date = today,
            scene = CalendarScene.WORKOUT,
            workoutFilter = pullUpFilter,
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = logs3,
            alarmEvents = emptyList(),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals("2 次训练 · 共 13 分 10 秒", pullUpDay.workoutSummary?.formatText())

        // 4th workout on same day -> still max 3 dots, but list has 4 entries
        val fourth = morningPullUp.copy(id = 4L, completedAtWallMs = ms(today, 21, 0))
        val markers4 = UnifiedCalendarCalculator.computeMonthMarkers(
            month = YearMonth.of(2026, 12),
            scene = CalendarScene.WORKOUT,
            workoutFilter = WorkoutFilter(),
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = logs3 + fourth,
            alarmEvents = emptyList(),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(3, markers4[today]?.dots?.size)
        assertEquals(4, markers4[today]?.workoutRecordCount)
    }

    @Test
    fun dc09_estimatedAndUnknownDurationsNeverPretendToBeMeasured() {
        val today = LocalDate.of(2026, 12, 24)
        val measured = WorkoutLog(
            id = 1L,
            presetName = "吊单杠",
            date = today,
            completedAtWallMs = ms(today, 8, 0),
            totalDurationSec = 395L,
            isManual = false,
            durationSource = DurationSource.MEASURED,
        )
        val estimated = WorkoutLog(
            id = 2L,
            presetName = "平板支撑",
            date = today,
            completedAtWallMs = ms(today, 12, 30),
            totalDurationSec = 180L,
            isManual = true,
            durationSource = DurationSource.ESTIMATED,
        )
        val unknown = WorkoutLog(
            id = 3L,
            presetName = "自由俯卧撑",
            date = today,
            completedAtWallMs = ms(today, 18, 0),
            exerciseMode = ExerciseMode.REPS,
            totalDurationSec = 0L,
            isManual = true,
            durationSource = DurationSource.UNKNOWN,
        )

        assertEquals(
            "2 次训练 · 共约 9 分 35 秒",
            UnifiedCalendarCalculator.computeDayWorkoutSummary(listOf(measured, estimated))?.formatText(),
        )
        assertEquals(
            "2 次训练 · 共 6 分 35 秒（仅计 1 条有用时记录）",
            UnifiedCalendarCalculator.computeDayWorkoutSummary(listOf(measured, unknown))?.formatText(),
        )
        assertEquals(
            "3 次训练 · 共约 9 分 35 秒（仅计 2 条有用时记录）",
            UnifiedCalendarCalculator.computeDayWorkoutSummary(listOf(measured, estimated, unknown))?.formatText(),
        )
        assertEquals(
            "1 次训练 · 用时未记录",
            UnifiedCalendarCalculator.computeDayWorkoutSummary(listOf(unknown))?.formatText(),
        )

        // Manual duration estimator check
        val freeRepsPreset = TimerPreset(
            id = 1L,
            name = "俯卧撑",
            taskType = TaskType.WORKOUT,
            exerciseMode = ExerciseMode.REPS,
            tempoEnabled = false,
            sets = 3,
            targetReps = 15,
            restSec = 60,
        )
        val tempoRepsPreset = freeRepsPreset.copy(
            tempoEnabled = true,
            prepareSec = 5,
            tempoConfig = TempoConfig(repPrepSec = 2, repActionSec = 4),
        )
        val (freeSec, freeSrc) = UnifiedCalendarCalculator.estimateManualWorkoutDuration(freeRepsPreset, ExerciseMode.REPS, 3, 15)
        assertEquals(0L, freeSec)
        assertEquals(DurationSource.UNKNOWN, freeSrc)

        val (tempoSec, tempoSrc) = UnifiedCalendarCalculator.estimateManualWorkoutDuration(tempoRepsPreset, ExerciseMode.REPS, 3, 10)
        // 5 + 3*(10*6) + 2*60 = 5 + 180 + 120 = 305s
        assertEquals(305L, tempoSec)
        assertEquals(DurationSource.ESTIMATED, tempoSrc)
    }

    @Test
    fun dc10_legacyManualLogWithUnrecordedTimeStaysOnOriginalDateAndSortsCleanly() {
        val dec20 = LocalDate.of(2026, 12, 20)
        val today = LocalDate.of(2026, 12, 24)
        val now = ZonedDateTime.of(today, LocalTime.of(22, 0), zone).toInstant()

        val realWorkout = WorkoutLog(
            id = 1L,
            presetName = "吊单杠",
            date = dec20,
            completedAtWallMs = ms(dec20, 18, 0),
            totalDurationSec = 395L,
            isManual = false,
            durationSource = DurationSource.MEASURED,
            hasRecordedTime = true,
        )
        // Migrated v5 manual log saved 4 days later with hasRecordedTime = false
        val legacyManual = WorkoutLog(
            id = 2L,
            presetName = "俯卧撑",
            date = dec20,
            completedAtWallMs = ms(today, 23, 10),
            totalDurationSec = 0L,
            isManual = true,
            durationSource = DurationSource.UNKNOWN,
            hasRecordedTime = false,
        )

        val workoutDay = UnifiedCalendarCalculator.computeDayTimeline(
            date = dec20,
            scene = CalendarScene.WORKOUT,
            workoutFilter = WorkoutFilter(),
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = listOf(realWorkout, legacyManual),
            alarmEvents = emptyList(),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertNotNull(workoutDay.workoutSummary)
        // Real timed workout stays ahead of legacy unrecorded-time log
        assertEquals(listOf(1L, 2L), workoutDay.workoutLogs.map { it.log.id })

        val dec24Day = UnifiedCalendarCalculator.computeDayTimeline(
            date = today,
            scene = CalendarScene.WORKOUT,
            workoutFilter = WorkoutFilter(),
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = listOf(realWorkout, legacyManual),
            alarmEvents = emptyList(),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        // Legacy manual log does NOT leak onto Dec 24!
        assertTrue(dec24Day.workoutLogs.isEmpty())
    }

    @Test
    fun workoutAlarmTriggeredAloneDoesNotCountAsTrainedDot() {
        val today = LocalDate.of(2026, 12, 24)
        val now = ZonedDateTime.of(today, LocalTime.of(20, 0), zone).toInstant()

        val workoutTrigger = AlarmEvent(
            id = 1L,
            eventKey = "NORMAL:7:${ms(today, 18, 30)}",
            alarmId = 7L,
            presetId = 10L,
            alarmName = "吊单杠",
            taskType = TaskType.WORKOUT,
            status = AlarmEventStatus.TRIGGERED,
            scheduledDate = today,
            scheduledAtWallMs = ms(today, 18, 30),
            occurredAtWallMs = ms(today, 18, 30),
            date = today,
        )

        val allMarkers = UnifiedCalendarCalculator.computeMonthMarkers(
            month = YearMonth.of(2026, 12),
            scene = CalendarScene.ALL,
            workoutFilter = WorkoutFilter(),
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(workoutTrigger),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertNull(allMarkers[today])

        val workoutMarkers = UnifiedCalendarCalculator.computeMonthMarkers(
            month = YearMonth.of(2026, 12),
            scene = CalendarScene.WORKOUT,
            workoutFilter = WorkoutFilter(),
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(workoutTrigger),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertNull(workoutMarkers[today])

        // Still visible on the day's timeline as alarm history!
        val dayTimeline = UnifiedCalendarCalculator.computeDayTimeline(
            date = today,
            scene = CalendarScene.WORKOUT,
            workoutFilter = WorkoutFilter(),
            alarms = emptyList(),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(workoutTrigger),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(1, dayTimeline.alarmHistory.size)
        assertTrue(dayTimeline.workoutLogs.isEmpty())
    }

    @Test
    fun sameDayAlarmTimeEditShowsBothTriggeredAndNewPending_andPastHistorySurvivesDeletion() {
        val yesterday = LocalDate.of(2026, 12, 23)
        val today = LocalDate.of(2026, 12, 24)
        val now = ZonedDateTime.of(today, LocalTime.of(9, 0), zone).toInstant()

        val editedAlarm = PeriodicAlarm(
            id = 1L,
            name = "浇花",
            alarmTime = LocalTime.of(10, 0), // edited from 08:00 to 10:00
            startDate = today,
            intervalDays = 1,
            enabled = true,
            taskType = TaskType.LIFE,
        )
        val morningTrigger = AlarmEvent(
            id = 1L,
            eventKey = "NORMAL:1:${ms(today, 8, 0)}",
            alarmId = 1L,
            presetId = null,
            alarmName = "浇花",
            taskType = TaskType.LIFE,
            status = AlarmEventStatus.TRIGGERED,
            scheduledDate = today,
            scheduledAtWallMs = ms(today, 8, 0),
            occurredAtWallMs = ms(today, 8, 0),
            date = today,
        )
        val yesterdaySkippedDeletedAlarm = AlarmEvent(
            id = 2L,
            eventKey = "SKIPPED:99:$yesterday",
            alarmId = 99L, // deleted alarm
            presetId = null,
            alarmName = "旧提醒",
            taskType = TaskType.LIFE,
            status = AlarmEventStatus.SKIPPED,
            scheduledDate = yesterday,
            scheduledAtWallMs = ms(yesterday, 8, 0),
            occurredAtWallMs = ms(yesterday, 7, 0),
            date = yesterday,
        )

        val todayTimeline = UnifiedCalendarCalculator.computeDayTimeline(
            date = today,
            scene = CalendarScene.LIFE,
            workoutFilter = WorkoutFilter(),
            alarms = listOf(editedAlarm),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(morningTrigger, yesterdaySkippedDeletedAlarm),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(2, todayTimeline.chronologicalItems.size)
        assertTrue(todayTimeline.chronologicalItems[0] is CalendarTimelineItem.AlarmHistory)
        assertTrue(todayTimeline.chronologicalItems[1] is CalendarTimelineItem.PlannedReminder)

        val yesterdayTimeline = UnifiedCalendarCalculator.computeDayTimeline(
            date = yesterday,
            scene = CalendarScene.LIFE,
            workoutFilter = WorkoutFilter(),
            alarms = listOf(editedAlarm),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(morningTrigger, yesterdaySkippedDeletedAlarm),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(1, yesterdayTimeline.chronologicalItems.size)
        assertEquals("旧提醒", (yesterdayTimeline.chronologicalItems[0] as CalendarTimelineItem.AlarmHistory).event.alarmName)
        assertFalse((yesterdayTimeline.chronologicalItems[0] as CalendarTimelineItem.AlarmHistory).alarmExists)
    }

    @Test
    fun undoSkipRestoresPendingAndHidesFutureSkip() {
        val today = LocalDate.of(2026, 12, 24)
        val tomorrow = LocalDate.of(2026, 12, 25)
        val now = ZonedDateTime.of(today, LocalTime.of(9, 0), zone).toInstant()

        // Alarm had skip undone (skippedDate = null)
        val alarm = PeriodicAlarm(
            id = 1L,
            name = "浇花",
            alarmTime = LocalTime.of(8, 0),
            startDate = today,
            intervalDays = 1,
            enabled = true,
            skippedDate = null,
            taskType = TaskType.LIFE,
        )
        // Even if a stale future SKIPPED row were present, calculator filters it out
        val staleSkip = AlarmEvent(
            id = 2L,
            eventKey = "SKIPPED:1:$tomorrow",
            alarmId = 1L,
            presetId = null,
            alarmName = "浇花",
            taskType = TaskType.LIFE,
            status = AlarmEventStatus.SKIPPED,
            scheduledDate = tomorrow,
            scheduledAtWallMs = ms(tomorrow, 8, 0),
            occurredAtWallMs = now.toEpochMilli(),
            date = tomorrow,
        )

        val tomorrowTimeline = UnifiedCalendarCalculator.computeDayTimeline(
            date = tomorrow,
            scene = CalendarScene.LIFE,
            workoutFilter = WorkoutFilter(),
            alarms = listOf(alarm),
            presetsById = emptyMap(),
            workoutLogs = emptyList(),
            alarmEvents = listOf(staleSkip),
            lifeTimerLogs = emptyList(),
            now = now,
            zone = zone,
        )
        assertEquals(1, tomorrowTimeline.chronologicalItems.size)
        assertTrue(tomorrowTimeline.chronologicalItems[0] is CalendarTimelineItem.PlannedReminder)
    }
}
