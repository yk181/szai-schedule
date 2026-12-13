package cn.edu.szai.schedule.parser

object WeekParser {

    private val rangeOrSingle = Regex("""(\d+)(?:-(\d+))?""")
    private val spaces = Regex("""[\s\u00a0]+""")

    internal fun normalize(raw: String): String =
        java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC)
            .replace('、', ',').replace(';', ',')
            .replace('~', '-').replace('—', '-').replace('–', '-')
            .replace('至', '-').replace('到', '-')
            .replace("第", "").replace(spaces, "")

    /**
     * An absent week field retains the legacy 16-week default. An explicit all-zero
     * Ehall mask or a range outside the teaching term has no classes.
     */
    fun parseWeeks(raw: String?, maxWeek: Int = 25): List<Int> {
        if (maxWeek < 1) return emptyList()
        val value = normalize(raw.orEmpty())
        if (value in listOf("单", "单周", "双", "双周")) {
            val first = if (value.startsWith("单")) 1 else 2
            return (first..minOf(16, maxWeek) step 2).toList()
        }
        if (value.length >= 8 && value.all { it == '0' || it == '1' }) {
            return (1..minOf(maxWeek, value.length)).filter { value[it - 1] == '1' }
        }

        val weeks = sortedSetOf<Int>()
        var found = false
        for (segment in value.split(',')) {
            // A parity suffix belongs to this segment only, e.g. 1-8周,10-16周(双).
            val parity = when {
                '单' in segment -> 1
                '双' in segment -> 0
                else -> null
            }
            for (match in rangeOrSingle.findAll(segment)) {
                val start = match.groupValues[1].toIntOrNull() ?: continue
                val end = match.groupValues[2].toIntOrNull() ?: start
                found = true
                val lo = minOf(start, end).coerceAtLeast(1)
                val hi = maxOf(start, end).coerceAtMost(maxWeek)
                for (week in lo..hi) {
                    if (parity == null || week % 2 == parity) weeks.add(week)
                }
            }
        }
        return if (found) weeks.toList() else (1..minOf(16, maxWeek)).toList()
    }

    /** Formats a sorted list of week numbers into Chinese display text. */
    fun formatWeeks(weeks: List<Int>): String {
        val sorted = weeks.distinct().sorted()
        if (sorted.isEmpty()) return "未设置周次"
        if (sorted.size == 1) return "第${sorted[0]}周"

        // Check pure contiguous range
        if (sorted.last() - sorted.first() + 1 == sorted.size) {
            return "${sorted.first()}-${sorted.last()}周"
        }

        // Check pure odd range (step 2, all odd)
        if (sorted.size >= 2 && sorted.all { it % 2 == 1 } &&
            (sorted.last() - sorted.first()) / 2 + 1 == sorted.size
        ) {
            return "${sorted.first()}-${sorted.last()}周(单)"
        }

        // Check pure even range (step 2, all even)
        if (sorted.size >= 2 && sorted.all { it % 2 == 0 } &&
            (sorted.last() - sorted.first()) / 2 + 1 == sorted.size
        ) {
            return "${sorted.first()}-${sorted.last()}周(双)"
        }

        // General segmented compression
        val segments = mutableListOf<String>()
        var start = sorted[0]
        var prev = sorted[0]
        for (i in 1 until sorted.size) {
            val cur = sorted[i]
            if (cur == prev + 1) {
                prev = cur
            } else {
                segments.add(if (start == prev) "$start" else "$start-$prev")
                start = cur
                prev = cur
            }
        }
        segments.add(if (start == prev) "$start" else "$start-$prev")
        return segments.joinToString(",") + "周"
    }
}
