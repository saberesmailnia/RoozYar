package com.roozyar.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import androidx.room.Room

@Database(
    entities = [DailyTaskEntity::class, StudyEntryEntity::class, ExerciseEntryEntity::class],
    version = 2,
    exportSchema = false
)
abstract class RoozYarDatabase : RoomDatabase() {
    abstract fun dao(): RoozYarDao
}

object DatabaseProvider {
    @Volatile private var instance: RoozYarDatabase? = null
    fun get(context: Context): RoozYarDatabase = instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(context.applicationContext, RoozYarDatabase::class.java, "roozyar.db")
            .addMigrations(object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    for (table in listOf("daily_tasks", "study_entries", "exercise_entries"))
                        db.execSQL("ALTER TABLE " + table + " ADD COLUMN alarmAt INTEGER NOT NULL DEFAULT 0")
                }
            }).build().also { instance = it }
    }
}
