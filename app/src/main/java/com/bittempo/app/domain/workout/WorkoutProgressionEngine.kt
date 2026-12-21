package com.bittempo.app.domain.workout

import com.bittempo.app.domain.model.ExerciseMode
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.WorkoutFeedback
import com.bittempo.app.domain.timer.TimerEngineMath

data class ProgressionPreview(
    val feedback: WorkoutFeedback,
    val updatedPreset: TimerPreset,
    val summaryText: String,
    val reachedCap: Boolean,
    val capHintText: String?,
    val recommendPostponeAlarm: Boolean,
)

object WorkoutProgressionEngine {

    private const val MIN_WORK_SEC = 5
    private const val MAX_WORK_SEC = 86_400
    private const val MIN_REPS = 1
    private const val MAX_REPS = 200
    private const val REST_ADJUST_STEP_SEC = 15

    fun computeProgression(
        preset: TimerPreset,
        feedback: WorkoutFeedback,
        actualRepsBySet: Map<Int, Int> = emptyMap(),
    ): ProgressionPreview {
        val step = preset.progressionStep.coerceAtLeast(1)
        val isReps = preset.exerciseMode == ExerciseMode.REPS

        return when (feedback) {
            WorkoutFeedback.EASY -> {
                if (isReps) {
                    val cap = preset.maxTargetValue?.coerceAtLeast(MIN_REPS)
                    val upper = cap ?: MAX_REPS
                    val nextReps = (preset.targetReps + step).coerceAtMost(upper)
                    val reachedCap = cap != null && nextReps >= cap
                    val summary = if (nextReps != preset.targetReps) {
                        "下次目标：${preset.targetReps} 次 → $nextReps 次"
                    } else {
                        "下次目标：保持 $nextReps 次（已达上限）"
                    }
                    ProgressionPreview(
                        feedback = feedback,
                        updatedPreset = preset.copy(targetReps = nextReps),
                        summaryText = summary,
                        reachedCap = reachedCap,
                        capHintText = if (reachedCap) "已达到设定上限（${cap}次），建议切换更难的动作变式！" else null,
                        recommendPostponeAlarm = false,
                    )
                } else {
                    val cap = preset.maxTargetValue?.coerceAtLeast(MIN_WORK_SEC)
                    val upper = cap ?: MAX_WORK_SEC
                    val nextWork = (preset.workSec + step).coerceAtMost(upper)
                    val reachedCap = cap != null && nextWork >= cap
                    val oldLabel = TimerEngineMath.formatCompactDuration(preset.workSec)
                    val newLabel = TimerEngineMath.formatCompactDuration(nextWork)
                    val summary = if (nextWork != preset.workSec) {
                        "下次目标：$oldLabel → $newLabel"
                    } else {
                        "下次目标：保持 $newLabel（已达上限）"
                    }
                    ProgressionPreview(
                        feedback = feedback,
                        updatedPreset = preset.copy(workSec = nextWork),
                        summaryText = summary,
                        reachedCap = reachedCap,
                        capHintText = if (reachedCap) {
                            "已达到设定上限（${TimerEngineMath.formatCompactDuration(cap!!)}），建议切换更难的动作变式！"
                        } else {
                            null
                        },
                        recommendPostponeAlarm = false,
                    )
                }
            }

            WorkoutFeedback.JUST_RIGHT -> {
                val keepLabel = if (isReps) {
                    "${preset.sets}组 × ${preset.targetReps}次"
                } else {
                    "${preset.sets}组 × ${TimerEngineMath.formatCompactDuration(preset.workSec)}"
                }
                ProgressionPreview(
                    feedback = feedback,
                    updatedPreset = preset,
                    summaryText = "保持当前目标参数（$keepLabel），继续巩固适应",
                    reachedCap = false,
                    capHintText = null,
                    recommendPostponeAlarm = false,
                )
            }

            WorkoutFeedback.HARD -> {
                if (isReps) {
                    if (preset.targetReps > MIN_REPS) {
                        val nextReps = (preset.targetReps - step).coerceAtLeast(MIN_REPS)
                        ProgressionPreview(
                            feedback = feedback,
                            updatedPreset = preset.copy(targetReps = nextReps),
                            summaryText = "下次目标：${preset.targetReps} 次 → $nextReps 次",
                            reachedCap = false,
                            capHintText = null,
                            recommendPostponeAlarm = true,
                        )
                    } else {
                        val nextRest = (preset.restSec + REST_ADJUST_STEP_SEC).coerceAtMost(MAX_WORK_SEC)
                        ProgressionPreview(
                            feedback = feedback,
                            updatedPreset = preset.copy(restSec = nextRest),
                            summaryText = "次数已至最低，组间休息：${TimerEngineMath.formatCompactDuration(preset.restSec)} → ${TimerEngineMath.formatCompactDuration(nextRest)}",
                            reachedCap = false,
                            capHintText = null,
                            recommendPostponeAlarm = true,
                        )
                    }
                } else {
                    if (preset.workSec > MIN_WORK_SEC) {
                        val nextWork = (preset.workSec - step).coerceAtLeast(MIN_WORK_SEC)
                        ProgressionPreview(
                            feedback = feedback,
                            updatedPreset = preset.copy(workSec = nextWork),
                            summaryText = "下次目标：${TimerEngineMath.formatCompactDuration(preset.workSec)} → ${TimerEngineMath.formatCompactDuration(nextWork)}",
                            reachedCap = false,
                            capHintText = null,
                            recommendPostponeAlarm = true,
                        )
                    } else {
                        val nextRest = (preset.restSec + REST_ADJUST_STEP_SEC).coerceAtMost(MAX_WORK_SEC)
                        ProgressionPreview(
                            feedback = feedback,
                            updatedPreset = preset.copy(restSec = nextRest),
                            summaryText = "时长已至最低，组间休息：${TimerEngineMath.formatCompactDuration(preset.restSec)} → ${TimerEngineMath.formatCompactDuration(nextRest)}",
                            reachedCap = false,
                            capHintText = null,
                            recommendPostponeAlarm = true,
                        )
                    }
                }
            }
        }
    }

    fun suggestFeedbackFromReps(
        targetReps: Int,
        sets: Int,
        actualRepsBySet: Map<Int, Int>,
    ): WorkoutFeedback? {
        if (actualRepsBySet.isEmpty() || sets <= 0) return null
        val targetTotal = targetReps.coerceAtLeast(0) * sets
        val actualTotal = (1..sets).sumOf { setIdx ->
            actualRepsBySet[setIdx] ?: targetReps
        }
        return when {
            actualTotal < targetTotal -> WorkoutFeedback.HARD
            actualTotal > targetTotal -> WorkoutFeedback.EASY
            else -> null
        }
    }

    fun formatTargetSummary(preset: TimerPreset): String = if (preset.isRepsMode) {
        "${preset.sets}组 × ${preset.targetReps}次"
    } else {
        "${preset.sets}组 × ${TimerEngineMath.formatCompactDuration(preset.workSec)}"
    }
}
