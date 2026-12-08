package cn.edu.szai.schedule.data

import android.content.Context
import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.CountdownEvent
import cn.edu.szai.schedule.model.DefaultSzaiData
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.model.ScheduleTable
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class PersistedScheduleState(
    val activeScheduleId: String,
    val schedules: List<ScheduleTable>
)

class ScheduleRepository(private val context: Context) {

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val schedulesFile: File get() = File(context.filesDir, "szai_schedules_v1.json")
    private val settingsFile: File get() = File(context.filesDir, "szai_settings_v1.json")
    private val countdownsFile: File get() = File(context.filesDir, "szai_countdowns_v1.json")

    fun loadState(): PersistedScheduleState {
        if (schedulesFile.exists()) {
            try {
                val json = schedulesFile.readText(Charsets.UTF_8)
                val parsed = gson.fromJson(json, PersistedScheduleState::class.java)
                if (parsed != null && parsed.schedules.isNotEmpty()) {
                    val activeId = if (parsed.schedules.any { it.id == parsed.activeScheduleId }) {
                        parsed.activeScheduleId
                    } else {
                        parsed.schedules.first().id
                    }
                    return parsed.copy(activeScheduleId = activeId)
                }
            } catch (_: Exception) {
                // Fall through to default demo schedule
            }
        }
        val demo = DefaultSzaiData.createSzaiDemoSchedule()
        val initial = PersistedScheduleState(activeScheduleId = demo.id, schedules = listOf(demo))
        saveState(initial)
        return initial
    }

    fun saveState(state: PersistedScheduleState) {
        val temp = File(context.filesDir, "szai_schedules_v1.tmp")
        temp.writeText(gson.toJson(state), Charsets.UTF_8)
        if (schedulesFile.exists()) schedulesFile.delete()
        temp.renameTo(schedulesFile)
    }

    fun loadSettings(): AppSettings {
        if (settingsFile.exists()) {
            try {
                val json = settingsFile.readText(Charsets.UTF_8)
                val parsed = gson.fromJson(json, AppSettings::class.java)
                if (parsed != null) {
                    val defaults = AppSettings()
                    val periods = if (!parsed.periodTimes.isNullOrEmpty() && parsed.periodTimes.size >= 10) {
                        parsed.periodTimes
                    } else {
                        DefaultSzaiData.defaultPeriodTimes()
                    }
                    // Guard against Gson leaving newly added fields null or zero when upgrading from older versions
                    val rawFeed: String? = parsed.updateFeedUrl
                    val migratedFeed = when {
                        rawFeed == null -> defaults.updateFeedUrl
                        rawFeed == "http://192.168.1.157:8765/update.json" -> defaults.updateFeedUrl
                        else -> rawFeed
                    }
                    val migratedAutoCheck = if (rawFeed == null) true else parsed.autoCheckUpdate
                    val rawBgPath: String? = parsed.backgroundImagePath
                    val isNewV110FieldMissing = parsed.reminderLeadMinutes <= 0 && parsed.courseCardAlpha <= 0f
                    return parsed.copy(
                        periodTimes = periods,
                        schoolName = parsed.schoolName.ifBlank { defaults.schoolName },
                        campusName = parsed.campusName.ifBlank { defaults.campusName },
                        updateFeedUrl = migratedFeed,
                        autoCheckUpdate = migratedAutoCheck,
                        reminderLeadMinutes = if (parsed.reminderLeadMinutes in 5..60) parsed.reminderLeadMinutes else defaults.reminderLeadMinutes,
                        backgroundImagePath = rawBgPath ?: "",
                        backgroundBlurDp = if (isNewV110FieldMissing) defaults.backgroundBlurDp else parsed.backgroundBlurDp.coerceIn(0f, 24f),
                        backgroundScrimAlpha = if (isNewV110FieldMissing) defaults.backgroundScrimAlpha else parsed.backgroundScrimAlpha.coerceIn(0f, 0.75f),
                        courseCardAlpha = if (isNewV110FieldMissing) defaults.courseCardAlpha else parsed.courseCardAlpha.coerceIn(0.45f, 1f),
                        hapticFeedbackEnabled = if (isNewV110FieldMissing) true else parsed.hapticFeedbackEnabled
                    )
                }
            } catch (_: Exception) {
                // Fall through to default
            }
        }
        val default = AppSettings()
        saveSettings(default)
        return default
    }

    fun saveSettings(settings: AppSettings) {
        val temp = File(context.filesDir, "szai_settings_v1.tmp")
        temp.writeText(gson.toJson(settings), Charsets.UTF_8)
        if (settingsFile.exists()) settingsFile.delete()
        temp.renameTo(settingsFile)
    }

    fun loadCountdowns(): List<CountdownEvent> {
        if (countdownsFile.exists()) {
            try {
                val json = countdownsFile.readText(Charsets.UTF_8)
                val type = object : TypeToken<List<CountdownEvent>>() {}.type
                val list: List<CountdownEvent>? = gson.fromJson(json, type)
                if (list != null) return list
            } catch (_: Exception) {
                // Fall through
            }
        }
        val initial = DefaultSzaiData.defaultCountdowns()
        saveCountdowns(initial)
        return initial
    }

    fun saveCountdowns(events: List<CountdownEvent>) {
        val temp = File(context.filesDir, "szai_countdowns_v1.tmp")
        temp.writeText(gson.toJson(events), Charsets.UTF_8)
        if (countdownsFile.exists()) countdownsFile.delete()
        temp.renameTo(countdownsFile)
    }

    fun exportScheduleToJson(table: ScheduleTable): String {
        return gson.toJson(table)
    }

    /** Generates an RFC 5545 .ics calendar file compatible with Apple Calendar & Android Calendar. */
    fun exportScheduleToIcs(table: ScheduleTable, settings: AppSettings): String {
        val sb = StringBuilder()
        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//SZAI Schedule//Suzhou Polytechnic Institute of Agriculture//CN")
        sb.appendLine("CALSCALE:GREGORIAN")
        sb.appendLine("X-WR-CALNAME:${escapeIcs(table.name)}")
        sb.appendLine("X-WR-TIMEZONE:Asia/Shanghai")

        val dtStamp = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).format(Calendar.getInstance().time)
        val dateFmt = SimpleDateFormat("yyyyMMdd", Locale.US)

        for (course in table.courses) {
            val startPeriod = settings.periodTimes.firstOrNull { it.section == course.startSection }
            val endPeriod = settings.periodTimes.firstOrNull { it.section == course.endSection }
            val startHm = (startPeriod?.startTime ?: "08:10").replace(":", "")
            val endHm = (endPeriod?.endTime ?: "09:50").replace(":", "")

            for (week in course.weeks.distinct().sorted()) {
                val cal = ScheduleDateUtils.dateForWeekAndDay(table.semesterStartDate, week, course.dayOfWeek)
                val datePart = dateFmt.format(cal.time)
                val uid = "${course.id}-w${week}@szai.edu.cn"

                sb.appendLine("BEGIN:VEVENT")
                sb.appendLine("UID:$uid")
                sb.appendLine("DTSTAMP:$dtStamp")
                sb.appendLine("DTSTART;TZID=Asia/Shanghai:${datePart}T${startHm}00")
                sb.appendLine("DTEND;TZID=Asia/Shanghai:${datePart}T${endHm}00")
                sb.appendLine("SUMMARY:${escapeIcs(course.name)}")
                if (course.location.isNotBlank()) {
                    sb.appendLine("LOCATION:${escapeIcs(course.location)}")
                }
                val descParts = buildList {
                    if (course.teacher.isNotBlank()) add("教师：${course.teacher}")
                    add("第${week}周 · 第${course.startSection}-${course.endSection}节")
                    if (course.note.isNotBlank()) add(course.note)
                }
                sb.appendLine("DESCRIPTION:${escapeIcs(descParts.joinToString(" | "))}")
                sb.appendLine("END:VEVENT")
            }
        }
        sb.appendLine("END:VCALENDAR")
        return sb.toString()
    }

    private fun escapeIcs(text: String): String {
        return text
            .replace("\\", "\\\\")
            .replace(";", "\\;")
            .replace(",", "\\,")
            .replace("\n", "\\n")
    }
}
