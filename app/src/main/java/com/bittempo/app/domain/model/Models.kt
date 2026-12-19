package com.bittempo.app.domain.model

import java.time.LocalDate
import java.time.LocalTime

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AudioFocusMode(val key: String, val label: String, val description: String) {
    DUCK("duck", "压低背景音乐（推荐）", "提示期间短暂降低背景音乐音量，结束后立即恢复"),
    MIX("mix", "混合播放", "与背景音乐同时播放提示音，不请求音频焦点"),
    VIBRATE_ONLY("vibrate_only", "仅震动", "全局关闭计时提示音，仅保留震动反馈"),
    SILENT("silent", "静音模式", "全局关闭计时提示音与震动，仅视觉提示");

    companion object {
        fun fromKey(key: String?): AudioFocusMode = entries.firstOrNull { it.key == key } ?: DUCK
    }
}

enum class BottomTab(val route: String, val label: String) {
    ALARMS("alarms", "周期闹钟"),
    TIMERS("timers", "间歇计时"),
    SETTINGS("settings", "设置");

    companion object {
        fun fromRoute(route: String?): BottomTab = entries.firstOrNull { it.route == route } ?: ALARMS
    }
}

data class PeriodicAlarm(
    val id: Long = 0L,
    val name: String = "闹钟",
    val remark: String = "",
    val alarmTime: LocalTime,
    val startDate: LocalDate,
    val intervalDays: Int = 1,
    val enabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val ringtoneUri: String? = null,
    val snoozeMinutes: Int = 10,
    val snoozeUntil: Long? = null,
    val skippedDate: LocalDate? = null,
    val timerPresetId: Long? = null,
    val nextTriggerAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

data class TimerPreset(
    val id: Long = 0L,
    val name: String = "未命名计时器",
    val prepareSec: Int = 5,
    val workSec: Int = 30,
    val restSec: Int = 60,
    val sets: Int = 5,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val countdownEnabled: Boolean = true,
    val keepScreenOn: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long? = null,
) {
    val totalWorkSec: Long get() = workSec.toLong() * sets.toLong()
    val totalRestSec: Long get() = restSec.toLong() * (sets - 1).coerceAtLeast(0).toLong()
    val totalDurationSec: Long get() = prepareSec.toLong() + totalWorkSec + totalRestSec
}

data class TimerRunSnapshot(
    val presetId: Long,
    val presetName: String,
    val sourceAlarmId: Long?,
    val prepareSec: Int,
    val workSec: Int,
    val restSec: Int,
    val sets: Int,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val countdownEnabled: Boolean,
    val keepScreenOn: Boolean,
) {
    val totalWorkSec: Long get() = workSec.toLong() * sets.toLong()
    val totalRestSec: Long get() = restSec.toLong() * (sets - 1).coerceAtLeast(0).toLong()
    val totalDurationSec: Long get() = prepareSec.toLong() + totalWorkSec + totalRestSec

    companion object {
        fun fromPreset(preset: TimerPreset, sourceAlarmId: Long? = null): TimerRunSnapshot =
            TimerRunSnapshot(
                presetId = preset.id,
                presetName = preset.name,
                sourceAlarmId = sourceAlarmId,
                prepareSec = preset.prepareSec,
                workSec = preset.workSec,
                restSec = preset.restSec,
                sets = preset.sets,
                soundEnabled = preset.soundEnabled,
                vibrationEnabled = preset.vibrationEnabled,
                countdownEnabled = preset.countdownEnabled,
                keepScreenOn = preset.keepScreenOn,
            )
    }
}

enum class TimerPhase {
    IDLE,
    PREPARE,
    WORK,
    REST,
    PAUSED,
    FINISHED;

    val isRunning: Boolean
        get() = this == PREPARE || this == WORK || this == REST

    val isActiveTask: Boolean
        get() = isRunning || this == PAUSED
}

enum class TimerCue {
    PREPARE_START,
    COUNTDOWN_TICK,
    WORK_START,
    REST_START,
    FINISHED,
    PAUSE_RESUME,
}

data class TimerRuntimeState(
    val taskId: String = "",
    val snapshot: TimerRunSnapshot? = null,
    val phase: TimerPhase = TimerPhase.IDLE,
    val pausedFromPhase: TimerPhase? = null,
    val currentSet: Int = 1,
    val completedSets: Int = 0,
    val phaseDurationMs: Long = 0L,
    val phaseEndElapsedMs: Long = 0L,
    val remainingMs: Long = 0L,
    val cuedCountdownMask: Int = 0,
    val startedAtWallMs: Long = 0L,
    val pausedAtElapsedMs: Long? = null,
    val accumulatedPauseMs: Long = 0L,
) {
    val effectivePhase: TimerPhase
        get() = if (phase == TimerPhase.PAUSED) (pausedFromPhase ?: TimerPhase.WORK) else phase

    val isActive: Boolean
        get() = snapshot != null && phase.isActiveTask
}

data class RingingAlarmItem(
    val alarmId: Long,
    val alarmName: String,
    val remark: String,
    val alarmTimeLabel: String,
    val intervalLabel: String,
    val snoozeMinutes: Int,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val ringtoneUri: String?,
    val isSnooze: Boolean,
    val linkedPreset: TimerPreset?,
    val triggeredAtWallMs: Long,
)
