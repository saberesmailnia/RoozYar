package com.roozyar.app

import android.icu.util.Calendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import java.time.LocalDate
import java.util.Locale

object Jalali {
    private const val DAY_MS = 86400000L
    private fun calendar() = Calendar.getInstance(TimeZone.getTimeZone("UTC"), ULocale("fa_IR@calendar=persian"))
    private fun at(date: LocalDate) = calendar().apply { timeInMillis = date.toEpochDay() * DAY_MS }
    fun display(date: LocalDate): String {
        val c = at(date)
        return String.format(Locale.US, "%04d/%02d/%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }
    fun display(iso: String): String = runCatching { display(LocalDate.parse(iso)) }.getOrDefault(iso)
    fun today() = display(LocalDate.now())
    fun parse(input: String): LocalDate? = runCatching {
        val normalized = input.trim().map { ch ->
            when (ch) {
                in '۰'..'۹' -> '0' + (ch - '۰')
                in '٠'..'٩' -> '0' + (ch - '٠')
                else -> ch
            }
        }.joinToString("")
        val p = normalized.split('/', '-')
        require(p.size == 3)
        val y = p[0].toInt()
        val m = p[1].toInt()
        val d = p[2].toInt()
        require(y in 1..2999 && m in 1..12 && d in 1..31)
        val c = calendar().apply {
            isLenient = false
            clear()
            set(y, m - 1, d, 0, 0, 0)
        }
        val date = LocalDate.ofEpochDay(Math.floorDiv(c.timeInMillis, DAY_MS))
        require(display(date) == String.format(Locale.US, "%04d/%02d/%02d", y, m, d))
        date
    }.getOrNull()
    fun monthRange(date: LocalDate): Pair<LocalDate, LocalDate> {
        val c = at(date)
        val first = date.minusDays((c.get(Calendar.DAY_OF_MONTH) - 1).toLong())
        return first to first.plusDays((c.getActualMaximum(Calendar.DAY_OF_MONTH) - 1).toLong())
    }
}
