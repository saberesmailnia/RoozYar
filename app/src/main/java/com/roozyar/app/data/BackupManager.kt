package com.roozyar.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {
    suspend fun export(context: Context, uri: Uri, database: RoozYarDatabase) {
        val dao = database.dao()
        val root = JSONObject()
            .put("application", "RoozYar")
            .put("schemaVersion", 1)
            .put("createdAt", System.currentTimeMillis())

        val daily = JSONArray()
        dao.allDaily().forEach { item ->
            daily.put(JSONObject()
                .put("id", item.id)
                .put("title", item.title)
                .put("bulletNotes", item.bulletNotes)
                .put("summary", item.summary)
                .put("date", item.date)
                .put("category", item.category)
                .put("status", item.status)
                .put("priority", item.priority).put("alarmAt", item.alarmAt))
        }
        val study = JSONArray()
        dao.allStudy().forEach { item ->
            study.put(JSONObject()
                .put("id", item.id)
                .put("kind", item.kind)
                .put("topic", item.topic)
                .put("readDate", item.readDate)
                .put("keyPoints", item.keyPoints)
                .put("headings", item.headings)
                .put("summary", item.summary).put("alarmAt", item.alarmAt))
        }
        val exercise = JSONArray()
        dao.allExercise().forEach { item ->
            exercise.put(JSONObject()
                .put("id", item.id)
                .put("type", item.type)
                .put("exerciseDate", item.exerciseDate)
                .put("durationMinutes", item.durationMinutes)
                .put("count", item.count)
                .put("note", item.note).put("alarmAt", item.alarmAt))
        }
        root.put("dailyTasks", daily)
            .put("studyEntries", study)
            .put("exerciseEntries", exercise)

        val output = context.contentResolver.openOutputStream(uri)
            ?: error("امکان ساخت فایل پشتیبان وجود ندارد.")
        output.bufferedWriter(Charsets.UTF_8).use { it.write(root.toString(2)) }
    }

    suspend fun restore(context: Context, uri: Uri, database: RoozYarDatabase) {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("فایل پشتیبان قابل خواندن نیست.")
        val root = input.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }

        require(root.optString("application") == "RoozYar") {
            "این فایل، نسخه پشتیبان روزیار نیست."
        }
        require(root.optInt("schemaVersion", 0) == 1) {
            "نسخه فایل پشتیبان با این برنامه سازگار نیست."
        }

        val daily = mutableListOf<DailyTaskEntity>()
        val dailyArray = root.optJSONArray("dailyTasks") ?: JSONArray()
        for (i in 0 until dailyArray.length()) {
            val item = dailyArray.optJSONObject(i) ?: continue
            daily += DailyTaskEntity(
                id = item.optLong("id"),
                title = item.optString("title"),
                bulletNotes = item.optString("bulletNotes"),
                summary = item.optString("summary"),
                date = item.optString("date"),
                category = item.optString("category", "PERSONAL"),
                status = item.optString("status", "PLANNED"),
                priority = item.optInt("priority", 2),
                alarmAt = item.optLong("alarmAt")
            )
        }

        val study = mutableListOf<StudyEntryEntity>()
        val studyArray = root.optJSONArray("studyEntries") ?: JSONArray()
        for (i in 0 until studyArray.length()) {
            val item = studyArray.optJSONObject(i) ?: continue
            study += StudyEntryEntity(
                id = item.optLong("id"),
                kind = item.optString("kind"),
                topic = item.optString("topic"),
                readDate = item.optString("readDate"),
                keyPoints = item.optString("keyPoints"),
                headings = item.optString("headings"),
                summary = item.optString("summary"),
                alarmAt = item.optLong("alarmAt")
            )
        }

        val exercise = mutableListOf<ExerciseEntryEntity>()
        val exerciseArray = root.optJSONArray("exerciseEntries") ?: JSONArray()
        for (i in 0 until exerciseArray.length()) {
            val item = exerciseArray.optJSONObject(i) ?: continue
            exercise += ExerciseEntryEntity(
                id = item.optLong("id"),
                type = item.optString("type"),
                exerciseDate = item.optString("exerciseDate"),
                durationMinutes = item.optInt("durationMinutes"),
                count = item.optInt("count"),
                note = item.optString("note"),
                alarmAt = item.optLong("alarmAt")
            )
        }

        database.withTransaction {
            val dao = database.dao()
            dao.clearDaily()
            dao.clearStudy()
            dao.clearExercise()
            if (daily.isNotEmpty()) dao.insertDailyAll(daily)
            if (study.isNotEmpty()) dao.insertStudyAll(study)
            if (exercise.isNotEmpty()) dao.insertExerciseAll(exercise)
        }
    }
}
