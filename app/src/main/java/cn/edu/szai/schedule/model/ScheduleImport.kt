package cn.edu.szai.schedule.model

import java.util.Calendar

/** Use the same date and duration for the preview, persistence and landing week. */
data class ImportTerm(val startMonday: String, val totalWeeks: Int)

internal fun ParseResult.importTerm(
    active: ScheduleTable,
    mode: ImportMode,
    selected: List<Course>,
    today: Calendar = Calendar.getInstance()
): ImportTerm {
    val merge = mode == ImportMode.MERGE_CURRENT
    val declaredWeeks = detectedTotalWeeks?.takeIf { it in 1..25 }
    val reportedWeek = detectedCurrentWeek?.takeIf { it in 1..(declaredWeeks ?: 25) }
    val lastCourseWeek = selected.maxOfOrNull { it.weeks.maxOrNull() ?: 0 } ?: 0
    val duration = maxOf(
        declaredWeeks ?: active.totalWeeks,
        if (merge) active.totalWeeks else 1,
        lastCourseWeek,
        reportedWeek ?: 1
    ).coerceIn(1, 25)

    val activeMonday = ScheduleDateUtils.firstMonday(active.semesterStartDate)
    val detectedMonday = detectedStartDate?.let(ScheduleDateUtils::firstMonday)
    // DQZC is only read from the live term endpoint. It can differ from the
    // Monday containing the registration date, especially for a Sunday start.
    val start = when {
        merge && activeMonday != null -> activeMonday
        reportedWeek != null -> ScheduleDateUtils.startForCurrentWeek(reportedWeek, today)
        detectedMonday != null -> detectedMonday
        activeMonday != null && active.weekOn(today).inTerm -> activeMonday
        else -> ScheduleDateUtils.defaultTermStartMonday(today)
    }
    return ImportTerm(start, duration)
}

internal fun ParseResult.importInto(
    active: ScheduleTable,
    mode: ImportMode,
    selected: List<Course>,
    name: String,
    term: ImportTerm
): ScheduleTable {
    require(selected.isNotEmpty())
    val suggestedName = detectedTermName?.trim()?.takeIf { it.isNotEmpty() } ?: "苏州农职院 · 教务课表"
    val target = when (mode) {
        ImportMode.CREATE_NEW -> ScheduleTable(
            name = name.trim().ifBlank { suggestedName }, semesterStartDate = term.startMonday
        )
        ImportMode.REPLACE_CURRENT -> if (active.name == DefaultSzaiData.DEMO_NAME) {
            active.copy(name = suggestedName)
        } else active
        ImportMode.MERGE_CURRENT -> active
    }
    return target.copy(
        semesterStartDate = term.startMonday,
        totalWeeks = term.totalWeeks,
        courses = if (mode == ImportMode.MERGE_CURRENT) mergeCourses(active.courses, selected) else selected
    )
}

// A room change, substitute teacher or adjusted section must remain a separate meeting.
private data class Meeting(
    val name: String, val teacher: String, val location: String,
    val day: Int, val start: Int, val end: Int
)

private fun Course.meeting() = Meeting(name.trim(), teacher.trim(), location.trim(), dayOfWeek, startSection, endSection)

private fun mergeCourses(existing: List<Course>, incoming: List<Course>): List<Course> {
    val result = existing.toMutableList()
    val indices = existing.indices.associateBy { existing[it].meeting() }.toMutableMap()
    for (course in incoming) {
        val key = course.meeting()
        val index = indices[key]
        if (index == null) {
            indices[key] = result.size
            result.add(course)
        } else {
            val previous = result[index]
            result[index] = previous.copy(weeks = (previous.weeks + course.weeks).distinct().sorted())
        }
    }
    return result
}
