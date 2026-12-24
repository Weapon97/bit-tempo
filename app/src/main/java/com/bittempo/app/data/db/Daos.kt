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
            w.isManual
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

    @Query("UPDATE workout_logs SET actualTotalReps = :reps, feedback = COALESCE(:feedback, feedback) WHERE id = :id AND isManual = 0")
    suspend fun updateResult(id: Long, reps: Int?, feedback: String?)

    @Query("DELETE FROM workout_logs WHERE id = :id")
    suspend fun deleteById(id: Long)
}
