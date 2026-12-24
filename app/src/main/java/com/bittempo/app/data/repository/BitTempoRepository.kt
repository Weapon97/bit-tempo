package com.bittempo.app.data.repository

import androidx.room.withTransaction
import com.bittempo.app.data.db.ActiveTimerStateEntity
import com.bittempo.app.data.db.AlarmEventEntity
import com.bittempo.app.data.db.AppDatabase
import com.bittempo.app.data.db.LifeTimerLogEntity
import com.bittempo.app.data.db.PeriodicAlarmEntity
import com.bittempo.app.data.db.TimerPresetEntity
import com.bittempo.app.data.db.WorkoutLogEntity
import com.bittempo.app.domain.alarm.AlarmScheduleCalculator
import com.bittempo.app.domain.model.AlarmEvent
import com.bittempo.app.domain.model.AlarmEventStatus
import com.bittempo.app.domain.model.LifeTimerLog
import com.bittempo.app.domain.model.PeriodicAlarm
import com.bittempo.app.domain.model.RingingAlarmItem
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.WorkoutFeedback
import com.bittempo.app.domain.model.WorkoutLog
import com.bittempo.app.system.AlarmScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

data class SaveAlarmResult(
    val alarmId: Long,
    val nextTriggerAt: Long?,
    val scheduledSuccessfully: Boolean,
)

class BitTempoRepository(
    private val db: AppDatabase,
    private val alarmScheduler: AlarmScheduler,
) {
    private val alarmDao = db.periodicAlarmDao()
    private val presetDao = db.timerPresetDao()
    private val activeTimerDao = db.activeTimerStateDao()
    private val workoutLogDao = db.workoutLogDao()
    private val alarmEventDao = db.alarmEventDao()
    private val lifeTimerLogDao = db.lifeTimerLogDao()

    val alarmsFlow: Flow<List<PeriodicAlarm>> = alarmDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val presetsFlow: Flow<List<TimerPreset>> = presetDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val workoutLogsFlow: Flow<List<WorkoutLog>> = workoutLogDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val alarmEventsFlow: Flow<List<AlarmEvent>> = alarmEventDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val lifeTimerLogsFlow: Flow<List<LifeTimerLog>> = lifeTimerLogDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAlarm(id: Long): PeriodicAlarm? = alarmDao.getById(id)?.toDomain()

    suspend fun getPreset(id: Long): TimerPreset? = presetDao.getById(id)?.toDomain()

    suspend fun getAlarmsLinkedToPreset(presetId: Long): List<PeriodicAlarm> =
        alarmDao.getByPresetId(presetId).map { it.toDomain() }

    suspend fun saveAlarm(alarm: PeriodicAlarm): SaveAlarmResult {
        val now = Instant.now()
        val nowMs = now.toEpochMilli()
        val zone = ZoneId.systemDefault()
        val existing = if (alarm.id > 0L) alarmDao.getById(alarm.id)?.toDomain() else null

        // Clear skip/snooze if schedule base changed; preserve skip if only metadata changed (PRD 3.6)
        val scheduleChanged = existing != null && (
            existing.alarmTime != alarm.alarmTime ||
                existing.startDate != alarm.startDate ||
                existing.intervalDays != alarm.intervalDays
            )

        val cleanedAlarm = alarm.copy(
            name = alarm.name.trim().ifEmpty { "闹钟" }.take(30),
            remark = alarm.remark.trim(),
            intervalDays = alarm.intervalDays.coerceAtLeast(1),
            skippedDate = if (scheduleChanged) null else alarm.skippedDate,
            snoozeUntil = if (scheduleChanged || !alarm.enabled) null else alarm.snoozeUntil,
            createdAt = existing?.createdAt ?: nowMs,
            updatedAt = nowMs,
        )

        val effective = if (cleanedAlarm.enabled) {
            AlarmScheduleCalculator.computeEffectiveSchedule(cleanedAlarm, now, zone)
        } else {
            null
        }

        val finalAlarm = cleanedAlarm.copy(
            skippedDate = effective?.activeSkippedDate,
            snoozeUntil = if (effective?.isSnooze == true) cleanedAlarm.snoozeUntil else null,
            nextTriggerAt = effective?.triggerAtMillis,
        )

        val savedId = db.withTransaction {
            val id = if (finalAlarm.id > 0L) {
                alarmDao.update(PeriodicAlarmEntity.fromDomain(finalAlarm))
                finalAlarm.id
            } else {
                alarmDao.insert(PeriodicAlarmEntity.fromDomain(finalAlarm))
            }

            // Sync future SKIPPED calendar event with the alarm's active skip state.
            // Past SKIPPED events (scheduledAtWallMs <= nowMs) are always preserved as history.
            val activeSkipDate = finalAlarm.skippedDate
            if (finalAlarm.enabled && activeSkipDate != null) {
                val linkedPreset = finalAlarm.timerPresetId?.let { presetDao.getById(it)?.toDomain() }
                val effectiveTaskType = finalAlarm.effectiveTaskType(linkedPreset)
                val skipScheduledAtMs = ZonedDateTime.of(activeSkipDate, finalAlarm.alarmTime, zone)
                    .toInstant()
                    .toEpochMilli()
                if (skipScheduledAtMs > nowMs) {
                    if (existing?.skippedDate != null && existing.skippedDate != activeSkipDate) {
                        alarmEventDao.deleteFutureSkippedForAlarm(id, nowMs)
                    }
                    val updatedRows = alarmEventDao.updateFutureSkippedMeta(
                        alarmId = id,
                        scheduledDateIso = activeSkipDate.toString(),
                        alarmName = finalAlarm.name,
                        taskType = effectiveTaskType.name,
                        presetId = linkedPreset?.id,
                        intervalDays = finalAlarm.intervalDays,
                        nowMs = nowMs,
                    )
                    if (updatedRows == 0) {
                        alarmEventDao.insertReplace(
                            AlarmEventEntity(
                                eventKey = "SKIPPED:$id:$activeSkipDate",
                                alarmId = id,
                                presetId = linkedPreset?.id,
                                alarmName = finalAlarm.name,
                                taskType = effectiveTaskType.name,
                                status = AlarmEventStatus.SKIPPED.name,
                                isSnooze = false,
                                scheduledDateIso = activeSkipDate.toString(),
                                scheduledAtWallMs = skipScheduledAtMs,
                                occurredAtWallMs = nowMs,
                                dateIso = activeSkipDate.toString(),
                                intervalDays = finalAlarm.intervalDays,
                            )
                        )
                    }
                }
            } else if (existing != null) {
                alarmEventDao.deleteFutureSkippedForAlarm(id, nowMs)
            }
            id
        }

        // Cancel old schedules before scheduling fresh ones (AT16)
        alarmScheduler.cancelAllForAlarm(savedId)
        val scheduledOk = if (finalAlarm.enabled && effective != null) {
            val normalOk = alarmScheduler.scheduleNormal(
                savedId,
                effective.nextNormalDateTime.toInstant().toEpochMilli(),
            )
            val snoozeOk = if (effective.isSnooze) {
                alarmScheduler.scheduleSnooze(savedId, effective.triggerAtMillis)
            } else {
                true
            }
            normalOk && snoozeOk
        } else {
            true
        }

        return SaveAlarmResult(
            alarmId = savedId,
            nextTriggerAt = effective?.triggerAtMillis,
            scheduledSuccessfully = scheduledOk,
        )
    }

    suspend fun toggleAlarm(alarmId: Long, enabled: Boolean): SaveAlarmResult? {
        val existing = getAlarm(alarmId) ?: return null
        val updated = if (enabled) {
            existing.copy(enabled = true, snoozeUntil = null)
        } else {
            existing.copy(enabled = false, snoozeUntil = null, nextTriggerAt = null)
        }
        return saveAlarm(updated)
    }

    suspend fun skipNextOccurrence(alarmId: Long): SaveAlarmResult? {
        val existing = getAlarm(alarmId) ?: return null
        if (!existing.enabled) return null
        val now = Instant.now()
        val nextUnskipped = AlarmScheduleCalculator.computeNextUnskippedDate(
            alarm = existing,
            now = now,
            zone = ZoneId.systemDefault(),
        )
        return saveAlarm(existing.copy(skippedDate = nextUnskipped))
    }

    suspend fun undoSkip(alarmId: Long): SaveAlarmResult? {
        val existing = getAlarm(alarmId) ?: return null
        return saveAlarm(existing.copy(skippedDate = null))
    }

    suspend fun postponeAlarmByDays(alarmId: Long, days: Int = 1): SaveAlarmResult? {
        val existing = getAlarm(alarmId) ?: return null
        if (!existing.enabled) return null
        val now = Instant.now()
        val postponedStart = AlarmScheduleCalculator.computePostponedStartDate(
            alarm = existing,
            postponeDays = days,
            now = now,
            zone = ZoneId.systemDefault(),
        )
        return saveAlarm(
            existing.copy(
                startDate = postponedStart,
                skippedDate = null,
                snoozeUntil = null,
            )
        )
    }

    suspend fun applyWorkoutProgression(
        updatedPreset: TimerPreset,
        postponeAlarmIds: List<Long> = emptyList(),
    ): List<SaveAlarmResult> {
        if (updatedPreset.id > 0L && presetDao.getById(updatedPreset.id) != null) {
            savePreset(updatedPreset)
        }
        val results = mutableListOf<SaveAlarmResult>()
        for (alarmId in postponeAlarmIds.distinct()) {
            postponeAlarmByDays(alarmId, days = 1)?.let { results.add(it) }
        }
        return results
    }

    suspend fun deleteAlarm(alarmId: Long) {
        val nowMs = System.currentTimeMillis()
        alarmScheduler.cancelAllForAlarm(alarmId)
        db.withTransaction {
            // Remove only unpassed future skips; historical alarm_events remain intact (PRD 6.4 / DC10).
            alarmEventDao.deleteFutureSkippedForAlarm(alarmId, nowMs)
            alarmDao.deleteById(alarmId)
        }
    }

    suspend fun scheduleSnooze(alarmId: Long, minutes: Int): Long? {
        if (minutes <= 0) return null
        val alarm = getAlarm(alarmId) ?: return null
        if (!alarm.enabled) return null

        val now = Instant.now()
        val snoozeTarget = now.toEpochMilli() + minutes * 60_000L
        val nextNormal = AlarmScheduleCalculator.computeNextOccurrence(
            startDate = alarm.startDate,
            alarmTime = alarm.alarmTime,
            intervalDays = alarm.intervalDays,
            now = now,
            zone = ZoneId.systemDefault(),
            skipDate = alarm.skippedDate,
        ).toInstant().toEpochMilli()

        // PRD 3.8: if snooze reaches or exceeds next normal trigger, keep normal only
        if (snoozeTarget >= nextNormal) {
            return null
        }

        alarmDao.updateScheduleFields(
            id = alarm.id,
            nextTriggerAt = snoozeTarget,
            skippedDateIso = alarm.skippedDate?.toString(),
            snoozeUntil = snoozeTarget,
            updatedAt = now.toEpochMilli(),
        )
        alarmScheduler.scheduleSnooze(alarm.id, snoozeTarget)
        return snoozeTarget
    }

    suspend fun onAlarmTriggered(
        alarmId: Long,
        isSnooze: Boolean,
        use24Hour: Boolean,
        scheduledAtWallMs: Long = -1L,
    ): RingingAlarmItem? {
        val now = Instant.now()
        val nowMs = now.toEpochMilli()
        val zone = ZoneId.systemDefault()

        val result = db.withTransaction {
            val alarm = alarmDao.getById(alarmId)?.toDomain() ?: return@withTransaction null
            if (!alarm.enabled) return@withTransaction null

            // Resolve linked timer preset; clean dangling reference if unexpectedly missing (PRD 5.3)
            var linkedPreset: TimerPreset? = null
            if (alarm.timerPresetId != null) {
                linkedPreset = presetDao.getById(alarm.timerPresetId)?.toDomain()
                if (linkedPreset == null) {
                    alarmDao.update(PeriodicAlarmEntity.fromDomain(alarm.copy(timerPresetId = null, updatedAt = nowMs)))
                }
            }

            val resolvedScheduledAtMs: Long
            val scheduledDate = when {
                scheduledAtWallMs > 0L -> {
                    resolvedScheduledAtMs = scheduledAtWallMs
                    Instant.ofEpochMilli(scheduledAtWallMs).atZone(zone).toLocalDate()
                }
                isSnooze -> {
                    resolvedScheduledAtMs = alarm.snoozeUntil ?: (nowMs / 60_000L * 60_000L)
                    Instant.ofEpochMilli(resolvedScheduledAtMs).atZone(zone).toLocalDate()
                }
                else -> {
                    val occurrence = AlarmScheduleCalculator.findTriggeredOccurrence(
                        startDate = alarm.startDate,
                        alarmTime = alarm.alarmTime,
                        intervalDays = alarm.intervalDays,
                        now = now,
                        zone = zone,
                    )
                    resolvedScheduledAtMs = occurrence.toInstant().toEpochMilli()
                    occurrence.toLocalDate()
                }
            }

            val eventKey = "${if (isSnooze) "SNOOZE" else "NORMAL"}:${alarm.id}:$resolvedScheduledAtMs"
            val effectiveTaskType = alarm.effectiveTaskType(linkedPreset)
            val insertedEventId = alarmEventDao.insertIgnore(
                AlarmEventEntity(
                    eventKey = eventKey,
                    alarmId = alarm.id,
                    presetId = linkedPreset?.id,
                    alarmName = alarm.name,
                    taskType = effectiveTaskType.name,
                    status = AlarmEventStatus.TRIGGERED.name,
                    isSnooze = isSnooze,
                    scheduledDateIso = scheduledDate.toString(),
                    scheduledAtWallMs = resolvedScheduledAtMs,
                    occurredAtWallMs = nowMs,
                    dateIso = now.atZone(zone).toLocalDate().toString(),
                    intervalDays = alarm.intervalDays,
                )
            )
            // Deduplicate repeated broadcasts for the exact same round (PRD 6.4 / DC05)
            if (insertedEventId == -1L) {
                return@withTransaction null
            }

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

            // Schedule next normal occurrence strictly after both now and the triggered occurrence
            val searchAfter = if (!isSnooze && resolvedScheduledAtMs > nowMs) {
                Instant.ofEpochMilli(resolvedScheduledAtMs).plusSeconds(1)
            } else {
                now.plusSeconds(1)
            }
            val nextNormal = AlarmScheduleCalculator.computeNextOccurrence(
                startDate = alarm.startDate,
                alarmTime = alarm.alarmTime,
                intervalDays = alarm.intervalDays,
                now = searchAfter,
                zone = zone,
                skipDate = activeSkip,
            )
            val nextNormalMs = nextNormal.toInstant().toEpochMilli()

            val clearedSnooze = if (isSnooze || (alarm.snoozeUntil != null && alarm.snoozeUntil <= nowMs)) {
                null
            } else {
                alarm.snoozeUntil
            }

            val effectiveNext = if (clearedSnooze != null && clearedSnooze < nextNormalMs) {
                clearedSnooze
            } else {
                nextNormalMs
            }

            alarmDao.updateScheduleFields(
                id = alarm.id,
                nextTriggerAt = effectiveNext,
                skippedDateIso = activeSkip?.toString(),
                snoozeUntil = clearedSnooze,
                updatedAt = nowMs,
            )

            Pair(
                nextNormalMs,
                RingingAlarmItem(
                    alarmId = alarm.id,
                    alarmName = alarm.name,
                    remark = alarm.remark,
                    alarmTimeLabel = AlarmScheduleCalculator.formatTime(alarm.alarmTime, use24Hour),
                    intervalLabel = AlarmScheduleCalculator.formatIntervalLabel(alarm.intervalDays),
                    snoozeMinutes = alarm.snoozeMinutes,
                    soundEnabled = alarm.soundEnabled,
                    vibrationEnabled = alarm.vibrationEnabled,
                    ringtoneUri = alarm.ringtoneUri,
                    isSnooze = isSnooze,
                    linkedPreset = linkedPreset,
                    triggeredAtWallMs = nowMs,
                ),
            )
        } ?: return null

        alarmScheduler.scheduleNormal(result.second.alarmId, result.first)
        return result.second
    }

    suspend fun rescheduleAllEnabledAlarms(): Boolean {
        val now = Instant.now()
        val nowMs = now.toEpochMilli()
        val zone = ZoneId.systemDefault()
        val enabledAlarms = alarmDao.getEnabled().map { it.toDomain() }
        var allOk = true

        for (alarm in enabledAlarms) {
            alarmScheduler.cancelAllForAlarm(alarm.id)
            val effective = AlarmScheduleCalculator.computeEffectiveSchedule(alarm, now, zone)
            val nextNormalMs = effective.nextNormalDateTime.toInstant().toEpochMilli()
            alarmDao.updateScheduleFields(
                id = alarm.id,
                nextTriggerAt = effective.triggerAtMillis,
                skippedDateIso = effective.activeSkippedDate?.toString(),
                snoozeUntil = if (effective.isSnooze) alarm.snoozeUntil else null,
                updatedAt = nowMs,
            )
            if (!alarmScheduler.scheduleNormal(alarm.id, nextNormalMs)) {
                allOk = false
            }
            if (effective.isSnooze && !alarmScheduler.scheduleSnooze(alarm.id, effective.triggerAtMillis)) {
                allOk = false
            }
        }
        return allOk
    }

    suspend fun savePreset(preset: TimerPreset): Long {
        val nowMs = System.currentTimeMillis()
        val existing = if (preset.id > 0L) presetDao.getById(preset.id)?.toDomain() else null
        val cleaned = preset.copy(
            name = preset.name.trim().ifEmpty { "未命名计时器" }.take(30),
            prepareSec = preset.prepareSec.coerceIn(0, 3600),
            workSec = preset.workSec.coerceIn(1, 86400),
            restSec = preset.restSec.coerceIn(0, 86400),
            sets = preset.sets.coerceIn(1, 999),
            targetReps = preset.targetReps.coerceIn(1, 200),
            tempoConfig = preset.tempoConfig.copy(
                repPrepSec = preset.tempoConfig.repPrepSec.coerceIn(0, 30),
                repActionSec = preset.tempoConfig.repActionSec.coerceIn(1, 60),
            ),
            progressionStep = preset.progressionStep.coerceIn(1, 300),
            maxTargetValue = preset.maxTargetValue?.takeIf { it >= 1 },
            workLabel = preset.workLabel.trim().ifEmpty { "动作" }.take(10),
            restLabel = preset.restLabel.trim().ifEmpty { "休息" }.take(10),
            cooldownSec = preset.cooldownSec.coerceIn(0, 3600),
            createdAt = existing?.createdAt ?: nowMs,
            updatedAt = nowMs,
            lastUsedAt = existing?.lastUsedAt ?: preset.lastUsedAt,
        )
        return if (cleaned.id > 0L) {
            db.withTransaction {
                presetDao.update(TimerPresetEntity.fromDomain(cleaned))
                workoutLogDao.updatePresetName(cleaned.id, cleaned.name)
                lifeTimerLogDao.updatePresetName(cleaned.id, cleaned.name)
            }
            cleaned.id
        } else {
            presetDao.insert(TimerPresetEntity.fromDomain(cleaned))
        }
    }

    suspend fun touchPresetUsed(presetId: Long) {
        presetDao.touchLastUsed(presetId, System.currentTimeMillis())
    }

    suspend fun deletePreset(presetId: Long) {
        val nowMs = System.currentTimeMillis()
        db.withTransaction {
            presetDao.getById(presetId)?.let { existing ->
                workoutLogDao.updatePresetName(presetId, existing.name)
                lifeTimerLogDao.updatePresetName(presetId, existing.name)
            }
            alarmDao.clearPresetLinks(presetId, nowMs)
            presetDao.deleteById(presetId)
        }
    }

    suspend fun loadActiveTimerState(): ActiveTimerStateEntity? = activeTimerDao.get()

    suspend fun saveActiveTimerState(entity: ActiveTimerStateEntity) = activeTimerDao.save(entity)

    suspend fun clearActiveTimerState() = activeTimerDao.clear()

    // A launch can recover the active task or see its log, never both.
    suspend fun finishWorkout(log: WorkoutLog): Long = db.withTransaction {
        activeTimerDao.clear()
        addWorkoutLog(log)
    }

    suspend fun finishLifeTimer(log: LifeTimerLog): Long = db.withTransaction {
        activeTimerDao.clear()
        addLifeTimerLog(log)
    }

    suspend fun updateWorkoutActualReps(id: Long, reps: Int?) {
        workoutLogDao.updateActualReps(id, reps)
    }

    suspend fun updateWorkoutFeedback(id: Long, feedback: WorkoutFeedback?) {
        workoutLogDao.updateFeedback(id, feedback?.name)
    }

    suspend fun addWorkoutLog(log: WorkoutLog): Long {
        val resolvedName = log.presetId?.let { presetDao.getById(it)?.name } ?: log.presetName
        val cleaned = log.copy(
            presetName = resolvedName.trim().ifEmpty { "训练记录" }.take(30),
            completedSets = log.completedSets.coerceAtLeast(1),
            targetValue = log.targetValue.coerceAtLeast(1),
            totalDurationSec = log.totalDurationSec.coerceAtLeast(0L),
        )
        return workoutLogDao.insert(WorkoutLogEntity.fromDomain(cleaned))
    }

    suspend fun addLifeTimerLog(log: LifeTimerLog): Long {
        val resolvedName = log.presetId?.let { presetDao.getById(it)?.name } ?: log.presetName
        val cleaned = log.copy(
            presetName = resolvedName.trim().ifEmpty { "计时" }.take(30),
            totalDurationSec = log.totalDurationSec.coerceAtLeast(0L),
            completedSets = log.completedSets.coerceAtLeast(1),
        )
        return lifeTimerLogDao.insertIgnore(LifeTimerLogEntity.fromDomain(cleaned))
    }

    suspend fun deleteWorkoutLog(id: Long) = workoutLogDao.deleteById(id)
}
