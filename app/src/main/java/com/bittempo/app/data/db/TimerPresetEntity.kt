package com.bittempo.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.TaskType
import com.bittempo.app.domain.model.TempoConfig
import com.bittempo.app.domain.model.TempoCueMode
import com.bittempo.app.domain.model.TimerPreset

@Entity(tableName = "timer_presets")
data class TimerPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val prepareSec: Int,
    val workSec: Int,
    val restSec: Int,
    val sets: Int,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val countdownEnabled: Boolean,
    val keepScreenOn: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val lastUsedAt: Long?,
    val taskType: String = "LIFE",
    val exerciseMode: String = "TIME",
    val targetReps: Int = 5,
    val repPrepSec: Int = 2,
    val repActionSec: Int = 4,
    val tempoCueMode: String = "BEEP",
    val progressionStep: Int = 5,
    val maxTargetValue: Int? = null,
    val tempoEnabled: Boolean = true,
    val workLabel: String = "动作",
    val restLabel: String = "休息",
    val cooldownSec: Int = 0,
    val voiceAnnounceEnabled: Boolean = false,
) {
    fun toDomain(): TimerPreset = TimerPreset(
        id = id,
        name = name,
        prepareSec = prepareSec.coerceIn(0, 3600),
        workSec = workSec.coerceIn(1, 86400),
        restSec = restSec.coerceIn(0, 86400),
        sets = sets.coerceIn(1, 999),
        soundEnabled = soundEnabled,
        vibrationEnabled = vibrationEnabled,
        countdownEnabled = countdownEnabled,
        keepScreenOn = keepScreenOn,
        createdAt = createdAt,
        updatedAt = updatedAt,
        lastUsedAt = lastUsedAt,
        taskType = TaskType.fromName(taskType),
        exerciseMode = ExerciseMode.fromName(exerciseMode),
        targetReps = targetReps.coerceIn(1, 200),
        tempoConfig = TempoConfig(
            repPrepSec = repPrepSec.coerceIn(0, 30),
            repActionSec = repActionSec.coerceIn(1, 60),
        ),
        tempoCueMode = TempoCueMode.fromName(tempoCueMode),
        progressionStep = progressionStep.coerceIn(1, 300),
        maxTargetValue = maxTargetValue?.takeIf { it >= 1 },
        tempoEnabled = tempoEnabled,
        workLabel = workLabel.trim().ifEmpty { "动作" }.take(10),
        restLabel = restLabel.trim().ifEmpty { "休息" }.take(10),
        cooldownSec = cooldownSec.coerceIn(0, 3600),
        voiceAnnounceEnabled = voiceAnnounceEnabled,
    )

    companion object {
        fun fromDomain(preset: TimerPreset): TimerPresetEntity = TimerPresetEntity(
            id = preset.id,
            name = preset.name,
            prepareSec = preset.prepareSec.coerceIn(0, 3600),
            workSec = preset.workSec.coerceIn(1, 86400),
            restSec = preset.restSec.coerceIn(0, 86400),
            sets = preset.sets.coerceIn(1, 999),
            soundEnabled = preset.soundEnabled,
            vibrationEnabled = preset.vibrationEnabled,
            countdownEnabled = preset.countdownEnabled,
            keepScreenOn = preset.keepScreenOn,
            createdAt = preset.createdAt,
            updatedAt = preset.updatedAt,
            lastUsedAt = preset.lastUsedAt,
            taskType = preset.taskType.name,
            exerciseMode = preset.exerciseMode.name,
            targetReps = preset.targetReps.coerceIn(1, 200),
            repPrepSec = preset.tempoConfig.repPrepSec.coerceIn(0, 30),
            repActionSec = preset.tempoConfig.repActionSec.coerceIn(1, 60),
            tempoCueMode = preset.tempoCueMode.name,
            progressionStep = preset.progressionStep.coerceIn(1, 300),
            maxTargetValue = preset.maxTargetValue?.takeIf { it >= 1 },
            tempoEnabled = preset.tempoEnabled,
            workLabel = preset.workLabel.trim().ifEmpty { "动作" }.take(10),
            restLabel = preset.restLabel.trim().ifEmpty { "休息" }.take(10),
            cooldownSec = preset.cooldownSec.coerceIn(0, 3600),
            voiceAnnounceEnabled = preset.voiceAnnounceEnabled,
        )
    }
}
