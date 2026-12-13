package cn.edu.szai.schedule.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportWeeksTest {
    @Test
    fun parityAndCourseColorsSurviveAnHtmlImport() {
        val html = """
            <table><tr><td id="2-1">
              <div class="timetable_con"><span class="title">园林工程</span>
              <p>第2-16周</p><p>双周</p></div>
              <div class="timetable_con"><span class="title">园林设计</span><p>单周</p></div>
            </td></tr></table>
        """.trimIndent()
        val courses = EduScheduleParser.parseAny(html).courses
        assertEquals(listOf("园林设计"), courses.filter { it.isInWeek(15) }.map { it.name })
        assertEquals(listOf("园林工程"), courses.filter { it.isInWeek(16) }.map { it.name })
        assertEquals(2, courses.map { it.colorIndex }.distinct().size)
    }

    @Test
    fun invalidSectionsCannotBecomeLateEveningClasses() {
        val csv = "课程设计,周一,1,2,陈老师,A302,16周\n错误记录,周一,14,14,张老师,B305,16周"
        assertEquals("课程设计", EduScheduleParser.parseAny(csv).courses.single().name)
    }

    @Test
    fun modifiersAffectOnlyTheirOwnSegment() {
        assertEquals(listOf(1, 2, 3, 4, 12, 14, 16), WeekParser.parseWeeks("第1-4周、12～16周（双）"))
        assertEquals(listOf(1, 3, 5, 16), WeekParser.parseWeeks("1-5单周，16周"))
        assertEquals(listOf(1, 2, 3, 5, 7), WeekParser.parseWeeks("1-3,5-7周(单)"))
        assertEquals(listOf(16, 18), WeekParser.parseWeeks("１６、１８周"))
    }

    @Test
    fun emptyMaskAndOutOfRangeWeeksDoNotInventEvents() {
        assertTrue(WeekParser.parseWeeks("00000000000000000000").isEmpty())
        assertTrue(WeekParser.parseWeeks("17-20周", 16).isEmpty())
        assertEquals((1..8).toList(), WeekParser.parseWeeks(null, 8))
    }

    @Test
    fun htmlKeepsEveryRangeIncludingTheLastWeekAndExcludesSectionNumbers() {
        val html = """
            <table><tr><td id="2-1">
              <div class="timetable_con"><span class="title">园林工程</span>
              <p>(01-04节) 第2-6周（双），第15-16周</p><p>教学楼A302</p></div>
              <div class="timetable_con"><span class="title">园林设计</span>
              <p>周次：8-10周、16周 (5-6节)</p></div>
            </td></tr></table>
        """.trimIndent()
        val courses = EduScheduleParser.parseAny(html).courses
        assertEquals(2, courses.size)
        assertEquals(listOf(2, 4, 6, 15, 16), courses.first().weeks)
        assertEquals(4, courses.first().endSection)
        assertEquals("教学楼A302", courses.first().location)
        assertEquals(listOf(8, 9, 10, 16), courses.last().weeks)
        assertEquals(5, courses.last().startSection)
    }

    @Test
    fun ehallCardsUseStructuredWeekData() {
        val html = """
            <div data-skxq="3" data-ksjc="1" data-jsjc="4" data-skzc="00000000000000010000">
                园林手绘表现技法<br/>教学楼A302
            </div>
        """.trimIndent()
        assertEquals(listOf(16), EduScheduleParser.parseAny(html).courses.single().weeks)
    }

    @Test
    fun quotedAndUnquotedCsvWeekListsKeepTheirLastWeek() {
        for (weeks in listOf("\"1-2,16,18周\"", "1-2,16,18周", "1-2，16，18周")) {
            val csv = "园林工程,周二,1,4,张老师,教学楼A302,$weeks"
            assertEquals(listOf(1, 2, 16, 18), EduScheduleParser.parseAny(csv).courses.single().weeks)
        }
    }

    @Test
    fun parsingRowsDoesNotDependOnTheirJsonWrapper() {
        val rows = """
            [
                {"kcmc":"园林设计","xqj":"4","jcs":"1-4","zcd":"15-18周","xm":"李老师","cdmc":"教学楼A302"},
                {"KCM":"园林工程","SKXQ":5,"KSJC":6,"JSJC":9,"SKZC":"2-4,16周"}
            ]
        """.trimIndent()
        for (json in listOf(rows, """{"rows":$rows}""", """{"datas":{"xskcb":{"rows":$rows}}}""")) {
            val courses = EduScheduleParser.parseAny(json).courses
            assertEquals(2, courses.size)
            assertEquals((15..18).toList(), courses[0].weeks)
            assertEquals("李老师", courses[0].teacher)
            assertEquals("教学楼A302", courses[0].location)
            assertEquals(listOf(2, 3, 4, 16), courses[1].weeks)
        }
    }

    @Test
    fun mergeWeeksForMatchingSessionsButKeepDifferentTeachers() {
        val json = """
            [
              {"name":"园林设计","teacher":"李老师","day":4,"sections":"5-6","weeks":[16,15,15]},
              {"name":"园林设计","teacher":"李老师","day":4,"sections":"5-6","weeks":[18]},
              {"name":"园林设计","teacher":"孙老师","day":4,"sections":"5-6","weeks":[18]}
            ]
        """.trimIndent()
        val courses = EduScheduleParser.parseAny(json).courses
        assertEquals(2, courses.size)
        assertEquals(listOf(15, 16, 18), courses.first { it.teacher == "李老师" }.weeks)
        assertEquals(listOf(18), courses.first { it.teacher == "孙老师" }.weeks)
    }

    @Test
    fun ownCalendarExportKeepsExplicitWeekAndSectionInsteadOfRepeatingEveryWeek() {
        val ics = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            DTSTART;TZID=Asia/Shanghai:20261216T081000
            DTEND;TZID=Asia/Shanghai:20261216T115000
            SUMMARY:园林工程
            DESCRIPTION:教师：李老师 | 第16周 · 第1-4节
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val result = EduScheduleParser.parseAny(ics)
        assertEquals("2026-08-31", result.detectedStartDate)
        val course = result.courses.single()
        assertEquals(listOf(16), course.weeks)
        assertEquals(4, course.endSection)
        assertEquals(3, course.dayOfWeek)
    }

    @Test
    fun unfinishedWeekFetchCannotReplaceExistingSchedule() {
        val payload = """
            {
                "szaiExpectedWeeks": 3,
                "szaiWeeks": [
                    {"zc":1,"data":[{"day":1,"kcxx":[{"KCMC":"园林设计","KSJC":1,"JSJC":2}]}]},
                    {"zc":3,"data":[]}
                ]
            }
        """.trimIndent()
        val result = EduScheduleParser.parseFromWebPayload(payload)
        assertTrue(result.courses.isEmpty())
        assertTrue(result.diagnostic.contains("第2周"))
    }

    @Test
    fun emptyHolidayIsCompleteAndCurrentWeekOnlyComesFromTerm() {
        val payload = """
            {
                "szaiTerm":{"XN":"2026","XQ":"1","ZZC":3,"DQZC":"2","XQKSRQ":"2026/8/31 00:00:00"},
                "szaiExpectedWeeks":3,
                "szaiWeeks":[
                    {"zc":1,"data":[{"day":1,"kcxx":[{"KCMC":"园林设计","KSJC":1,"JSJC":2}]}]},
                    {"zc":2,"data":[]},
                    {"zc":3,"data":[{"day":1,"kcxx":[{"KCMC":"园林设计","KSJC":1,"JSJC":2}]}]}
                ]
            }
        """.trimIndent()
        val live = EduScheduleParser.parseFromWebPayload(payload)
        assertEquals(2, live.detectedCurrentWeek)
        for (result in listOf(live, EduScheduleParser.parseAny(payload))) {
            assertEquals(3, result.detectedTotalWeeks)
            assertEquals("2026-08-31", result.detectedStartDate)
            assertEquals(listOf(1, 3), result.courses.single().weeks)
        }
    }

    @Test
    fun backupRetainsOriginalTermAndDoesNotConfuseSavedWeekWithCurrentWeek() {
        val json = """
            {
               "name":"秋季学期","semesterStartDate":"2026-08-31","totalWeeks":22,"DQZC":7,
               "courses":[{"name":"园林工程","dayOfWeek":1,"startSection":1,"endSection":4,"weeks":[16,18]}]
            }
        """.trimIndent()
        val result = EduScheduleParser.parseAny(json)
        assertEquals("2026-08-31", result.detectedStartDate)
        assertEquals(22, result.detectedTotalWeeks)
        assertEquals(null, result.detectedCurrentWeek)
        assertEquals(listOf(16, 18), result.courses.single().weeks)
    }

    @Test
    fun calendarUsesActiveStartOnlyWhenCompatibleWithEventDates() {
        val ics = """
            BEGIN:VEVENT
            DTSTART:20261216T081000
            DTEND:20261216T115000
            SUMMARY:园林工程
            END:VEVENT
        """.trimIndent()
        val sameTerm = EduScheduleParser.parseAny(ics, "2026-08-31")
        assertEquals(listOf(16), sameTerm.courses.single().weeks)
        val otherTerm = EduScheduleParser.parseAny(ics, "2026-02-23")
        assertEquals("2026-12-14", otherTerm.detectedStartDate)
        assertEquals(listOf(1), otherTerm.courses.single().weeks)
    }

    @Test
    fun fourConsecutiveSectionsDoNotCollapseIntoOneOrTwo() {
        val rows = """
            [
                {"KCM":"园林工程","SKXQ":1,"JCDM":"01020304","SKZC":"16周"},
                {"kcmc":"园林设计","xqj":2,"jcs":"6,7,8,9","zcd":"16周"}
            ]
        """.trimIndent()
        val json = EduScheduleParser.parseAny(rows).courses
        assertEquals(listOf(1 to 4, 6 to 9), json.map { it.startSection to it.endSection })
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th><th>星期五</th></tr>
              <tr><td>第6—9节</td><td><div class="kbcontent">园林工程<br>15周</div>
                  <div class="kbcontent">园林设计<br>16周</div></td></tr>
            </table>
        """.trimIndent()
        val table = EduScheduleParser.parseAny(html).courses
        assertEquals(2, table.size)
        assertTrue(table.all { it.startSection == 6 && it.endSection == 9 })
        assertEquals("园林设计", table.single { it.isInWeek(16) }.name)
    }

    @Test
    fun singleWeekFromFilesMustNotBecomeTheLivePortalClock() {
        val saved = """
            {
                "szaiTerm":{"XN":"2026","XQ":"1","ZZC":20,"DQZC":16,"XQKSRQ":"2026-08-31"},
                "szaiWeeks":[{"zc":16,"data":[{"day":1,"kcxx":[{"KCMC":"园林设计","KSJC":1,"JSJC":2}]}]}]
            }
        """.trimIndent()
        val result = EduScheduleParser.parseAny(saved)
        assertEquals("2026-08-31", result.detectedStartDate)
        assertEquals(null, result.detectedCurrentWeek)
        assertEquals(listOf(16), result.courses.single().weeks)
    }
}
