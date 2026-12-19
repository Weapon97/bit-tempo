package com.bittempo.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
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
        )
    }
}
