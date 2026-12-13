package cn.edu.szai.schedule.data

import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.CountdownEvent
import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.ScheduleTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class ScheduleRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private fun repository() = ScheduleRepository(folder.root) { source, target ->
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    @Test
    fun savesRoundTripAcrossInstancesAndFailedReplacementLeavesAllThreeFilesIntact() {
        val repo = repository()
        val table = ScheduleTable(name = "测试课表", semesterStartDate = "2026-09-07")
        val state = PersistedScheduleState(table.id, listOf(table))
        val settings = AppSettings(schoolName = "测试学院", showNonCurrentWeek = true)
        val events = listOf(CountdownEvent(title = "考试", targetDate = "2026-12-23"))
        repo.saveState(state)
        repo.saveSettings(settings)
        repo.saveCountdowns(events)
        val failing = ScheduleRepository(folder.root) { source, target ->
            assertTrue(source.length() > 0)
            assertTrue(target.isFile)
            throw IOException("disk error")
        }
        assertThrows(IOException::class.java) { failing.saveState(state.copy(activeScheduleId = "other")) }
        assertThrows(IOException::class.java) { failing.saveSettings(AppSettings()) }
        assertThrows(IOException::class.java) { failing.saveCountdowns(emptyList()) }
        val reopened = repository()
        assertEquals(state, reopened.loadState())
        assertEquals(settings, reopened.loadSettings())
        assertEquals(events, reopened.loadCountdowns())
        assertTrue(folder.root.listFiles()!!.none { it.name.endsWith(".new") })
        reopened.saveCountdowns(emptyList())
        assertTrue(repo.loadCountdowns().isEmpty())
    }

    @Test
    fun corruptedFilesAreNeverReplacedDuringLoad() {
        val files = listOf("schedules", "settings", "countdowns").map {
            folder.newFile("szai_${it}_v1.json").apply { writeText("{broken") }
        }
        val repo = repository()
        assertTrue(repo.loadState().schedules.isNotEmpty())
        assertEquals(AppSettings(), repo.loadSettings())
        repo.loadCountdowns()
        files.forEach { assertEquals("{broken", it.readText()) }
    }

    @Test
    fun recoversLegacyTemporaryFileIfOldVersionFailedToRenameIt() {
        val old = folder.newFile("szai_settings_v1.tmp")
        old.writeText("""{"schoolName":"旧版学院","showNonCurrentWeek":true}""")
        val loaded = repository().loadSettings()
        assertEquals("旧版学院", loaded.schoolName)
        assertTrue(loaded.showNonCurrentWeek)
        assertTrue(old.isFile)
        assertFalse(File(folder.root, "szai_settings_v1.json").exists())
    }

    @Test
    fun icsUsesUtcStampShanghaiClassTimeAndCrlf() {
        val course = Course(
            name = "园林,设计", dayOfWeek = 1, startSection = 1, endSection = 2,
            weeks = listOf(16), note = "甲\r\n乙\r丙"
        )
        val table = ScheduleTable(name = "课表", semesterStartDate = "2026-08-31", courses = listOf(course))
        val before = System.currentTimeMillis() / 1000
        val ics = repository().exportScheduleToIcs(table, AppSettings())
        val after = System.currentTimeMillis() / 1000
        val stamp = ics.substringAfter("DTSTAMP:").substringBefore("\r\n")
        val parsed = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(stamp)!!
        assertTrue(parsed.time / 1000 in before..after)
        assertTrue(ics.contains("DTSTART;TZID=Asia/Shanghai:20261214T081000\r\n"))
        assertTrue(ics.contains("SUMMARY:园林\\,设计\r\n"))
        assertTrue(ics.contains("甲\\n乙\\n丙"))
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"))
        assertTrue(ics.replace("\r\n", "").none { it == '\r' || it == '\n' })
    }
}
