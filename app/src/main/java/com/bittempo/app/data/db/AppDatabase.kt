package com.bittempo.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PeriodicAlarmEntity::class,
        TimerPresetEntity::class,
        ActiveTimerStateEntity::class,
        WorkoutLogEntity::class,
        AlarmEventEntity::class,
        LifeTimerLogEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun periodicAlarmDao(): PeriodicAlarmDao
    abstract fun timerPresetDao(): TimerPresetDao
    abstract fun activeTimerStateDao(): ActiveTimerStateDao
    abstract fun workoutLogDao(): WorkoutLogDao
    abstract fun alarmEventDao(): AlarmEventDao
    abstract fun lifeTimerLogDao(): LifeTimerLogDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE periodic_alarms ADD COLUMN taskType TEXT NOT NULL DEFAULT 'LIFE'")

                db.execSQL("ALTER TABLE timer_presets ADD COLUMN taskType TEXT NOT NULL DEFAULT 'LIFE'")
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN exerciseMode TEXT NOT NULL DEFAULT 'TIME'")
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN targetReps INTEGER NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN repPrepSec INTEGER NOT NULL DEFAULT 2")
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN repActionSec INTEGER NOT NULL DEFAULT 4")
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN tempoCueMode TEXT NOT NULL DEFAULT 'BEEP'")
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN progressionStep INTEGER NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN maxTargetValue INTEGER DEFAULT NULL")

                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN taskType TEXT NOT NULL DEFAULT 'LIFE'")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN exerciseMode TEXT NOT NULL DEFAULT 'TIME'")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN targetReps INTEGER NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN repPrepSec INTEGER NOT NULL DEFAULT 2")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN repActionSec INTEGER NOT NULL DEFAULT 4")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN tempoCueMode TEXT NOT NULL DEFAULT 'BEEP'")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN progressionStep INTEGER NOT NULL DEFAULT 5")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN maxTargetValue INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN lastTempoBeatKey INTEGER NOT NULL DEFAULT -1")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN completedRepsSerialized TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS workout_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        presetId INTEGER,
                        presetName TEXT NOT NULL,
                        dateIso TEXT NOT NULL,
                        completedAtWallMs INTEGER NOT NULL,
                        exerciseMode TEXT NOT NULL,
                        completedSets INTEGER NOT NULL,
                        targetValue INTEGER NOT NULL,
                        actualTotalReps INTEGER,
                        totalDurationSec INTEGER NOT NULL,
                        feedback TEXT,
                        isManual INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_logs_dateIso ON workout_logs (dateIso)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_workout_logs_presetId ON workout_logs (presetId)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN tempoEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN tempoEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN phaseStartElapsedMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN phaseStartWallMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN elapsedInPhaseMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN accumulatedActualWorkMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN workLabel TEXT NOT NULL DEFAULT '动作'")
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN restLabel TEXT NOT NULL DEFAULT '休息'")
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN cooldownSec INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE timer_presets ADD COLUMN voiceAnnounceEnabled INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN workLabel TEXT NOT NULL DEFAULT '动作'")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN restLabel TEXT NOT NULL DEFAULT '休息'")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN cooldownSec INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE active_timer_state ADD COLUMN voiceAnnounceEnabled INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workout_logs ADD COLUMN durationSource TEXT NOT NULL DEFAULT 'MEASURED'")
                db.execSQL("ALTER TABLE workout_logs ADD COLUMN hasRecordedTime INTEGER NOT NULL DEFAULT 1")
                db.execSQL(
                    """
                    UPDATE workout_logs
                    SET hasRecordedTime = 0,
                        durationSource = CASE WHEN totalDurationSec > 0 THEN 'ESTIMATED' ELSE 'UNKNOWN' END
                    WHERE isManual = 1
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE workout_logs
                    SET durationSource = 'UNKNOWN'
                    WHERE isManual = 0 AND totalDurationSec <= 0
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS alarm_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        eventKey TEXT NOT NULL,
                        alarmId INTEGER,
                        presetId INTEGER,
                        alarmName TEXT NOT NULL,
                        taskType TEXT NOT NULL,
                        status TEXT NOT NULL,
                        isSnooze INTEGER NOT NULL,
                        scheduledDateIso TEXT NOT NULL,
                        scheduledAtWallMs INTEGER NOT NULL,
                        occurredAtWallMs INTEGER NOT NULL,
                        dateIso TEXT NOT NULL,
                        intervalDays INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_alarm_events_eventKey ON alarm_events (eventKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_alarm_events_dateIso ON alarm_events (dateIso)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_alarm_events_alarmId ON alarm_events (alarmId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS life_timer_logs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        runTaskId TEXT NOT NULL,
                        presetId INTEGER,
                        presetName TEXT NOT NULL,
                        sourceAlarmId INTEGER,
                        dateIso TEXT NOT NULL,
                        completedAtWallMs INTEGER NOT NULL,
                        totalDurationSec INTEGER NOT NULL,
                        completedSets INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_life_timer_logs_runTaskId ON life_timer_logs (runTaskId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_life_timer_logs_dateIso ON life_timer_logs (dateIso)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_life_timer_logs_presetId ON life_timer_logs (presetId)")
            }
        }

        fun build(context: Context): AppDatabase = Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "bittempo.db",
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .build()
    }
}
