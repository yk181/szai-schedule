package cn.edu.szai.schedule.viewmodel

import cn.edu.szai.schedule.model.*
import cn.edu.szai.schedule.parser.EduScheduleParser
import org.junit.Assert.*
import org.junit.Test

class ScheduleImportTest {
    private val sunday = requireNotNull(ScheduleDateUtils.parseDate("2026-12-13"))
    private val monday = requireNotNull(ScheduleDateUtils.parseDate("2026-12-14"))
    private val course = Course(
        name = "园林设计", dayOfWeek = 1, startSection = 1, endSection = 4, weeks = listOf(15),
        location = "A", teacher = "张老师"
    )
    private val table = ScheduleTable(
        name = DefaultSzaiData.DEMO_NAME, semesterStartDate = "2026-08-31",
        courses = listOf(course.copy(weeks = listOf(2, 4), colorIndex = 4, note = "我的备注"))
    )
    private val browsing = ScheduleUiState(
        schedules = listOf(table), activeScheduleId = table.id, activeTab = MainTab.IMPORT,
        selectedWeek = 16, currentWeek = 15, viewMode = ScheduleViewMode.TODAY
    )

    @Test fun importFromAnotherPageAlwaysLandsOnTheCorrectWeek() {
        assertFalse(AppSettings().showNonCurrentWeek)
        val pending = ParseResult(listOf(course), "教务")
        for (mode in ImportMode.entries) {
            val term = pending.importTerm(table, mode, pending.courses, sunday)
            val imported = pending.importInto(table, mode, pending.courses, "秋季", term)
            val result = browsing.copy(pendingImport = pending).afterImport(imported, sunday)
            assertEquals(MainTab.SCHEDULE, result.activeTab)
            assertEquals(ScheduleViewMode.WEEK, result.viewMode)
            assertNull(result.pendingImport)
            assertEquals(15, result.selectedWeek)
            assertEquals(15, result.currentWeek)
            assertTrue(result.isInTerm)
            assertEquals(imported.id, result.activeScheduleId)
            assertEquals(1, result.activeSchedule.courses.count { it.isInWeek(15) })
            if (mode == ImportMode.CREATE_NEW) {
                assertEquals(table, result.schedules.first())
                assertNotEquals(table.id, imported.id)
            } else assertEquals(table.id, imported.id)
            if (mode == ImportMode.REPLACE_CURRENT) assertNotEquals(table.name, imported.name)
        }
    }

    @Test fun liveWeekAlignsRegistrationSundayAndUsesDeclaredDuration() {
        val json = """
            {"szaiTerm":{"XN":"2026","XQ":"1","XQKSRQ":"2026-08-30","DQZC":15,"ZZC":22},
             "szaiWeeks":[{"zc":15,"data":[{"day":1,"kcxx":[{"KCMC":"园林设计","KSJC":1,"JSJC":4}]}]}]}
        """.trimIndent()
        val pending = EduScheduleParser.parseFromWebPayload(json)
        val term = pending.importTerm(table, ImportMode.REPLACE_CURRENT, pending.courses, sunday)
        assertEquals(ImportTerm("2026-08-31", 22), term)
        val result = pending.importInto(table, ImportMode.REPLACE_CURRENT, pending.courses, "", term)
        assertEquals("园林设计", result.coursesOn(result.weekOn(sunday), 1).single().name)
        assertTrue(result.coursesOn(result.weekOn(monday), 1).isEmpty())
    }

    @Test fun mergeUnionsWeeksAndPreservesManualChangesAndDifferentRooms() {
        val incoming = listOf(course, course.copy(location = "B", weeks = listOf(16, 22)))
        val result = ParseResult(incoming, "教务", detectedStartDate = "2026-09-07")
        val mode = ImportMode.MERGE_CURRENT
        val term = result.importTerm(table, mode, incoming, sunday)
        assertEquals(ImportTerm("2026-08-31", 22), term)
        val updated = result.importInto(table, mode, incoming, "", term)
        assertEquals(2, updated.courses.size)
        assertEquals(table.courses.single().copy(weeks = listOf(2, 4, 15)), updated.courses.first())
        assertEquals(updated, result.importInto(updated, mode, incoming, "", term))
    }

    @Test fun manualCalibrationIsUsedForPreviewAndCommit() {
        val pending = ParseResult(listOf(course), "文件")
        val term = ImportTerm(ScheduleDateUtils.startForCurrentWeek(16, sunday), 20)
        val updated = pending.importInto(table, ImportMode.REPLACE_CURRENT, pending.courses, "", term)
        assertEquals("2026-08-24", updated.semesterStartDate)
        assertEquals(16, browsing.afterImport(updated, sunday).selectedWeek)
    }

    @Test fun clockFollowsMondayUnlessBrowsingAnotherWeek() {
        assertEquals(16, browsing.copy(selectedWeek = 15).syncCalendar(monday).selectedWeek)
        val manual = browsing.copy(selectedWeek = 10).syncCalendar(monday)
        assertEquals(10, manual.selectedWeek)
        assertEquals(16, manual.currentWeek)
        assertEquals(1, manual.todayDayOfWeek)
    }
}
