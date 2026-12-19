package com.bittempo.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PeriodicAlarmEntity::class,
        TimerPresetEntity::class,
        ActiveTimerStateEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun periodicAlarmDao(): PeriodicAlarmDao
    abstract fun timerPresetDao(): TimerPresetDao
    abstract fun activeTimerStateDao(): ActiveTimerStateDao

    companion object {
        fun build(context: Context): AppDatabase = Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "bittempo.db",
        ).build()
    }
}
