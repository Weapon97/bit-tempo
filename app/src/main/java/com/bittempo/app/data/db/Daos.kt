package com.bittempo.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PeriodicAlarmDao {
    @Query("SELECT * FROM periodic_alarms ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<PeriodicAlarmEntity>>

    @Query("SELECT * FROM periodic_alarms ORDER BY createdAt ASC")
    suspend fun getAll(): List<PeriodicAlarmEntity>

    @Query("SELECT * FROM periodic_alarms WHERE id = :id")
    suspend fun getById(id: Long): PeriodicAlarmEntity?

    @Query("SELECT * FROM periodic_alarms WHERE timerPresetId = :presetId ORDER BY createdAt ASC")
    suspend fun getByPresetId(presetId: Long): List<PeriodicAlarmEntity>

    @Query("SELECT * FROM periodic_alarms WHERE enabled = 1")
    suspend fun getEnabled(): List<PeriodicAlarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PeriodicAlarmEntity): Long

    @Update
    suspend fun update(entity: PeriodicAlarmEntity)

    @Query("DELETE FROM periodic_alarms WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE periodic_alarms SET timerPresetId = NULL, updatedAt = :updatedAt WHERE timerPresetId = :presetId")
    suspend fun clearPresetLinks(presetId: Long, updatedAt: Long)

    @Query("UPDATE periodic_alarms SET nextTriggerAt = :nextTriggerAt, skippedDateIso = :skippedDateIso, snoozeUntil = :snoozeUntil, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateScheduleFields(
        id: Long,
        nextTriggerAt: Long?,
        skippedDateIso: String?,
        snoozeUntil: Long?,
        updatedAt: Long,
    )
}

@Dao
interface TimerPresetDao {
    @Query("SELECT * FROM timer_presets ORDER BY COALESCE(lastUsedAt, 0) DESC, createdAt DESC")
    fun observeAll(): Flow<List<TimerPresetEntity>>

    @Query("SELECT * FROM timer_presets ORDER BY COALESCE(lastUsedAt, 0) DESC, createdAt DESC")
    suspend fun getAll(): List<TimerPresetEntity>

    @Query("SELECT * FROM timer_presets WHERE id = :id")
    suspend fun getById(id: Long): TimerPresetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: TimerPresetEntity): Long

    @Update
    suspend fun update(entity: TimerPresetEntity)

    @Query("DELETE FROM timer_presets WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE timer_presets SET lastUsedAt = :lastUsedAt WHERE id = :id")
    suspend fun touchLastUsed(id: Long, lastUsedAt: Long)
}

@Dao
interface ActiveTimerStateDao {
    @Query("SELECT * FROM active_timer_state WHERE singletonId = 1")
    suspend fun get(): ActiveTimerStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(entity: ActiveTimerStateEntity)

    @Query("DELETE FROM active_timer_state")
    suspend fun clear()
}

@Dao
interface WorkoutLogDao {
    @Query(
        """
        SELECT
            w.id,
            w.presetId,
            COALESCE(p.name, w.presetName) AS presetName,
            w.dateIso,
            w.completedAtWallMs,
            w.exerciseMode,
            w.completedSets,
            w.targetValue,
            w.actualTotalReps,
            w.totalDurationSec,
            w.feedback,
            w.isManual,
            w.durationSource,
            w.hasRecordedTime
        FROM workout_logs w
        LEFT JOIN timer_presets p ON w.presetId = p.id
        ORDER BY w.dateIso DESC, w.completedAtWallMs DESC
        """
    )
    fun observeAll(): Flow<List<WorkoutLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: WorkoutLogEntity): Long

    @Query("UPDATE workout_logs SET presetName = :presetName WHERE presetId = :presetId AND presetName != :presetName")
    suspend fun updatePresetName(presetId: Long, presetName: String)

    @Query("UPDATE workout_logs SET actualTotalReps = :reps WHERE id = :id AND isManual = 0")
    suspend fun updateActualReps(id: Long, reps: Int?)

    @Query("UPDATE workout_logs SET feedback = :feedback WHERE id = :id AND isManual = 0")
    suspend fun updateFeedback(id: Long, feedback: String?)

    @Query("DELETE FROM workout_logs WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AlarmEventDao {
    @Query("SELECT * FROM alarm_events ORDER BY dateIso DESC, occurredAtWallMs DESC, id DESC")
    fun observeAll(): Flow<List<AlarmEventEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: AlarmEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReplace(entity: AlarmEventEntity): Long

    @Query("DELETE FROM alarm_events WHERE alarmId = :alarmId AND status = 'SKIPPED' AND scheduledDateIso = :scheduledDateIso")
    suspend fun deleteSkippedForAlarmAndDate(alarmId: Long, scheduledDateIso: String)

    @Query("DELETE FROM alarm_events WHERE alarmId = :alarmId AND status = 'SKIPPED' AND scheduledAtWallMs > :nowMs")
    suspend fun deleteFutureSkippedForAlarm(alarmId: Long, nowMs: Long)

    @Query(
        """
        UPDATE alarm_events
        SET alarmName = :alarmName,
            taskType = :taskType,
            presetId = :presetId,
            intervalDays = :intervalDays
        WHERE alarmId = :alarmId AND status = 'SKIPPED' AND scheduledDateIso = :scheduledDateIso AND scheduledAtWallMs > :nowMs
        """
    )
    suspend fun updateFutureSkippedMeta(
        alarmId: Long,
        scheduledDateIso: String,
        alarmName: String,
        taskType: String,
        presetId: Long?,
        intervalDays: Int,
        nowMs: Long,
    ): Int
}

@Dao
interface LifeTimerLogDao {
    @Query(
        """
        SELECT
            l.id,
            l.runTaskId,
            l.presetId,
            COALESCE(p.name, l.presetName) AS presetName,
            l.sourceAlarmId,
            l.dateIso,
            l.completedAtWallMs,
            l.totalDurationSec,
            l.completedSets
        FROM life_timer_logs l
        LEFT JOIN timer_presets p ON l.presetId = p.id
        ORDER BY l.dateIso DESC, l.completedAtWallMs DESC
        """
    )
    fun observeAll(): Flow<List<LifeTimerLogEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: LifeTimerLogEntity): Long

    @Query("UPDATE life_timer_logs SET presetName = :presetName WHERE presetId = :presetId AND presetName != :presetName")
    suspend fun updatePresetName(presetId: Long, presetName: String)

    @Query("DELETE FROM life_timer_logs WHERE id = :id")
    suspend fun deleteById(id: Long)
}
