package cn.edu.szai.schedule.model

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

/** Weeks outside the semester are valid calendar results, but never valid course filters. */
data class TeachingWeek(val number: Int, val totalWeeks: Int) {
    val inTerm: Boolean get() = number in 1..totalWeeks
    val page: Int get() = number.coerceIn(1, totalWeeks.coerceAtLeast(1))
    val label: String get() = when {
        number < 1 -> "尚未开学"
        number > totalWeeks -> "学期已结束"
        else -> "第${number}周"
    }
}

object ScheduleDateUtils {
    private val datePattern = Regex("""([0-9]{4})-([0-9]{1,2})-([0-9]{1,2})""")

    fun formatDate(cal: Calendar): String = String.format(
        Locale.US, "%04d-%02d-%02d",
        cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
    )

    fun parseDate(dateStr: String): Calendar? {
        val (year, month, day) = datePattern.matchEntire(dateStr.trim())?.destructured ?: return null
        return try {
            GregorianCalendar().apply {
                clear()
                isLenient = false
                set(year.toInt(), month.toInt() - 1, day.toInt())
                timeInMillis // Force validation before returning the Calendar.
                isLenient = true
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun todayDayOfWeek(date: Calendar = Calendar.getInstance()): Int =
        (date.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1

    fun toMonday(cal: Calendar): Calendar = (cal.clone() as Calendar).apply {
        add(Calendar.DAY_OF_MONTH, 1 - todayDayOfWeek(cal))
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    fun firstMonday(date: String): String? = parseDate(date)?.let { formatDate(toMonday(it)) }

    /** Only a fallback for schedules without academic metadata. */
    fun defaultTermStartMonday(now: Calendar = Calendar.getInstance()): String {
        val year = now.get(Calendar.YEAR)
        val autumn = toMonday(GregorianCalendar(year, Calendar.SEPTEMBER, 1))
        val spring = toMonday(GregorianCalendar(year, Calendar.MARCH, 1))
        return formatDate(when {
            localDay(now) >= localDay(autumn) -> autumn
            now.get(Calendar.MONTH) == Calendar.JANUARY ->
                toMonday(GregorianCalendar(year - 1, Calendar.SEPTEMBER, 1))
            else -> spring
        })
    }

    // Compare local calendar dates, including weeks that contain a daylight saving change.
    private fun localDay(cal: Calendar): Long =
        Math.floorDiv(cal.timeInMillis + cal.get(Calendar.ZONE_OFFSET) + cal.get(Calendar.DST_OFFSET), 86_400_000L)

    fun teachingWeek(startMonday: Calendar, totalWeeks: Int, date: Calendar): TeachingWeek {
        val diffDays = (localDay(date) - localDay(startMonday)).toInt()
        return TeachingWeek(Math.floorDiv(diffDays, 7) + 1, totalWeeks)
    }

    fun teachingWeek(startDate: String, totalWeeks: Int, date: Calendar = Calendar.getInstance()): TeachingWeek {
        val start = parseDate(startDate)?.let(::toMonday) ?: return TeachingWeek(0, totalWeeks)
        return teachingWeek(start, totalWeeks, date)
    }

    fun startForCurrentWeek(week: Int, today: Calendar = Calendar.getInstance()): String =
        formatDate(toMonday(today).apply { add(Calendar.DAY_OF_MONTH, (1 - week) * 7) })

    fun dateForWeekAndDay(semesterStartDate: String, week: Int, dayOfWeek: Int): Calendar {
        val start = toMonday(parseDate(semesterStartDate) ?: Calendar.getInstance())
        start.add(Calendar.DAY_OF_MONTH, (week - 1) * 7 + (dayOfWeek - 1))
        return start
    }

    fun isSameDay(a: Calendar, b: Calendar): Boolean = localDay(a) == localDay(b)

    fun dayOfWeekShortLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> "周一"
    }

    fun dayOfWeekFullLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "星期一"
        2 -> "星期二"
        3 -> "星期三"
        4 -> "星期四"
        5 -> "星期五"
        6 -> "星期六"
        7 -> "星期日"
        else -> "星期一"
    }

    fun currentMinutesOfDay(date: Calendar = Calendar.getInstance()): Int =
        date.get(Calendar.HOUR_OF_DAY) * 60 + date.get(Calendar.MINUTE)

    fun daysUntil(targetDateStr: String): Int {
        val target = parseDate(targetDateStr) ?: return 0
        return (localDay(target) - localDay(Calendar.getInstance())).toInt()
    }
}

fun ScheduleTable.weekOn(date: Calendar = Calendar.getInstance()): TeachingWeek =
    ScheduleDateUtils.teachingWeek(semesterStartDate, totalWeeks, date)

fun ScheduleTable.coursesOn(week: TeachingWeek, dayOfWeek: Int): List<Course> =
    if (!week.inTerm) emptyList() else courses
        .filter { it.dayOfWeek == dayOfWeek && it.isInWeek(week.number) }
        .sortedBy { it.startSection }
