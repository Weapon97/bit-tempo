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
    ALARMS("alarms", "提醒"),
    TIMERS("timers", "计时"),
    CALENDAR("calendar", "日历"),
    SETTINGS("settings", "设置");

    companion object {
        fun fromRoute(route: String?): BottomTab = entries.firstOrNull { it.route == route } ?: ALARMS
    }
}

enum class CalendarScene(val key: String, val label: String) {
    ALL("all", "全部"),
    LIFE("life", "生活"),
    WORKOUT("workout", "运动");

    companion object {
        fun fromKey(key: String?): CalendarScene = entries.firstOrNull { it.key == key } ?: ALL
    }
}

enum class DurationSource {
    MEASURED,
    ESTIMATED,
    UNKNOWN;

    companion object {
        fun fromName(value: String?): DurationSource = entries.firstOrNull { it.name == value } ?: MEASURED
    }
}

enum class AlarmEventStatus(val label: String) {
    TRIGGERED("已提醒"),
    SKIPPED("已跳过");

    companion object {
        fun fromName(value: String?): AlarmEventStatus = entries.firstOrNull { it.name == value } ?: TRIGGERED
    }
}

enum class TaskType(val label: String) {
    LIFE("生活"),
    WORKOUT("运动");

    companion object {
        fun fromName(value: String?): TaskType = entries.firstOrNull { it.name == value } ?: LIFE
    }
}

enum class ExerciseMode(val label: String) {
    TIME("计时"),
    REPS("按次");

    companion object {
        fun fromName(value: String?): ExerciseMode = entries.firstOrNull { it.name == value } ?: TIME
    }
}

enum class TempoCueMode(val label: String) {
    BEEP("嘀声节拍"),
    VOICE("语音引导"),
    SILENT("仅倒计时");

    companion object {
        fun fromName(value: String?): TempoCueMode = entries.firstOrNull { it.name == value } ?: BEEP
    }
}

enum class WorkoutFeedback(val label: String, val subtitle: String) {
    EASY("轻松", "有余力 · 触发进阶"),
    JUST_RIGHT("刚好", "接近力竭 · 保持巩固"),
    HARD("吃力", "动作变形/未完成 · 适度降阶"),
}

data class TempoConfig(
    val repPrepSec: Int = 2,
    val repActionSec: Int = 4,
) {
    val repCycleSec: Int
        get() = repPrepSec.coerceAtLeast(0) + repActionSec.coerceAtLeast(1)

    fun formatCompact(): String = if (repPrepSec > 0) {
        "准备${repPrepSec}s / 动作${repActionSec}s"
    } else {
        "动作${repActionSec}s"
    }
}

enum class TempoSubPhase {
    PREP,
    ACTION,
}

data class TempoRepProgress(
    val currentRep: Int,
    val totalReps: Int,
    val subPhase: TempoSubPhase,
    val subPhaseRemainingSec: Int,
    val subPhaseElapsedSec: Int,
    val subPhaseDurationSec: Int,
)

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
    val taskType: TaskType = TaskType.LIFE,
) {
    fun effectiveTaskType(linkedPreset: TimerPreset?): TaskType = linkedPreset?.taskType ?: taskType
}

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
    val taskType: TaskType = TaskType.LIFE,
    val exerciseMode: ExerciseMode = ExerciseMode.TIME,
    val targetReps: Int = 5,
    val tempoConfig: TempoConfig = TempoConfig(),
    val tempoCueMode: TempoCueMode = TempoCueMode.BEEP,
    val progressionStep: Int = 5,
    val maxTargetValue: Int? = null,
    val tempoEnabled: Boolean = true,
    val workLabel: String = "动作",
    val restLabel: String = "休息",
    val cooldownSec: Int = 0,
    val voiceAnnounceEnabled: Boolean = false,
) {
    val isWorkout: Boolean get() = taskType == TaskType.WORKOUT
    val isRepsMode: Boolean get() = isWorkout && exerciseMode == ExerciseMode.REPS
    val isTempoRepsMode: Boolean get() = isRepsMode && tempoEnabled
    val isFreeRepsMode: Boolean get() = isRepsMode && !tempoEnabled
    val effectiveWorkLabel: String get() = workLabel.trim().ifEmpty { "动作" }
    val effectiveRestLabel: String get() = restLabel.trim().ifEmpty { "休息" }
    val effectiveWorkSec: Int
        get() = when {
            isTempoRepsMode -> targetReps.coerceAtLeast(1) * tempoConfig.repCycleSec
            isFreeRepsMode -> 0
            else -> workSec
        }
    val totalWorkSec: Long get() = effectiveWorkSec.toLong() * sets.toLong()
    val totalRestSec: Long get() = restSec.toLong() * (sets - 1).coerceAtLeast(0).toLong()
    val totalDurationSec: Long get() = prepareSec.toLong() + totalWorkSec + totalRestSec + cooldownSec.toLong()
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
    val taskType: TaskType = TaskType.LIFE,
    val exerciseMode: ExerciseMode = ExerciseMode.TIME,
    val targetReps: Int = 5,
    val tempoConfig: TempoConfig = TempoConfig(),
    val tempoCueMode: TempoCueMode = TempoCueMode.BEEP,
    val progressionStep: Int = 5,
    val maxTargetValue: Int? = null,
    val tempoEnabled: Boolean = true,
    val workLabel: String = "动作",
    val restLabel: String = "休息",
    val cooldownSec: Int = 0,
    val voiceAnnounceEnabled: Boolean = false,
) {
    val isWorkout: Boolean get() = taskType == TaskType.WORKOUT
    val isRepsMode: Boolean get() = isWorkout && exerciseMode == ExerciseMode.REPS
    val isTempoRepsMode: Boolean get() = isRepsMode && tempoEnabled
    val isFreeRepsMode: Boolean get() = isRepsMode && !tempoEnabled
    val effectiveWorkLabel: String get() = workLabel.trim().ifEmpty { "动作" }
    val effectiveRestLabel: String get() = restLabel.trim().ifEmpty { "休息" }
    val effectiveWorkSec: Int
        get() = when {
            isTempoRepsMode -> targetReps.coerceAtLeast(1) * tempoConfig.repCycleSec
            isFreeRepsMode -> 0
            else -> workSec
        }
    val totalWorkSec: Long get() = effectiveWorkSec.toLong() * sets.toLong()
    val totalRestSec: Long get() = restSec.toLong() * (sets - 1).coerceAtLeast(0).toLong()
    val totalDurationSec: Long get() = prepareSec.toLong() + totalWorkSec + totalRestSec + cooldownSec.toLong()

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
                taskType = preset.taskType,
                exerciseMode = preset.exerciseMode,
                targetReps = preset.targetReps,
                tempoConfig = preset.tempoConfig,
                tempoCueMode = preset.tempoCueMode,
                progressionStep = preset.progressionStep,
                maxTargetValue = preset.maxTargetValue,
                tempoEnabled = preset.tempoEnabled,
                workLabel = preset.workLabel,
                restLabel = preset.restLabel,
                cooldownSec = preset.cooldownSec,
                voiceAnnounceEnabled = preset.voiceAnnounceEnabled,
            )
    }
}

enum class TimerPhase {
    IDLE,
    PREPARE,
    WORK,
    REST,
    COOLDOWN,
    PAUSED,
    FINISHED;

    val isRunning: Boolean
        get() = this == PREPARE || this == WORK || this == REST || this == COOLDOWN

    val isActiveTask: Boolean
        get() = isRunning || this == PAUSED
}

enum class TimerCue {
    PREPARE_START,
    COUNTDOWN_TICK,
    WORK_START,
    REST_START,
    COOLDOWN_START,
    FINISHED,
    PAUSE_RESUME,
    TEMPO_REP_PREP,
    TEMPO_REP_ACTION,
    TEMPO_SEC_TICK,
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
    val lastTempoBeatKey: Int = -1,
    val completedRepsBySet: Map<Int, Int> = emptyMap(),
    val phaseStartElapsedMs: Long = 0L,
    val elapsedInPhaseMs: Long = 0L,
    val accumulatedActualWorkMs: Long = 0L,
    val selectedFeedback: WorkoutFeedback? = null,
) {
    val effectivePhase: TimerPhase
        get() = if (phase == TimerPhase.PAUSED) (pausedFromPhase ?: TimerPhase.WORK) else phase

    val isActive: Boolean
        get() = snapshot != null && phase.isActiveTask

    val hasTimerEntry: Boolean
        get() = isActive || (phase == TimerPhase.FINISHED && snapshot?.isWorkout == true)
}

data class WorkoutLog(
    val id: Long = 0L,
    val presetId: Long? = null,
    val presetName: String,
    val date: LocalDate,
    val completedAtWallMs: Long = System.currentTimeMillis(),
    val exerciseMode: ExerciseMode = ExerciseMode.TIME,
    val completedSets: Int = 1,
    val targetValue: Int = 30,
    val actualTotalReps: Int? = null,
    val totalDurationSec: Long = 0L,
    val feedback: WorkoutFeedback? = null,
    val isManual: Boolean = false,
    val durationSource: DurationSource = if (isManual) {
        if (totalDurationSec > 0L) DurationSource.ESTIMATED else DurationSource.UNKNOWN
    } else if (totalDurationSec > 0L) {
        DurationSource.MEASURED
    } else {
        DurationSource.UNKNOWN
    },
    val hasRecordedTime: Boolean = true,
)

data class AlarmEvent(
    val id: Long = 0L,
    val eventKey: String,
    val alarmId: Long?,
    val presetId: Long?,
    val alarmName: String,
    val taskType: TaskType,
    val status: AlarmEventStatus,
    val isSnooze: Boolean = false,
    val scheduledDate: LocalDate,
    val scheduledAtWallMs: Long,
    val occurredAtWallMs: Long,
    val date: LocalDate,
    val intervalDays: Int = 1,
)

data class LifeTimerLog(
    val id: Long = 0L,
    val runTaskId: String,
    val presetId: Long?,
    val presetName: String,
    val sourceAlarmId: Long?,
    val date: LocalDate,
    val completedAtWallMs: Long,
    val totalDurationSec: Long,
    val completedSets: Int = 1,
)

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
