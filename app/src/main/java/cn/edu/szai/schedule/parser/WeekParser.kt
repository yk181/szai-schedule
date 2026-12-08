package cn.edu.szai.schedule.parser

object WeekParser {

    /**
     * Parses almost any Chinese university week specification into a sorted distinct list of week numbers.
     * Supports:
     * - Ehall binary bitstrings: "11111111111111110000" -> [1..16]
     * - Standard ranges: "1-16周", "第1-16周", "1~16周", "1至16周"
     * - Odd / even modifiers: "1-15周(单)", "1-15单周", "2-16周(双)", "2-16双"
     * - Compound comma lists: "1-8,10-16周", "1,3,5-9(单),12-16(双)周", "3周,5周,7-10周"
     */
    fun parseWeeks(raw: String?, maxWeek: Int = 25): List<Int> {
        if (raw.isNullOrBlank()) return (1..16).toList()
        val trimmed = raw.trim()

        // 1. Ehall SKZC binary bitmask, e.g. "11111111111111110000"
        if (trimmed.length >= 8 && trimmed.all { it == '0' || it == '1' }) {
            val result = mutableListOf<Int>()
            for (i in trimmed.indices) {
                if (trimmed[i] == '1' && i + 1 <= maxWeek) {
                    result.add(i + 1)
                }
            }
            if (result.isNotEmpty()) return result
        }

        // Normalize punctuation
        val normalized = trimmed
            .replace("（", "(")
            .replace("）", ")")
            .replace("，", ",")
            .replace("、", ",")
            .replace("；", ",")
            .replace(";", ",")
            .replace("～", "-")
            .replace("~", "-")
            .replace("—", "-")
            .replace("–", "-")
            .replace("至", "-")
            .replace("到", "-")
            .replace("第", "")
            .replace(" ", "")

        // Global odd/even hint if applied at the very end like "1-15周(单)" or "1,3,5-15单周"
        val globalOdd = normalized.endsWith("(单)") || normalized.endsWith("单周") || normalized.endsWith("(单周)")
        val globalEven = normalized.endsWith("(双)") || normalized.endsWith("双周") || normalized.endsWith("(双周)")

        val weeks = sortedSetOf<Int>()
        val parts = normalized.split(",")

        val rangeRegex = Regex("""(\d+)-(\d+)""")
        val singleRegex = Regex("""(\d+)""")

        for (part in parts) {
            if (part.isBlank()) continue
            val isOdd = part.contains("单") || (globalOdd && !part.contains("双"))
            val isEven = part.contains("双") || (globalEven && !part.contains("单"))

            val rangeMatches = rangeRegex.findAll(part).toList()
            if (rangeMatches.isNotEmpty()) {
                for (m in rangeMatches) {
                    val start = m.groupValues[1].toIntOrNull() ?: continue
                    val end = m.groupValues[2].toIntOrNull() ?: continue
                    val lo = minOf(start, end).coerceIn(1, maxWeek)
                    val hi = maxOf(start, end).coerceIn(1, maxWeek)
                    for (w in lo..hi) {
                        if (isOdd && w % 2 == 0) continue
                        if (isEven && w % 2 != 0) continue
                        weeks.add(w)
                    }
                }
            } else {
                for (m in singleRegex.findAll(part)) {
                    val w = m.groupValues[1].toIntOrNull() ?: continue
                    if (w in 1..maxWeek) {
                        if (isOdd && w % 2 == 0) continue
                        if (isEven && w % 2 != 0) continue
                        weeks.add(w)
                    }
                }
            }
        }

        return if (weeks.isEmpty()) (1..16).toList() else weeks.toList()
    }

    /** Formats a sorted list of week numbers into crisp Chinese display text. */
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
