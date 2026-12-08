package cn.edu.szai.schedule.reminder

import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.DefaultSzaiData
import cn.edu.szai.schedule.model.ScheduleTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.Calendar

class ClassReminderSchedulerTest {

    @Test
    fun testFindNextReminderAndEarlyEightOnlyMode() {
        val table = ScheduleTable(
            name = "测试学期",
            semesterStartDate = "2026-09-07", // Monday
            totalWeeks = 20,
            courses = listOf(
                Course(
                    name = "现代园艺设施",
                    location = "西园A302",
                    dayOfWeek = 1,
                    startSection = 1, // 08:10
                    endSection = 2,
                    weeks = (1..16).toList()
                ),
                Course(
                    name = "高等应用数学",
                    location = "西园B104",
                    dayOfWeek = 1,
                    startSection = 5, // 13:30
                    endSection = 6,
                    weeks = (1..16).toList()
                ),
                Course(
                    name = "植物生理学",
                    location = "农科实验楼208",
                    dayOfWeek = 2,
                    startSection = 1, // 08:10 Tuesday
                    endSection = 2,
                    weeks = (1..16).toList()
                )
            )
        )

        // Monday 07:30 -> should pick Monday 08:10 triggered at 07:55 (15 min lead)
        val mon0730 = Calendar.getInstance().apply {
            set(2026, Calendar.SEPTEMBER, 7, 7, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val settingsAll = AppSettings(
            reminderEnabled = true,
            reminderLeadMinutes = 15,
            reminderOnlyFirstClass = false,
            periodTimes = DefaultSzaiData.defaultPeriodTimes()
        )
        val firstAlarm = ClassReminderScheduler.findNextReminder(table, settingsAll, mon0730)
        assertNotNull(firstAlarm)
        assertEquals("现代园艺设施", firstAlarm!!.course.name)
        assertEquals("08:10", firstAlarm.startTime)

        // Monday 09:00 with normal mode -> picks Monday 13:30 afternoon class
        val mon0900 = Calendar.getInstance().apply {
            set(2026, Calendar.SEPTEMBER, 7, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val afternoonAlarm = ClassReminderScheduler.findNextReminder(table, settingsAll, mon0900)
        assertNotNull(afternoonAlarm)
        assertEquals("高等应用数学", afternoonAlarm!!.course.name)

        // Monday 09:00 with only-first-class (早八模式) -> skips afternoon class and picks Tuesday 08:10!
        val settingsFirstOnly = settingsAll.copy(reminderOnlyFirstClass = true)
        val nextDayFirstAlarm = ClassReminderScheduler.findNextReminder(table, settingsFirstOnly, mon0900)
        assertNotNull(nextDayFirstAlarm)
        assertEquals("植物生理学", nextDayFirstAlarm!!.course.name)
        assertEquals(2, nextDayFirstAlarm.course.dayOfWeek)
    }
}
