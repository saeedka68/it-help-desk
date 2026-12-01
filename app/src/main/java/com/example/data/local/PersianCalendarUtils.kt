package com.example.data.local

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor

data class JalaliDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
)

data class JalaliDateTime(
    val date: JalaliDate,
    val hour: Int,  // 0..23
    val minute: Int // 0..59
)

data class TodayDateBadgeInfo(
    val weekdayFa: String,
    val jalaliDateFa: String,
    val gregorianDateIso: String,
    val dayKey: Long
) {
    val combinedSummaryFa: String
        get() = "$weekdayFa • $jalaliDateFa | $gregorianDateIso"
}

object PersianCalendarUtils {

    val monthNamesFa = listOf(
        "فروردین", "اردیبهشت", "خرداد",
        "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر",
        "دی", "بهمن", "اسفند"
    )

    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun toPersianDigits(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            if (ch in '0'..'9') append(persianDigits[ch - '0']) else append(ch)
        }
    }

    fun toAsciiDigits(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> append(ch)
            }
        }
    }

    fun weekdayNameFa(calendarDayOfWeek: Int): String = when (calendarDayOfWeek) {
        Calendar.SATURDAY -> "شنبه"
        Calendar.SUNDAY -> "یکشنبه"
        Calendar.MONDAY -> "دوشنبه"
        Calendar.TUESDAY -> "سه‌شنبه"
        Calendar.WEDNESDAY -> "چهارشنبه"
        Calendar.THURSDAY -> "پنج‌شنبه"
        Calendar.FRIDAY -> "جمعه"
        else -> ""
    }

    fun weekdayNameFaForGregorian(gy: Int, gm: Int, gd: Int): String {
        val epochDay = gregorianToEpochDay(gy, gm, gd)
        // 1970-01-01 (epochDay = 0) was Thursday (Calendar.THURSDAY)
        val mod = ((epochDay % 7) + 7) % 7
        val dayOfWeek = when (mod.toInt()) {
            0 -> Calendar.THURSDAY
            1 -> Calendar.FRIDAY
            2 -> Calendar.SATURDAY
            3 -> Calendar.SUNDAY
            4 -> Calendar.MONDAY
            5 -> Calendar.TUESDAY
            else -> Calendar.WEDNESDAY
        }
        return weekdayNameFa(dayOfWeek)
    }

    fun weekdayNameFaForJalali(date: JalaliDate): String {
        val clamped = clampJalaliDate(date.year, date.month, date.day)
        val (gy, gm, gd) = jalaliToGregorian(clamped.year, clamped.month, clamped.day)
        return weekdayNameFaForGregorian(gy, gm, gd)
    }

    fun getTodayDateBadgeInfo(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): TodayDateBadgeInfo {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val gy = cal.get(Calendar.YEAR)
        val gm = cal.get(Calendar.MONTH) + 1
        val gd = cal.get(Calendar.DAY_OF_MONTH)
        val jalali = gregorianToJalali(gy, gm, gd)
        val weekdayFa = weekdayNameFa(cal.get(Calendar.DAY_OF_WEEK))
        val jalaliDateFa = toPersianDigits(formatJalaliNumeric(jalali))
        val gregorianIso = String.format(Locale.US, "%04d-%02d-%02d", gy, gm, gd)
        return TodayDateBadgeInfo(
            weekdayFa = weekdayFa,
            jalaliDateFa = jalaliDateFa,
            gregorianDateIso = gregorianIso,
            dayKey = gregorianToEpochDay(gy, gm, gd)
        )
    }

    fun daysBetweenJalali(start: JalaliDate, end: JalaliDate): Long {
        val s = clampJalaliDate(start.year, start.month, start.day)
        val e = clampJalaliDate(end.year, end.month, end.day)
        return jalaliToEpochDay(e.year, e.month, e.day) - jalaliToEpochDay(s.year, s.month, s.day)
    }

    fun isValidGregorianDate(gy: Int, gm: Int, gd: Int): Boolean {
        if (gy !in 1900..2200 || gm !in 1..12) return false
        val isLeap = (gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)
        val maxDay = when (gm) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeap) 29 else 28
            else -> return false
        }
        return gd in 1..maxDay
    }

    fun daysBetweenGregorian(
        startYear: Int,
        startMonth: Int,
        startDay: Int,
        endYear: Int,
        endMonth: Int,
        endDay: Int
    ): Long {
        return gregorianToEpochDay(endYear, endMonth, endDay) -
            gregorianToEpochDay(startYear, startMonth, startDay)
    }

    private val gregorianDaysBeforeMonth = intArrayOf(
        0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334
    )

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + floorDiv(gy2 + 3, 4) -
            floorDiv(gy2 + 99, 100) + floorDiv(gy2 + 399, 400) +
            gd + gregorianDaysBeforeMonth[(gm - 1).coerceIn(0, 11)]

        var jy = -1595 + 33 * floorDiv(days, 12053)
        days = floorMod(days, 12053)
        jy += 4 * floorDiv(days, 1461)
        days = floorMod(days, 1461)
        if (days > 365) {
            jy += floorDiv(days - 1, 365)
            days = floorMod(days - 1, 365)
        }
        val jm = if (days < 186) 1 + floorDiv(days, 31) else 7 + floorDiv(days - 186, 30)
        val jd = 1 + if (days < 186) floorMod(days, 31) else floorMod(days - 186, 30)
        return JalaliDate(year = jy, month = jm, day = jd)
    }

    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): Triple<Int, Int, Int> {
        val jy1 = jy + 1595
        var days = -355668 + (365 * jy1) + (floorDiv(jy1, 33) * 8) +
            floorDiv(floorMod(jy1, 33) + 3, 4) + jd +
            if (jm < 7) (jm - 1) * 31 else ((jm - 7) * 30) + 186

        var gy = 400 * floorDiv(days, 146097)
        days = floorMod(days, 146097)
        if (days > 36524) {
            days--
            gy += 100 * floorDiv(days, 36524)
            days = floorMod(days, 36524)
            if (days >= 365) days++
        }
        gy += 4 * floorDiv(days, 1461)
        days = floorMod(days, 1461)
        if (days > 365) {
            gy += floorDiv(days - 1, 365)
            days = floorMod(days - 1, 365)
        }
        var gd = days + 1
        val isLeapG = (gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)
        val salA = intArrayOf(0, 31, if (isLeapG) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        var gm = 1
        while (gm <= 12 && gd > salA[gm]) {
            gd -= salA[gm]
            gm++
        }
        return Triple(gy, gm, gd)
    }

    fun isJalaliLeapYear(jy: Int): Boolean {
        val nextYearStart = jalaliToEpochDay(jy + 1, 1, 1)
        val thisYearStart = jalaliToEpochDay(jy, 1, 1)
        return (nextYearStart - thisYearStart) == 366L
    }

    fun daysInJalaliMonth(jy: Int, jm: Int): Int = when {
        jm in 1..6 -> 31
        jm in 7..11 -> 30
        jm == 12 -> if (isJalaliLeapYear(jy)) 30 else 29
        else -> 30
    }

    fun clampJalaliDate(jy: Int, jm: Int, jd: Int): JalaliDate {
        val safeYear = jy.coerceIn(1300, 1599)
        val safeMonth = jm.coerceIn(1, 12)
        val maxDay = daysInJalaliMonth(safeYear, safeMonth)
        return JalaliDate(safeYear, safeMonth, jd.coerceIn(1, maxDay))
    }

    fun addJalaliYears(date: JalaliDate, years: Int): JalaliDate {
        return clampJalaliDate(date.year + years, date.month, date.day)
    }

    fun addJalaliMonths(date: JalaliDate, months: Int): JalaliDate {
        val totalMonths = (date.year * 12) + (date.month - 1) + months
        val targetYear = floorDiv(totalMonths, 12)
        val targetMonth = floorMod(totalMonths, 12) + 1
        return clampJalaliDate(targetYear, targetMonth, date.day)
    }

    fun epochMillisToJalali(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): JalaliDate {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
        return gregorianToJalali(
            gy = cal.get(Calendar.YEAR),
            gm = cal.get(Calendar.MONTH) + 1,
            gd = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun jalaliToStartOfDayMillis(
        date: JalaliDate,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val clamped = clampJalaliDate(date.year, date.month, date.day)
        val (gy, gm, gd) = jalaliToGregorian(clamped.year, clamped.month, clamped.day)
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, gy)
            set(Calendar.MONTH, gm - 1)
            set(Calendar.DAY_OF_MONTH, gd)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun todayStartOfDayMillis(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun addOneJalaliYearToMillis(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val currentJalali = epochMillisToJalali(epochMillis, timeZone)
        val renewed = addJalaliYears(currentJalali, 1)
        return jalaliToStartOfDayMillis(renewed, timeZone)
    }

    fun addDaysToMillis(
        epochMillis: Long,
        days: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, days)
        }
        return cal.timeInMillis
    }

    fun daysUntil(
        targetMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val targetJalali = epochMillisToJalali(targetMillis, timeZone)
        val todayJalali = epochMillisToJalali(nowMillis, timeZone)
        val targetDay = jalaliToEpochDay(targetJalali.year, targetJalali.month, targetJalali.day)
        val todayDay = jalaliToEpochDay(todayJalali.year, todayJalali.month, todayJalali.day)
        return (targetDay - todayDay).toInt()
    }

    fun currentEpochDay(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val today = epochMillisToJalali(nowMillis, timeZone)
        return jalaliToEpochDay(today.year, today.month, today.day)
    }

    fun formatJalaliNumeric(date: JalaliDate): String {
        return "%04d/%02d/%02d".format(date.year, date.month, date.day)
    }

    fun formatJalaliNumeric(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String = formatJalaliNumeric(epochMillisToJalali(epochMillis, timeZone))

    fun formatJalaliReadable(date: JalaliDate): String {
        val monthName = monthNamesFa.getOrElse(date.month - 1) { "" }
        return "${date.day} $monthName ${date.year}"
    }

    fun formatJalaliReadable(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String = formatJalaliReadable(epochMillisToJalali(epochMillis, timeZone))

    fun formatRemainingDaysFa(remainingDays: Int): String = when {
        remainingDays < 0 -> "منقضی‌شده (${-remainingDays} روز پیش)"
        remainingDays == 0 -> "امروز تاریخ اتمام"
        remainingDays == 1 -> "۱ روز مانده (فردا)"
        else -> "$remainingDays روز مانده"
    }

    fun epochMillisToJalaliDateTime(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): JalaliDateTime {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
        val date = gregorianToJalali(
            gy = cal.get(Calendar.YEAR),
            gm = cal.get(Calendar.MONTH) + 1,
            gd = cal.get(Calendar.DAY_OF_MONTH)
        )
        return JalaliDateTime(
            date = date,
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE)
        )
    }

    fun jalaliDateTimeToEpochMillis(
        date: JalaliDate,
        hour: Int,
        minute: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val clamped = clampJalaliDate(date.year, date.month, date.day)
        val (gy, gm, gd) = jalaliToGregorian(clamped.year, clamped.month, clamped.day)
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, gy)
            set(Calendar.MONTH, gm - 1)
            set(Calendar.DAY_OF_MONTH, gd)
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun formatJalaliDateTimeNumeric(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val dt = epochMillisToJalaliDateTime(epochMillis, timeZone)
        return "${formatJalaliNumeric(dt.date)} • %02d:%02d".format(dt.hour, dt.minute)
    }

    fun formatJalaliDateTimeReadable(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val dt = epochMillisToJalaliDateTime(epochMillis, timeZone)
        return "${formatJalaliReadable(dt.date)} • %02d:%02d".format(dt.hour, dt.minute)
    }

    fun computeNextReminderOccurrence(
        currentTriggerMillis: Long,
        repeatInterval: String,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val normalized = NoteRepeatInterval.normalize(repeatInterval)
        if (normalized == NoteRepeatInterval.NONE) return null

        val dt = epochMillisToJalaliDateTime(currentTriggerMillis, timeZone)
        var step = 1
        while (step <= 36500) {
            val candidateMillis = when (normalized) {
                NoteRepeatInterval.DAILY -> {
                    val cal = Calendar.getInstance(timeZone).apply {
                        timeInMillis = currentTriggerMillis
                        add(Calendar.DAY_OF_YEAR, step)
                        set(Calendar.HOUR_OF_DAY, dt.hour)
                        set(Calendar.MINUTE, dt.minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    cal.timeInMillis
                }
                NoteRepeatInterval.WEEKLY -> {
                    val cal = Calendar.getInstance(timeZone).apply {
                        timeInMillis = currentTriggerMillis
                        add(Calendar.DAY_OF_YEAR, step * 7)
                        set(Calendar.HOUR_OF_DAY, dt.hour)
                        set(Calendar.MINUTE, dt.minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    cal.timeInMillis
                }
                NoteRepeatInterval.MONTHLY -> {
                    val targetDate = addJalaliMonths(dt.date, step)
                    jalaliDateTimeToEpochMillis(targetDate, dt.hour, dt.minute, timeZone)
                }
                else -> return null
            }
            if (candidateMillis > nowMillis && candidateMillis > currentTriggerMillis) {
                return candidateMillis
            }
            step++
        }
        return null
    }

    private fun jalaliToEpochDay(jy: Int, jm: Int, jd: Int): Long {
        val (gy, gm, gd) = jalaliToGregorian(jy, jm, jd)
        return gregorianToEpochDay(gy, gm, gd)
    }

    // Howard Hinnant civil-from-epoch-day formula (UTC-day independent of DST).
    private fun gregorianToEpochDay(gy: Int, gm: Int, gd: Int): Long {
        val y = gy - if (gm <= 2) 1 else 0
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (gm + if (gm > 2) -3 else 9) + 2) / 5 + gd - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468L
    }

    private fun floorDiv(a: Int, b: Int): Int = floor(a.toDouble() / b.toDouble()).toInt()
    private fun floorMod(a: Int, b: Int): Int = a - floorDiv(a, b) * b
}
