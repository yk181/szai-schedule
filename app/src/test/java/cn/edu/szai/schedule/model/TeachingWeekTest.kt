package cn.edu.szai.schedule.model

import cn.edu.szai.schedule.reminder.ClassReminderScheduler
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

class TeachingWeekTest {
    private val start = "2026-08-31"

    private fun on(date: String) = requireNotNull(ScheduleDateUtils.parseDate(date))

    @Test fun sundayStaysInWeek15AndMidnightMondayOpensWeek16() {
        val sunday = on("2026-12-13").apply { set(Calendar.HOUR_OF_DAY, 23) }
        assertEquals(7, ScheduleDateUtils.todayDayOfWeek(sunday))
        assertEquals(15, ScheduleDateUtils.teachingWeek(start, 20, sunday).number)
        assertEquals(16, ScheduleDateUtils.teachingWeek(start, 20, on("2026-12-14")).number)
        assertEquals(start, ScheduleDateUtils.startForCurrentWeek(15, sunday))
        assertEquals(start, ScheduleDateUtils.defaultTermStartMonday(on(start)))
    }

    @Test fun dateRoundTripWorksAcrossYearBoundaries() {
        for (week in 1..25) for (day in 1..7) {
            val date = ScheduleDateUtils.dateForWeekAndDay(start, week, day)
            assertEquals(week, ScheduleDateUtils.teachingWeek(start, 25, date).number)
            assertEquals(day, ScheduleDateUtils.todayDayOfWeek(date))
            assertEquals(start, ScheduleDateUtils.startForCurrentWeek(week, date))
        }
        assertNull(ScheduleDateUtils.parseDate("2026-02-29"))
        assertNull(ScheduleDateUtils.parseDate("2026-13-04"))
        assertNull(ScheduleDateUtils.parseDate("2026-12-13junk"))
        assertEquals("2026-12-07", ScheduleDateUtils.firstMonday("2026-12-13"))
    }

    @Test fun calendarDaysDoNotDependOnTheLengthOfSunday() {
        val zone = TimeZone.getTimeZone("America/New_York")
        fun monday(day: Int) = GregorianCalendar(zone).apply { clear(); set(2026, Calendar.MARCH, day) }
        assertEquals(2, ScheduleDateUtils.teachingWeek(monday(2), 20, monday(9)).number)
    }

    @Test fun outsideTermOnlyThePageIsClamped() {
        val course = Course(name = "测试", dayOfWeek = 1, startSection = 1, endSection = 2, weeks = listOf(1, 20))
        val table = ScheduleTable(name = "秋季", semesterStartDate = start, courses = listOf(course))
        val before = table.weekOn(on("2026-08-30"))
        val after = table.weekOn(on("2027-01-18"))
        assertFalse(before.inTerm)
        assertFalse(after.inTerm)
        assertEquals(1, before.page)
        assertEquals(20, after.page)
        assertTrue(table.coursesOn(before, 1).isEmpty())
        assertTrue(table.coursesOn(after, 1).isEmpty())
        assertEquals(listOf(course), table.coursesOn(table.weekOn(on(start)), 1))
    }

    @Test fun remindersSurviveLongGapsWithoutInventingAnExtraWeek() {
        val course = Course(name = "实习", dayOfWeek = 1, startSection = 1, endSection = 4, weeks = listOf(16))
        val table = ScheduleTable(name = "秋季", semesterStartDate = start, courses = listOf(course))
        val alarm = ClassReminderScheduler.findNextReminder(table, AppSettings(), on(start).timeInMillis)
        assertEquals(on("2026-12-14").apply { set(Calendar.HOUR_OF_DAY, 7); set(Calendar.MINUTE, 55) }.timeInMillis,
            alarm?.triggerAtMillis)
        assertNull(ClassReminderScheduler.findNextReminder(table.copy(totalWeeks = 15), AppSettings(), on(start).timeInMillis))
    }
}
