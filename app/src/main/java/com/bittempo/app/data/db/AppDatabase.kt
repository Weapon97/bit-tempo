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
    ],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun periodicAlarmDao(): PeriodicAlarmDao
    abstract fun timerPresetDao(): TimerPresetDao
    abstract fun activeTimerStateDao(): ActiveTimerStateDao
    abstract fun workoutLogDao(): WorkoutLogDao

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

        fun build(context: Context): AppDatabase = Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "bittempo.db",
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build()
    }
}
