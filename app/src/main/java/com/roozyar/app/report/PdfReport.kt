package com.roozyar.app.report

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.roozyar.app.Jalali
import com.roozyar.app.data.RoozYarDatabase
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class ReportRequest(val module: String, val period: String, val anchor: String, val status: String = "ALL", val category: String = "ALL", val kind: String = "ALL") {
    val title get() = listOf("گزارش "+moduleLabel(module), periodLabel(period),
        if (status != "ALL") statusLabel(status) else "",
        if (category != "ALL") categoryLabel(category) else "",
        if (kind != "ALL") if (module == "STUDY") studyKindLabel(kind) else exerciseLabel(kind) else "").filter { it.isNotBlank() }.joinToString(" - ")
}
fun moduleLabel(value: String) = when(value) { "DAILY" -> "فعالیت‌های روزانه"; "STUDY" -> "فعالیت‌های مطالعاتی"; "EXERCISE" -> "فعالیت‌های ورزشی"; else -> "تمام فعالیت‌ها" }
fun periodLabel(value: String) = when(value) { "WEEK" -> "هفتگی"; "MONTH" -> "ماهانه"; else -> "روزانه" }

data class TableSection(val title: String, val headers: List<String>, val weights: List<Int>, val rows: List<List<String>>)
data class ReportData(val range: String, val sections: List<TableSection>)
object ReportBuilder {
    suspend fun lines(database: RoozYarDatabase, request: ReportRequest): ReportData {
        val anchor = LocalDate.parse(request.anchor)
        val (start,end) = when(request.period) {
            "WEEK" -> anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY)).let { it to it.plusDays(6) }
            "MONTH" -> Jalali.monthRange(anchor)
            else -> anchor to anchor
        }
        val dao = database.dao()
        val sections = mutableListOf<TableSection>()
        if (request.module in listOf("ALL","DAILY")) {
            val rows = dao.dailyBetween(start.toString(),end.toString()).filter { (request.status == "ALL" || it.status == request.status) && (request.category == "ALL" || it.category == request.category) }
            sections += TableSection("فعالیت روزانه",listOf("تاریخ","موضوع","دسته","وضعیت","اولویت","توضیحات تیتروار","خلاصه"),listOf(10,18,8,11,8,22,23),rows.map { listOf(Jalali.display(it.date),it.title,categoryLabel(it.category),statusLabel(it.status),priorityLabel(it.priority),it.bulletNotes,it.summary) })
        }
        if (request.module in listOf("ALL","STUDY")) {
            val rows = dao.studyBetween(start.toString(),end.toString()).filter { request.kind == "ALL" || it.kind == request.kind }
            sections += TableSection("فعالیت مطالعاتی",listOf("تاریخ","نوع منبع","موضوع","نکات مهم","سرفصل‌ها","خلاصه"),listOf(10,10,18,21,20,21),rows.map { listOf(Jalali.display(it.readDate),studyKindLabel(it.kind),it.topic,it.keyPoints,it.headings,it.summary) })
        }
        if (request.module in listOf("ALL","EXERCISE")) {
            val rows = dao.exerciseBetween(start.toString(),end.toString()).filter { request.kind == "ALL" || it.type == request.kind }
            sections += TableSection("فعالیت ورزشی",listOf("تاریخ","ورزش","دقیقه","تعداد","یادداشت"),listOf(17,22,12,12,37),rows.map { listOf(Jalali.display(it.exerciseDate),exerciseLabel(it.type),it.durationMinutes.toString(),it.count.toString(),it.note) })
        }
        return ReportData("بازه: "+Jalali.display(start)+" تا "+Jalali.display(end),sections)
    }
}
object PdfReport {
    fun write(context: Context, uri: Uri, title: String, data: ReportData) {
        val doc = PdfDocument()
        val w = 842; val h = 595; val margin = 30; val usable = w - margin*2
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Color.BLACK }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(160,175,165); style = Paint.Style.STROKE; strokeWidth = 0.6f }
        val fill = Paint().apply { color = Color.rgb(225,240,230) }
        fun layout(s:String,width:Int) = StaticLayout.Builder.obtain(s,0,s.length,paint,width.coerceAtLeast(1)).setTextDirection(TextDirectionHeuristics.RTL).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
        var number=0
        var page: PdfDocument.Page? = null
        var y=0f
        fun text(s:String,x:Float,top:Float,width:Int) { val c=page!!.canvas; c.save(); c.translate(x,top); layout(s,width).draw(c); c.restore() }
        fun newPage() {
            page?.let { doc.finishPage(it) }
            number++
            page=doc.startPage(PdfDocument.PageInfo.Builder(w,h,number).create())
            page!!.canvas.drawColor(Color.WHITE)
            text(title,margin.toFloat(),18f,usable)
            text(data.range+" | تاریخ تهیه: "+Jalali.today(),margin.toFloat(),37f,usable)
            text("صفحه "+number,margin.toFloat(),(h-22).toFloat(),usable)
            y=62f
        }
        try {
            for(section in data.sections) {
                val widths=section.weights.map { usable*it/section.weights.sum() }.toMutableList()
                widths[widths.lastIndex]+=usable-widths.sum()
                fun drawRow(values:List<String>,header:Boolean=false) {
                    val layouts=values.mapIndexed { i,s -> layout(s.ifBlank { "—" },widths[i]-12) }
                    val rowHeight=(layouts.maxOfOrNull { it.height } ?: 12)+12
                    // Split exceptionally long rows at line boundaries without dropping text.
                    val positions=IntArray(layouts.size)
                    do {
                        if(y+26>h-35) { newPage(); text(section.title,margin.toFloat(),y,usable); y+=20; if(!header) drawHeader(section.headers,widths, y, page!!.canvas, paint, border, fill, margin, usable).also { y+=it } }
                        val avail=(h-35-y).toInt()-12
                        val counts=layouts.mapIndexed { i,l ->
                            var end=positions[i]
                            val start=if(end<l.lineCount) l.getLineTop(end) else l.height
                            while(end<l.lineCount && l.getLineBottom(end)-start<=avail) end++
                            end
                        }
                        val chunk=layouts.mapIndexed { i,l -> if(counts[i]>positions[i]) l.getLineBottom(counts[i]-1)-l.getLineTop(positions[i]) else 0 }.maxOrNull() ?: 0
                        if(chunk==0) { newPage(); continue }
                        val rh=chunk+12f
                        var right=(margin+usable).toFloat()
                        val c=page!!.canvas
                        layouts.forEachIndexed { i,l ->
                            val left=right-widths[i]
                            if(header) c.drawRect(left,y,right,y+rh,fill)
                            c.drawRect(left,y,right,y+rh,border)
                            if(counts[i]>positions[i]) { c.save(); c.clipRect(left+6,y+6,right-6,y+6+chunk); c.translate(left+6,y+6-l.getLineTop(positions[i])); l.draw(c); c.restore() }
                            positions[i]=counts[i]; right=left
                        }
                        y+=rh
                        if(layouts.indices.any { positions[it]<layouts[it].lineCount }) { newPage(); text(section.title,margin.toFloat(),y,usable); y+=20; y+=drawHeader(section.headers,widths,y,page!!.canvas,paint,border,fill,margin,usable) }
                    } while(layouts.indices.any { positions[it]<layouts[it].lineCount })
                }
                newPage()
                text(section.title+" | تعداد: "+section.rows.size,margin.toFloat(),y,usable); y+=22
                y+=drawHeader(section.headers,widths,y,page!!.canvas,paint,border,fill,margin,usable)
                if(section.rows.isEmpty()) { text("در این بازه موردی ثبت نشده است.",margin.toFloat(),y+10,usable) }
                else section.rows.forEach { drawRow(it) }
            }
            page?.let { doc.finishPage(it) }; page=null
            context.contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) } ?: error("ذخیره PDF ممکن نیست")
        } finally { doc.close() }
    }
    private fun drawHeader(headers:List<String>, widths:List<Int>, y:Float, c:android.graphics.Canvas, paint:TextPaint,border:Paint,fill:Paint,margin:Int,usable:Int):Float {
        val layouts=headers.mapIndexed { i,s -> StaticLayout.Builder.obtain(s,0,s.length,paint,widths[i]-12).setTextDirection(TextDirectionHeuristics.RTL).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build() }
        val height=(layouts.maxOf { it.height }+12).toFloat()
        var right=(margin+usable).toFloat()
        layouts.forEachIndexed { i,l -> val left=right-widths[i]; c.drawRect(left,y,right,y+height,fill); c.drawRect(left,y,right,y+height,border); c.save();c.translate(left+6,y+6);l.draw(c);c.restore();right=left }
        return height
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
