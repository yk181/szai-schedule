package cn.edu.szai.schedule.data

import android.content.Context
import android.system.ErrnoException
import android.system.Os
import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.CountdownEvent
import cn.edu.szai.schedule.model.DefaultSzaiData
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.model.ScheduleTable
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class PersistedScheduleState(
    val activeScheduleId: String,
    val schedules: List<ScheduleTable>
)

class ScheduleRepository internal constructor(
    directory: File,
    private val replace: (File, File) -> Unit
) {
    constructor(context: Context) : this(context.filesDir, { source, target ->
        try {
            // Android's same-directory rename replaces the destination atomically or throws.
            Os.rename(source.path, target.path)
        } catch (error: ErrnoException) {
            throw IOException("无法保存 ${target.name}", error)
        }
    })

    private companion object {
        // The app, reminders and widgets construct separate repository instances.
        val diskLock = Any()
    }

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val schedulesFile = File(directory, "szai_schedules_v1.json")
    private val settingsFile = File(directory, "szai_settings_v1.json")
    private val countdownsFile = File(directory, "szai_countdowns_v1.json")

    private fun <T : Any> load(file: File, initial: () -> T, decode: (String) -> T): T = synchronized(diskLock) {
        // Older releases could leave only a .tmp file after deleting the original.
        val legacy = File(file.parentFile, "${file.nameWithoutExtension}.tmp")
        val source = when {
            file.exists() -> file
            legacy.exists() -> legacy
            else -> null
        }
        if (source != null) {
            try {
                return@synchronized decode(source.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                // A read error is not a first launch. Leave the original available for recovery.
                return@synchronized initial()
            }
        }
        initial().also {
            try {
                save(file, it)
            } catch (_: IOException) {
                // Keep the app usable on a full disk. Explicit saves still report the error.
            }
        }
    }

    private fun save(file: File, value: Any) = synchronized(diskLock) {
        val bytes = gson.toJson(value).toByteArray(Charsets.UTF_8)
        val pending = File(file.parentFile, "${file.name}.new")
        try {
            pending.outputStream().use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            replace(pending, file)
        } finally {
            // Only the uncommitted file can be discarded on failure.
            if (pending.isFile) pending.delete()
        }
    }

    fun loadState(): PersistedScheduleState = load(schedulesFile, initial = {
        val demo = DefaultSzaiData.createSzaiDemoSchedule()
        PersistedScheduleState(activeScheduleId = demo.id, schedules = listOf(demo))
    }) { json ->
        val parsed = gson.fromJson(json, PersistedScheduleState::class.java)
        val active = parsed.schedules.firstOrNull { it.id == parsed.activeScheduleId } ?: parsed.schedules.first()
        parsed.copy(activeScheduleId = active.id)
    }

    fun saveState(state: PersistedScheduleState) = save(schedulesFile, state)

    fun loadSettings(): AppSettings = load(settingsFile, initial = { AppSettings() }) { json ->
        val parsed = gson.fromJson(json, AppSettings::class.java)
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
        parsed.copy(
            periodTimes = periods,
            schoolName = parsed.schoolName.orEmpty().ifBlank { defaults.schoolName },
            campusName = parsed.campusName.orEmpty().ifBlank { defaults.campusName },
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

    fun saveSettings(settings: AppSettings) = save(settingsFile, settings)

    fun loadCountdowns(): List<CountdownEvent> = load(countdownsFile, DefaultSzaiData::defaultCountdowns) { json ->
        gson.fromJson(json, Array<CountdownEvent>::class.java).toList()
    }

    fun saveCountdowns(events: List<CountdownEvent>) = save(countdownsFile, events)

    fun exportScheduleToJson(table: ScheduleTable): String {
        return gson.toJson(table)
    }

    /** Generates an RFC 5545 .ics calendar file compatible with Apple Calendar & Android Calendar. */
    fun exportScheduleToIcs(table: ScheduleTable, settings: AppSettings): String {
        val sb = StringBuilder()
        fun line(value: String) { sb.append(value).append("\r\n") }
        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:-//SZAI Schedule//Suzhou Polytechnic Institute of Agriculture//CN")
        line("CALSCALE:GREGORIAN")
        line("X-WR-CALNAME:${escapeIcs(table.name)}")
        line("X-WR-TIMEZONE:Asia/Shanghai")

        val dtStamp = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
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

                line("BEGIN:VEVENT")
                line("UID:${escapeIcs(uid)}")
                line("DTSTAMP:$dtStamp")
                line("DTSTART;TZID=Asia/Shanghai:${datePart}T${startHm}00")
                line("DTEND;TZID=Asia/Shanghai:${datePart}T${endHm}00")
                line("SUMMARY:${escapeIcs(course.name)}")
                if (course.location.isNotBlank()) {
                    line("LOCATION:${escapeIcs(course.location)}")
                }
                val descParts = buildList {
                    if (course.teacher.isNotBlank()) add("教师：${course.teacher}")
                    add("第${week}周 · 第${course.startSection}-${course.endSection}节")
                    if (course.note.isNotBlank()) add(course.note)
                }
                line("DESCRIPTION:${escapeIcs(descParts.joinToString(" | "))}")
                line("END:VEVENT")
            }
        }
        line("END:VCALENDAR")
        return sb.toString()
    }

    private fun escapeIcs(text: String): String {
        return text
            .replace("\\", "\\\\")
            .replace(";", "\\;")
            .replace(",", "\\,")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\n", "\\n")
    }
}
