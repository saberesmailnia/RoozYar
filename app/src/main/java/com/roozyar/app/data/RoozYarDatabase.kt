package com.roozyar.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [DailyTaskEntity::class, StudyEntryEntity::class, ExerciseEntryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class RoozYarDatabase : RoomDatabase() {
    abstract fun dao(): RoozYarDao
}
