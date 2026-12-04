package com.roozyar.app.report

import android.content.Context
import com.roozyar.app.Jalali
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.roozyar.app.data.RoozYarDatabase
import com.roozyar.app.data.DailyTaskEntity
import com.roozyar.app.data.StudyEntryEntity
import com.roozyar.app.data.ExerciseEntryEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil
import kotlin.math.max

data class ReportRequest(
    val module: String,
    val period: String,
    val anchor: String
) {
    val title: String
        get() = "گزارش ${moduleLabel(module)} - ${periodLabel(period)}"
}

fun moduleLabel(value: String): String = when (value) {
    "DAILY" -> "فعالیت‌های روزانه"
    "STUDY" -> "فعالیت‌های مطالعاتی"
    "EXERCISE" -> "فعالیت‌های ورزشی"
    else -> "فعالیت‌ها"
}

fun periodLabel(value: String): String = when (value) {
    "DAY" -> "روزانه"
    "WEEK" -> "هفتگی"
    "MONTH" -> "ماهانه"
    else -> "گزارش"
}

object ReportBuilder {
    suspend fun lines(database: RoozYarDatabase, request: ReportRequest): List<String> {
        val anchor = runCatching { LocalDate.parse(request.anchor) }.getOrElse { LocalDate.now() }
        val (start, end) = when (request.period) {
            "WEEK" -> {
                val first = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))
                first to first.plusDays(6)
            }
            "MONTH" -> Jalali.monthRange(anchor)
            else -> anchor to anchor
        }
        val output = mutableListOf(
            request.title,
            "بازه گزارش: ${Jalali.display(start)} تا ${Jalali.display(end)}",
            "تاریخ تهیه: ${Jalali.today()}",
            " "
        )
        val dao = database.dao()
        when (request.module) {
            "DAILY" -> {
                val rows = dao.dailyBetween(start.toString(), end.toString())
                output += "تعداد اقدامات ثبت‌شده: ${rows.size}"
                output += "موضوع | تاریخ | دسته | وضعیت | اولویت"
                if (rows.isEmpty()) output += "در این بازه اقدامی ثبت نشده است."
                rows.forEachIndexed { index, item ->
                    output += dailyLines(index + 1, item)
                }
            }
            "STUDY" -> {
                val rows = dao.studyBetween(start.toString(), end.toString())
                output += "تعداد منابع مطالعاتی ثبت‌شده: ${rows.size}"
                output += "موضوع | نوع منبع | تاریخ قرائت | نکات مهم | سرفصل‌ها | خلاصه"
                if (rows.isEmpty()) output += "در این بازه منبعی ثبت نشده است."
                rows.forEachIndexed { index, item ->
                    output += studyLines(index + 1, item)
                }
            }
            "EXERCISE" -> {
                val rows = dao.exerciseBetween(start.toString(), end.toString())
                output += "تعداد نوبت‌های ورزشی ثبت‌شده: ${rows.size}"
                output += "فعالیت | تاریخ | زمان (دقیقه) | تعداد"
                if (rows.isEmpty()) output += "در این بازه فعالیت ورزشی ثبت نشده است."
                rows.forEachIndexed { index, item ->
                    output += exerciseLines(index + 1, item)
                }
            }
        }
        return output
    }

    private fun dailyLines(number: Int, item: DailyTaskEntity) = listOf(
        "$number. موضوع: ${item.title}",
        "تاریخ: ${Jalali.display(item.date)} | دسته: ${categoryLabel(item.category)} | وضعیت: ${statusLabel(item.status)}",
        "اولویت: ${priorityLabel(item.priority)}",
        "توضیحات تیتروار: ${item.bulletNotes.ifBlank { "—" }}",
        "بیان خلاصه: ${item.summary.ifBlank { "—" }}",
        " "
    )

    private fun studyLines(number: Int, item: StudyEntryEntity) = listOf(
        "$number. نوع منبع: ${studyKindLabel(item.kind)}",
        "موضوع: ${item.topic}",
        "تاریخ قرائت: ${Jalali.display(item.readDate)}",
        "نکات مهم: ${item.keyPoints.ifBlank { "—" }}",
        "سرفصل‌ها: ${item.headings.ifBlank { "—" }}",
        "خلاصه: ${item.summary.ifBlank { "—" }}",
        " "
    )

    private fun exerciseLines(number: Int, item: ExerciseEntryEntity) = listOf(
        "$number. فعالیت: ${exerciseLabel(item.type)}",
        "تاریخ: ${Jalali.display(item.exerciseDate)}",
        "زمان: ${item.durationMinutes} دقیقه | تعداد: ${item.count}",
        "یادداشت: ${item.note.ifBlank { "—" }}",
        " "
    )
}

object PdfReport {
    fun write(context: Context, uri: Uri, title: String, lines: List<String>) {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 38
        val contentWidth = pageWidth - margin * 2
        val contentHeight = pageHeight - margin * 2

        val text = (listOf(title, " ") + lines.drop(1)).joinToString("\n")
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(35, 45, 40)
            textSize = 12.5f
        }
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setIncludePad(true)
            .setLineSpacing(4f, 1.08f)
            .build()

        val pageCount = max(1, ceil(layout.height.toDouble() / contentHeight).toInt())
        for (pageIndex in 0 until pageCount) {
            val page = document.startPage(
                PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            )
            val canvas = page.canvas
            canvas.drawColor(android.graphics.Color.WHITE)
            canvas.save()
            canvas.translate(margin.toFloat(), (margin - pageIndex * contentHeight).toFloat())
            layout.draw(canvas)
            canvas.restore()
            document.finishPage(page)
        }

        val output = context.contentResolver.openOutputStream(uri)
            ?: error("امکان ذخیره فایل PDF وجود ندارد.")
        output.use { document.writeTo(it) }
        document.close()
    }
}

fun categoryLabel(value: String) = if (value == "WORK") "کاری" else "شخصی"
fun statusLabel(value: String) = when (value) {
    "DONE" -> "انجام‌شده"
    "MISSED" -> "انجام‌نشده"
    else -> "قابل انجام"
}
fun priorityLabel(value: Int) = when (value) {
    1 -> "زیاد"
    2 -> "متوسط"
    else -> "کم"
}
fun studyKindLabel(value: String) = when (value) {
    "BOOK" -> "کتاب"
    "ARTICLE" -> "مقاله"
    "NOTES" -> "جزوه"
    "AUDIO" -> "صوت"
    else -> "منبع مطالعاتی"
}
fun exerciseLabel(value: String) = when (value) {
    "WALKING" -> "پیاده‌روی"
    "RUNNING" -> "دو"
    "HANDSTAND_PUSHUP" -> "شنای روی دست"
    "SIT_UP" -> "درازونشست"
    "PULL_UP" -> "بارفیکس"
    "PLANK" -> "پلانک"
    else -> "ورزش"
}
