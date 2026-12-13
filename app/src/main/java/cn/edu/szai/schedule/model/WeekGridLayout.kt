package cn.edu.szai.schedule.model

/** A single, non-overlapping card. Keep the original ranges for the course picker. */
internal data class WeekGridSlot(
    val courses: List<Course>,
    val endSection: Int,
    val isOtherWeek: Boolean
) {
    val dayOfWeek: Int get() = courses.first().dayOfWeek
    val startSection: Int get() = courses.first().startSection
}

/** Shared by the interactive timetable and image export. All section bounds are inclusive. */
internal fun buildWeekGrid(
    courses: List<Course>,
    week: Int,
    dayCount: Int,
    totalSections: Int,
    showOtherWeeks: Boolean = false
): List<WeekGridSlot> {
    val byDay = courses.filter {
        it.dayOfWeek in 1..dayCount && it.startSection in 1..totalSections &&
            it.endSection >= it.startSection && (showOtherWeeks || it.isInWeek(week))
    }.groupBy { it.dayOfWeek }
    val order = compareBy<Course> { it.startSection }.thenByDescending { it.endSection }.thenBy { it.name }
    return buildList {
        for (day in 1..dayCount) {
            val dayCourses = byDay[day] ?: continue
            // A faded course is optional context. Never cover or split a selected-week course.
            val visible = if (showOtherWeeks) {
                val (active, other) = dayCourses.partition { it.isInWeek(week) }
                val occupied = BooleanArray(totalSections + 1)
                for (course in active) {
                    for (section in course.startSection..minOf(course.endSection, totalSections)) {
                        occupied[section] = true
                    }
                }
                active + other.filter { course ->
                    (course.startSection..minOf(course.endSection, totalSections)).none { occupied[it] }
                }
            } else dayCourses

            // Merge connected intervals, including chains such as 1–2, 2–3, 3–4.
            val sorted = visible.sortedWith(order)
            var index = 0
            while (index < sorted.size) {
                val first = index
                var end = sorted[index++].endSection
                while (index < sorted.size && sorted[index].startSection <= end) {
                    end = maxOf(end, sorted[index++].endSection)
                }
                add(
                    WeekGridSlot(
                        courses = sorted.subList(first, index),
                        endSection = minOf(end, totalSections),
                        isOtherWeek = !sorted[first].isInWeek(week)
                    )
                )
            }
        }
    }
}
