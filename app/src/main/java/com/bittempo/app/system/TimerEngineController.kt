package com.bittempo.app.system

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.bittempo.app.data.db.ActiveTimerStateEntity
import com.bittempo.app.data.prefs.SettingsRepository
import com.bittempo.app.data.repository.BitTempoRepository
import com.bittempo.app.domain.model.TimerCue
import com.bittempo.app.domain.model.TimerPhase
import com.bittempo.app.domain.model.TimerPreset
import com.bittempo.app.domain.model.TimerRunSnapshot
import com.bittempo.app.domain.model.TimerRuntimeState
import com.bittempo.app.domain.model.WorkoutFeedback
import com.bittempo.app.domain.timer.TimerEngineMath
import com.bittempo.app.domain.workout.actualTotalReps
import com.bittempo.app.domain.workout.completedLifeTimer
import com.bittempo.app.domain.workout.completedWorkout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class TimerEngineController(
    private val context: Context,
    private val repository: BitTempoRepository,
    private val settingsRepository: SettingsRepository,
    private val soundEngine: SoundAndVibrationEngine,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(TimerRuntimeState())
    val state: StateFlow<TimerRuntimeState> = _state.asStateFlow()

    private val lock = Any()

    // Queue Room writes in event order, including a restart immediately after finishing.
    private val writes = Mutex()
    private var completedLog: Pair<String, Long>? = null
    private var completedLifeTaskId: String? = null

    private fun enqueueWrite(block: suspend () -> Unit) {
        scope.launch { writes.withLock { block() } }
    }

    fun hasActiveTask(): Boolean = _state.value.isActive

    fun startPreset(preset: TimerPreset, sourceAlarmId: Long? = null) {
        val snapshot = TimerRunSnapshot.fromPreset(preset, sourceAlarmId)
        startSnapshot(snapshot)
        scope.launch(Dispatchers.IO) {
            if (preset.id > 0L) {
                repository.touchPresetUsed(preset.id)
            }
        }
    }

    fun startSnapshot(snapshot: TimerRunSnapshot) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val result = synchronized(lock) {
            val step = TimerEngineMath.start(snapshot, nowElapsed, nowWall)
            _state.value = step.state
            step
        }
        persistStateAsync(result.state, nowElapsed, nowWall)
        result.cue?.let { playCueAsync(it, snapshot, result.tempoSpeech) }
        ensureForegroundServiceRunning()
    }

    fun pause() {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val result = synchronized(lock) {
            val current = _state.value
            if (!current.phase.isRunning) return
            val step = TimerEngineMath.pause(current, nowElapsed)
            _state.value = step.state
            step
        }
        persistStateAsync(result.state, nowElapsed, nowWall)
        result.state.snapshot?.let { snap ->
            result.cue?.let { playCueAsync(it, snap, result.tempoSpeech) }
        }
        updateForegroundService()
    }

    fun resume() {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val result = synchronized(lock) {
            val current = _state.value
            if (current.phase != TimerPhase.PAUSED) return
            val step = TimerEngineMath.resume(current, nowElapsed)
            _state.value = step.state
            step
        }
        persistStateAsync(result.state, nowElapsed, nowWall)
        result.state.snapshot?.let { snap ->
            result.cue?.let { playCueAsync(it, snap, result.tempoSpeech) }
        }
        ensureForegroundServiceRunning()
    }

    /**
     * Resets using the immutable launch snapshot (so editing the preset mid-run never mutates
     * the running task, matching PRD Section 5.3 / LT12).
     */
    fun resetCurrent() {
        val snap = _state.value.snapshot ?: return
        startSnapshot(snap)
    }

    fun stopAndClear() {
        synchronized(lock) {
            _state.value = TimerRuntimeState()
        }
        enqueueWrite { repository.clearActiveTimerState() }
        stopForegroundService()
    }

    fun adjustSetReps(setNumber: Int, delta: Int) {
        val current = _state.value
        val snap = current.snapshot ?: return
        val existing = current.completedRepsBySet[setNumber] ?: snap.targetReps
        setSetReps(setNumber, existing + delta)
    }

    fun completeCurrentSet() {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val result = synchronized(lock) {
            val current = _state.value
            val step = TimerEngineMath.completeCurrentSet(current, nowElapsed)
            if (!step.phaseChanged) return
            _state.value = step.state
            step
        }
        persistStateAsync(result.state, nowElapsed, nowWall)
        result.state.snapshot?.let { snap ->
            result.cue?.let { playCueAsync(it, snap, result.tempoSpeech) }
        }
        if (result.state.phase.isRunning) {
            ensureForegroundServiceRunning()
        } else {
            updateForegroundService()
        }
    }

    fun setSetReps(setNumber: Int, reps: Int) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val updated = synchronized(lock) {
            val current = _state.value
            if (current.snapshot == null) return
            val next = TimerEngineMath.updateCompletedReps(current, setNumber, reps)
            _state.value = next
            next
        }
        if (updated.phase.isActiveTask) {
            persistStateAsync(updated, nowElapsed, nowWall)
        } else if (updated.phase == TimerPhase.FINISHED) {
            updateActualReps(updated)
        }
    }

    private fun updateActualReps(state: TimerRuntimeState) {
        enqueueWrite {
            val (_, id) = completedLog?.takeIf { it.first == state.taskId } ?: return@enqueueWrite
            repository.updateWorkoutActualReps(id, state.actualTotalReps)
        }
    }

    private fun writeFeedback(taskId: String, feedback: WorkoutFeedback?) {
        enqueueWrite {
            val (_, id) = completedLog?.takeIf { it.first == taskId } ?: return@enqueueWrite
            repository.updateWorkoutFeedback(id, feedback)
        }
    }

    fun setWorkoutFeedback(taskId: String, feedback: WorkoutFeedback?) {
        val accepted = synchronized(lock) {
            val current = _state.value
            if (current.taskId != taskId || current.phase != TimerPhase.FINISHED) return@synchronized false
            _state.value = current.copy(selectedFeedback = feedback)
            true
        }
        if (accepted) {
            writeFeedback(taskId, feedback)
        }
    }

    fun confirmWorkout(taskId: String, feedback: WorkoutFeedback): Boolean {
        val current = _state.value
        if (current.taskId != taskId || current.phase != TimerPhase.FINISHED) return false
        writeFeedback(taskId, feedback)
        stopAndClear()
        return true
    }

    /**
     * Called by TimerForegroundService on every 100ms tick (and when UI resumes).
     */
    fun tickNow(): TimerRuntimeState {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val result = synchronized(lock) {
            val current = _state.value
            if (!current.phase.isRunning) return current
            val step = TimerEngineMath.tick(current, nowElapsed)
            _state.value = step.state
            step
        }

        val snap = result.state.snapshot
        if (result.cue != null && snap != null) {
            playCueAsync(result.cue, snap, result.tempoSpeech)
        }
        if (result.phaseChanged) {
            persistStateAsync(result.state, nowElapsed, nowWall)
        }
        return result.state
    }

    /**
     * Restores persisted active/paused timer snapshot after process death without
     * restarting from scratch, replaying expired cues, auto-starting a foreground service
     * from background broadcasts, or fabricating completed workout logs for expired timers.
     */
    fun restorePersistedTaskIfAny() {
        enqueueWrite {
            if (_state.value.phase != TimerPhase.IDLE) return@enqueueWrite
            val saved = repository.loadActiveTimerState() ?: return@enqueueWrite
            val nowElapsed = SystemClock.elapsedRealtime()
            val nowWall = System.currentTimeMillis()
            val recovered = TimerEngineMath.recoverPersisted(
                restoredRaw = saved.toRuntimeState(),
                savedPhaseEndElapsedMs = saved.phaseEndElapsedMs,
                savedPhaseEndWallMs = saved.phaseEndWallMs,
                savedPhaseStartElapsedMs = saved.phaseStartElapsedMs,
                savedPhaseStartWallMs = saved.phaseStartWallMs,
                nowElapsedMs = nowElapsed,
                nowWallMs = nowWall,
            )
            val accepted = synchronized(lock) {
                if (_state.value.phase != TimerPhase.IDLE) return@enqueueWrite
                if (recovered != null) {
                    _state.value = recovered
                    true
                } else {
                    false
                }
            }
            if (accepted && recovered != null) {
                val changed = saved.phase != recovered.phase.name ||
                    saved.pausedFromPhase != recovered.pausedFromPhase?.name ||
                    saved.currentSet != recovered.currentSet ||
                    saved.completedSets != recovered.completedSets ||
                    saved.remainingMs != recovered.remainingMs ||
                    saved.elapsedInPhaseMs != recovered.elapsedInPhaseMs
                if (changed) {
                    ActiveTimerStateEntity.fromRuntimeState(recovered, nowElapsed, nowWall)?.let {
                        repository.saveActiveTimerState(it)
                    }
                }
            } else {
                repository.clearActiveTimerState()
            }
        }
    }

    private fun playCueAsync(cue: TimerCue, snapshot: TimerRunSnapshot, tempoSpeech: String? = null) {
        scope.launch(Dispatchers.IO) {
            val settings = settingsRepository.getSnapshot()
            soundEngine.playTempoOrTimerCue(
                cue = cue,
                speechText = tempoSpeech,
                snapshot = snapshot,
                focusMode = settings.audioFocusMode,
                suppressBecauseAlarmRinging = AlarmRingingService.isRingingFlow.value,
            )
        }
    }

    private fun persistStateAsync(state: TimerRuntimeState, nowElapsed: Long, nowWall: Long) {
        enqueueWrite {
            val log = state.completedWorkout(nowWall)
            if (log != null) {
                if (completedLog?.first != state.taskId) {
                    completedLog = state.taskId to repository.finishWorkout(log)
                }
                return@enqueueWrite
            }
            val lifeLog = state.completedLifeTimer(nowWall)
            if (lifeLog != null) {
                if (completedLifeTaskId != state.taskId) {
                    completedLifeTaskId = state.taskId
                    repository.finishLifeTimer(lifeLog)
                }
                return@enqueueWrite
            }
            val entity = ActiveTimerStateEntity.fromRuntimeState(state, nowElapsed, nowWall)
            if (entity != null) {
                repository.saveActiveTimerState(entity)
            } else {
                repository.clearActiveTimerState()
            }
        }
    }

    private fun ensureForegroundServiceRunning() {
        val intent = Intent(context, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_START_OR_SYNC
        }
        runCatching { ContextCompat.startForegroundService(context, intent) }
    }

    private fun updateForegroundService() {
        val intent = Intent(context, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_START_OR_SYNC
        }
        runCatching { context.startService(intent) }
    }

    private fun stopForegroundService() {
        val intent = Intent(context, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_STOP
        }
        runCatching { context.stopService(intent) }
    }
}
