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
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun periodicAlarmDao(): PeriodicAlarmDao
    abstract fun timerPresetDao(): TimerPresetDao
    abstract fun activeTimerStateDao(): ActiveTimerStateDao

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

        fun build(context: Context): AppDatabase = Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "bittempo.db",
        )
            .addMigrations(MIGRATION_1_2)
            .build()
    }
}
