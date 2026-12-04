package com.roozyar.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_tasks")
data class DailyTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val bulletNotes: String = "",
    val summary: String = "",
    val date: String,
    val category: String,
    val status: String,
    val priority: Int = 2,
    @ColumnInfo(defaultValue = "0") val alarmAt: Long = 0
)

@Entity(tableName = "study_entries")
data class StudyEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val topic: String,
    val readDate: String,
    val keyPoints: String = "",
    val headings: String = "",
    val summary: String = "",
    @ColumnInfo(defaultValue = "0") val alarmAt: Long = 0
)

@Entity(tableName = "exercise_entries")
data class ExerciseEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val exerciseDate: String,
    val durationMinutes: Int = 0,
    val count: Int = 0,
    val note: String = "",
    @ColumnInfo(defaultValue = "0") val alarmAt: Long = 0
)
