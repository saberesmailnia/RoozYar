package com.roozyar.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RoozYarDao {
    @Query("SELECT * FROM daily_tasks ORDER BY date DESC, id DESC")
    fun observeDaily(): Flow<List<DailyTaskEntity>>
    @Query("SELECT * FROM study_entries ORDER BY readDate DESC, id DESC")
    fun observeStudy(): Flow<List<StudyEntryEntity>>
    @Query("SELECT * FROM exercise_entries ORDER BY exerciseDate DESC, id DESC")
    fun observeExercise(): Flow<List<ExerciseEntryEntity>>

    @Query("SELECT * FROM daily_tasks WHERE date = :date ORDER BY priority ASC, id DESC")
    fun dailyByDate(date: String): Flow<List<DailyTaskEntity>>

    @Query("SELECT * FROM daily_tasks WHERE date BETWEEN :start AND :end ORDER BY date ASC, priority ASC, id ASC")
    suspend fun dailyBetween(start: String, end: String): List<DailyTaskEntity>

    @Query("SELECT * FROM daily_tasks ORDER BY date DESC, id DESC")
    suspend fun allDaily(): List<DailyTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDaily(item: DailyTaskEntity): Long

    @Delete
    suspend fun deleteDaily(item: DailyTaskEntity)

    @Query("DELETE FROM daily_tasks")
    suspend fun clearDaily()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyAll(items: List<DailyTaskEntity>)

    @Query("SELECT * FROM study_entries WHERE kind = :kind ORDER BY readDate DESC, id DESC")
    fun studyByKind(kind: String): Flow<List<StudyEntryEntity>>

    @Query("SELECT * FROM study_entries WHERE readDate BETWEEN :start AND :end ORDER BY readDate ASC, id ASC")
    suspend fun studyBetween(start: String, end: String): List<StudyEntryEntity>

    @Query("SELECT * FROM study_entries ORDER BY readDate DESC, id DESC")
    suspend fun allStudy(): List<StudyEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveStudy(item: StudyEntryEntity): Long

    @Delete
    suspend fun deleteStudy(item: StudyEntryEntity)

    @Query("DELETE FROM study_entries")
    suspend fun clearStudy()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudyAll(items: List<StudyEntryEntity>)

    @Query("SELECT * FROM exercise_entries WHERE type = :type ORDER BY exerciseDate DESC, id DESC")
    fun exerciseByType(type: String): Flow<List<ExerciseEntryEntity>>

    @Query("SELECT * FROM exercise_entries WHERE exerciseDate BETWEEN :start AND :end ORDER BY exerciseDate ASC, type ASC, id ASC")
    suspend fun exerciseBetween(start: String, end: String): List<ExerciseEntryEntity>

    @Query("SELECT * FROM exercise_entries ORDER BY exerciseDate DESC, id DESC")
    suspend fun allExercise(): List<ExerciseEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveExercise(item: ExerciseEntryEntity): Long

    @Delete
    suspend fun deleteExercise(item: ExerciseEntryEntity)

    @Query("DELETE FROM exercise_entries")
    suspend fun clearExercise()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExerciseAll(items: List<ExerciseEntryEntity>)
}
