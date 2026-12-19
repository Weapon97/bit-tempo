package com.bittempo.app

import android.app.Application
import com.bittempo.app.data.db.AppDatabase
import com.bittempo.app.data.prefs.SettingsRepository
import com.bittempo.app.data.repository.BitTempoRepository
import com.bittempo.app.system.AlarmScheduler
import com.bittempo.app.system.NotificationChannels
import com.bittempo.app.system.SoundAndVibrationEngine
import com.bittempo.app.system.TimerEngineController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BitTempoApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AppDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var alarmScheduler: AlarmScheduler
        private set
    lateinit var repository: BitTempoRepository
        private set
    lateinit var soundEngine: SoundAndVibrationEngine
        private set
    lateinit var timerController: TimerEngineController
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureCreated(this)

        database = AppDatabase.build(this)
        settingsRepository = SettingsRepository(this)
        alarmScheduler = AlarmScheduler(this)
        repository = BitTempoRepository(database, alarmScheduler)
        soundEngine = SoundAndVibrationEngine(this)
        timerController = TimerEngineController(
            context = this,
            repository = repository,
            settingsRepository = settingsRepository,
            soundEngine = soundEngine,
        )

        // Ensure schedules stay consistent after force-stop or system clock changes
        appScope.launch {
            runCatching { repository.rescheduleAllEnabledAlarms() }
        }
        // Recover active or paused timer snapshot if process was reclaimed
        timerController.restorePersistedTaskIfAny()
    }
}
