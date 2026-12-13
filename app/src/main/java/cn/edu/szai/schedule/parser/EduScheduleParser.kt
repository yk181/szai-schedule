package cn.edu.szai.schedule.parser

import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.ParseResult
import cn.edu.szai.schedule.model.ScheduleDateUtils
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Calendar
import kotlin.math.abs

/**
 * Multi-engine academic affairs schedule parser tailored for
 * Suzhou Polytechnic Institute of Agriculture (苏州农业职业技术学院) and
 * mainstream Chinese university systems:
 *  1. 金智教育 Ehall / 今日校园 (wdkb / xskcb / cxxszhxqkb JSON & DOM)
 *  2. 正方新教务 (jwglxt / xskbcx JSON & DOM)
 *  3. 强智 / 老正方 / 青果 (HTML table & multi-line cell grids)
 *  4. 树维 EAMS (TaskActivity JS blocks)
 *  5. 本应用 / WakeUp JSON、CSV、ICS 日历文件与纯文本导入
 */
object EduScheduleParser {

    /** Parses the aggregated payload returned by [WebViewExtractorJs.ASYNC_EXTRACTOR_JS]. */
    fun parseFromWebPayload(payloadJson: String): ParseResult {
        return try {
            val root = JsonParser.parseString(payloadJson).asJsonObject
            val pageTitle = root.optString("title")
            val pageUrl = root.optString("url")

            // An empty data array means no lessons. A missing response means a failed request.
            val szaiWeeks = root.optArray("szaiWeeks")
            val expected = root.optInt("szaiExpectedWeeks")
            if (expected in 1..25) {
                val received = (szaiWeeks ?: JsonArray()).mapNotNull { item ->
                    val week = item.takeIf { it.isJsonObject }?.asJsonObject
                    week?.takeIf { it.optArray("data") != null }?.optInt("zc")
                }.toSet()
                val missing = (1..expected).filterNot(received::contains)
                if (missing.isNotEmpty()) {
                    return ParseResult(
                        emptyList(), "苏农融合服务平台",
                        "${WeekParser.formatWeeks(missing)}课表未获取成功，已暂停导入。请检查网络和登录状态后重新识别。"
                    )
                }
            }
            if (szaiWeeks != null && szaiWeeks.size() > 0) {
                val szaiTerm = root.optObject("szaiTerm")
                val res = parseSzaiFusionWeeks(szaiWeeks, szaiTerm)
                if (res.courses.isNotEmpty()) {
                    return res.copy(courses = normalizeAndColorize(res.courses))
                }
            }

            // 1. Sniffed XHR/Fetch API responses (highest precision!)
            val captured = root.optArray("captured")
            if (captured != null) {
                // Prefer newest captured payloads first
                for (i in captured.size() - 1 downTo 0) {
                    val item = captured[i].takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val body = item.optString("body")
                    if (body.isBlank()) continue
                    val res = parseJsonText(body)
                    if (res.courses.isNotEmpty()) {
                        return res.copy(
                            courses = normalizeAndColorize(res.courses),
                            sourceType = "${res.sourceType}（接口直捕）",
                            diagnostic = "已从教务系统数据接口提取课程。"
                        )
                    }
                }
            }

            // 2. Direct DOM-extracted course objects (e.g., Ehall/Zhengfang cards in JS)
            val domCourses = root.optArray("domCourses")
            if (domCourses != null && domCourses.size() > 0) {
                val parsed = parseCourseRows(domCourses)
                if (parsed.isNotEmpty()) {
                    return ParseResult(
                        courses = normalizeAndColorize(parsed),
                        sourceType = "教务页面结构化提取",
                        diagnostic = "已从当前课表页面提取课程。"
                    )
                }
            }

            // 3. Parse HTML snapshots from main document + all same-origin iframes via Jsoup
            val htmlFrames = root.optArray("frames")
            if (htmlFrames != null) {
                for (el in htmlFrames) {
                    val frameObj = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val html = frameObj.optString("html")
                    if (html.isBlank()) continue
                    val res = parseHtml(html)
                    if (res.courses.isNotEmpty()) {
                        return res.copy(
                            courses = normalizeAndColorize(res.courses)
                        )
                    }
                }
            }

            val diag = buildFriendlyDiagnostic(pageTitle, pageUrl, root.optInt("tableCount"), root.optInt("frameCount"))
            ParseResult(emptyList(), "未识别", diag)
        } catch (e: Exception) {
            ParseResult(emptyList(), "解析异常", "解析页面数据时出现问题：${e.message ?: "格式不兼容"}")
        }
    }

    /** Universal entry for file import (HTML, JSON, CSV, ICS) or pasted text. */
    fun parseAny(raw: String, activeSemesterStartDate: String? = null): ParseResult {
        val text = raw.trim().removePrefix("\uFEFF").trimStart()
        if (text.isBlank()) {
            return ParseResult(emptyList(), "空内容", "请先选择文件或粘贴课表内容。")
        }

        // ICS iCalendar
        if (text.contains("BEGIN:VCALENDAR") || text.contains("BEGIN:VEVENT")) {
            val ics = parseIcs(text, activeSemesterStartDate)
            if (ics.courses.isNotEmpty() || ics.diagnostic.isNotEmpty()) return ics
        }

        // JSON
        if (text.startsWith("{") || text.startsWith("[")) {
            val jsonRes = parseJsonText(text)
            if (jsonRes.courses.isNotEmpty() || jsonRes.diagnostic.isNotEmpty()) {
                return jsonRes.copy(courses = normalizeAndColorize(jsonRes.courses))
            }
        }

        // Shuwei TaskActivity script snippet
        if (text.contains("TaskActivity(")) {
            val eams = parseShuweiTaskActivity(text)
            if (eams.isNotEmpty()) {
                return ParseResult(normalizeAndColorize(eams), "树维教务脚本")
            }
        }

        // HTML document
        if (text.contains("<table", ignoreCase = true) ||
            text.contains("<td", ignoreCase = true) ||
            text.contains("<html", ignoreCase = true) ||
            text.contains("<div", ignoreCase = true)
        ) {
            val htmlRes = parseHtml(text)
            if (htmlRes.courses.isNotEmpty()) {
                return htmlRes.copy(courses = normalizeAndColorize(htmlRes.courses))
            }
        }

        // CSV / structured text lines
        val csvCourses = parseCsvOrLines(text)
        if (csvCourses.isNotEmpty()) {
            return ParseResult(normalizeAndColorize(csvCourses), "表格/文本导入")
        }

        return ParseResult(
            emptyList(),
            "未识别",
            "未能从提供的内容中识别出课程信息。建议使用内置教务浏览器打开「我的课表」后一键抓取，或导入标准 JSON/HTML/CSV 课表文件。"
        )
    }

    // =========================================================================
    // 0. SUZHOU POLYTECHNIC INSTITUTE OF AGRICULTURE (苏农融合门户专属接口解析)
    // =========================================================================

    /**
     * Parses the aggregated multi-week payload from SZAI's official fusion portal APIs:
     *   - getXnxqzc.do -> { XN: "2026", XQ: "1", DQZC: 15, ZZC: 20, XQKSRQ: "2026-08-31" }
     *   - getWdkbxx.do -> { data: [ { day: 1, kcxx: [ { KCMC, KSJC, JSJC, JSDM: "教室@...", SKJS/JSXM } ] } ] }
     */
    fun parseSzaiFusionWeeks(szaiWeeks: JsonArray, szaiTerm: JsonObject? = null): ParseResult {
        data class SessionKey(
            val name: String,
            val day: Int,
            val startSec: Int,
            val endSec: Int,
            val location: String,
            val teacher: String
        )

        val mergedWeeks = LinkedHashMap<SessionKey, MutableSet<Int>>()
        for (weekEl in szaiWeeks) {
            if (!weekEl.isJsonObject) continue
            val weekObj = weekEl.asJsonObject
            val zc = weekObj.optInt("zc", 0)
            if (zc !in 1..25) continue
            val daysArr = weekObj.optArray("data") ?: continue

            for (dayEl in daysArr) {
                if (!dayEl.isJsonObject) continue
                val dayObj = dayEl.asJsonObject
                val day = parseDayOfWeek(dayObj.firstNonBlank("day", "XQJ", "SKXQ"))
                if (day !in 1..7) continue
                val kcxxArr = dayObj.optArray("kcxx") ?: continue

                for (kcEl in kcxxArr) {
                    if (!kcEl.isJsonObject) continue
                    val kc = kcEl.asJsonObject
                    val rawName = kc.firstNonBlank("KCMC", "KCM", "kcmc")
                    if (rawName.isBlank()) continue
                    val startSec = kc.optInt("KSJC", 0)
                    val endSec = kc.optInt("JSJC", startSec).coerceAtLeast(startSec)
                    if (startSec !in 1..12) continue

                    // Per SZAI index.js: JSDM format is "教室名@..." (e.g. "西园A302@...")
                    val rawJsdm = kc.firstNonBlank("JSDM", "JASMC", "JXDD", "CDMC")
                    val locationPart = rawJsdm.substringBefore("@").trim()
                    val teacher = kc.firstNonBlank("SKJS", "JSXM", "JSM", "XM", "RKJS")
                        .ifBlank {
                            // Sometimes teacher sits after '@' if JSDM encodes "room@teacher"
                            val afterAt = rawJsdm.substringAfter("@", "").trim()
                            if (looksLikeTeacherName(afterAt)) afterAt else ""
                        }

                    val key = SessionKey(
                        name = cleanCourseName(rawName),
                        day = day,
                        startSec = startSec,
                        endSec = endSec.coerceAtMost(12),
                        location = cleanField(locationPart),
                        teacher = cleanField(teacher)
                    )
                    mergedWeeks.getOrPut(key) { sortedSetOf() }.add(zc)
                }
            }
        }

        val courses = mergedWeeks.entries.map { (k, weeksSet) ->
            Course(
                colorIndex = -1,
                name = k.name,
                teacher = k.teacher,
                location = k.location,
                dayOfWeek = k.day,
                startSection = k.startSec,
                endSection = k.endSec,
                weeks = weeksSet.toList().sorted()
            )
        }

        val xn = szaiTerm?.firstNonBlank("XN").orEmpty()
        val xq = szaiTerm?.firstNonBlank("XQ").orEmpty()
        val termLabel = if (xn.isNotBlank()) {
            val nextYear = xn.toIntOrNull()?.plus(1)?.toString().orEmpty()
            val xqText = if (xq == "1") "第一学期" else if (xq == "2") "第二学期" else "第${xq}学期"
            if (nextYear.isNotBlank()) "$xn-${nextYear}学年 $xqText" else "${xn}学年 $xqText"
        } else null

        return ParseResult(
            courses = courses,
            sourceType = "苏农融合服务平台（官方接口直捕）",
            diagnostic = "已从苏州农职院融合门户提取课程。",
            detectedTermName = termLabel,
            detectedStartDate = szaiTerm?.startDate(),
            detectedCurrentWeek = szaiTerm?.optInt("DQZC")?.takeIf { it in 1..25 },
            detectedTotalWeeks = szaiTerm?.optInt("ZZC")?.takeIf { it in 1..25 }
        )
    }

    // =========================================================================
    // 1. JSON PARSERS (金智 Ehall / 正方新教务 / 通用 JSON)
    // =========================================================================

    fun parseJsonText(jsonStr: String): ParseResult {
        val element = try {
            JsonParser.parseString(jsonStr.trim())
        } catch (_: Exception) {
            return ParseResult(emptyList(), "非JSON")
        }

        if (element.isJsonArray) {
            return ParseResult(parseCourseRows(element.asJsonArray), "JSON 课表数据")
        }
        if (!element.isJsonObject) return ParseResult(emptyList(), "非JSON对象")
        val obj = element.asJsonObject

        // The server's current week was only valid at capture time, never on file restore.
        if (obj.optArray("szaiWeeks") != null) {
            return parseFromWebPayload(jsonStr).copy(detectedCurrentWeek = null)
        }

        obj.optArray("kbList")?.let { rows ->
            val courses = parseCourseRows(rows)
            if (courses.isNotEmpty()) {
                val xsxx = obj.optObject("xsxx")
                val term = xsxx?.optString("XNM")?.takeIf { it.isNotBlank() }?.let { xnm ->
                    "${xnm}学年 第${xsxx.optString("XQMMC")}学期"
                }
                return ParseResult(courses, "正方教务系统", detectedTermName = term)
            }
        }

        obj.optObject("datas")?.entrySet()?.forEach { (_, sub) ->
            val rows = when {
                sub.isJsonObject -> sub.asJsonObject.optArray("rows")
                sub.isJsonArray -> sub.asJsonArray
                else -> null
            } ?: return@forEach
            val courses = parseCourseRows(rows)
            if (courses.isNotEmpty()) return ParseResult(courses, "金智融合门户(Ehall)")
        }

        for (arrayKey in listOf("courses", "rows", "data", "list", "result", "kb", "kblist")) {
            val child = obj.get(arrayKey) ?: continue
            if (child.isJsonArray) {
                val courses = parseCourseRows(child.asJsonArray)
                if (courses.isNotEmpty()) {
                    return ParseResult(
                        courses, "JSON 课表数据",
                        detectedTermName = obj.optString("name").takeIf { it.isNotBlank() },
                        detectedStartDate = obj.startDate(),
                        detectedTotalWeeks = obj.optInt("totalWeeks").takeIf { it in 1..25 }
                    )
                }
            } else if (child.isJsonObject) {
                val nested = parseJsonText(child.toString())
                if (nested.courses.isNotEmpty()) return nested
            }
        }
        return ParseResult(emptyList(), "未匹配JSON")
    }

    /** Decode each row independently. The wrapper alone cannot tell Ehall, Zhengfang and backups apart. */
    private fun parseCourseRows(rows: JsonArray): List<Course> = rows.mapNotNull { el ->
        val o = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
        val name = o.firstNonBlank("name", "courseName", "KCM", "KCMC", "kcm", "kcmc", "title")
        val day = parseDayOfWeek(o.firstNonBlank("dayOfWeek", "day", "SKXQ", "XQJ", "skxq", "xqj", "xqjmc", "weekday"))
        if (name.isBlank() || day !in 1..7) return@mapNotNull null

        val sections = o.optArray("sections")?.joinToString(",") { it.asIntOrNull()?.toString().orEmpty() }
            ?: o.firstNonBlank("sections", "jcs", "JCS", "JCDM", "SKJC", "jc", "jcor")
        val sectionRange = parseSectionRange(sections)
        val start = o.firstNonBlank("startSection", "startNode", "KSJC", "ksjc").toIntOrNull()
            ?: sectionRange?.first ?: return@mapNotNull null
        if (start !in 1..12) return@mapNotNull null
        val end = o.firstNonBlank("endSection", "JSJC", "jsjc").toIntOrNull()
            ?: o.optInt("step").takeIf { it > 0 }?.let { start + it - 1 }
            ?: sectionRange?.second ?: start

        val weekArray = o.optArray("weeks")
        val weeks = if (weekArray != null) {
            weekArray.mapNotNull { it.asIntOrNull() }.filter { it in 1..25 }.distinct().sorted()
        } else {
            val skzc = o.firstNonBlank("SKZC", "skzc")
            val text = o.firstNonBlank("weeks", "weeksText", "ZCMC", "ZCD", "zcd", "zcmc", "weekRange")
            // Some Ehall systems provide SKZC as a human-readable range instead of a mask.
            val mask = skzc.takeIf { it.length >= 8 && it.all { bit -> bit == '0' || bit == '1' } }
            WeekParser.parseWeeks(mask ?: text.ifBlank { skzc })
        }
        if (weeks.isEmpty()) return@mapNotNull null

        Course(
            name = cleanCourseName(name),
            teacher = cleanField(o.firstNonBlank("teacher", "SKJS", "JSM", "JSXM", "XM", "skjs", "xm", "jsxm")),
            location = cleanField(o.firstNonBlank("location", "room", "JASMC", "JXDD", "SKDD", "CDMC", "jasmc", "cdmc", "jxdd", "xqmc")),
            dayOfWeek = day,
            startSection = start,
            endSection = end.coerceIn(start, 12),
            weeks = weeks,
            colorIndex = o.optInt("colorIndex", -1).takeIf { it in 0..9 } ?: -1,
            note = o.firstNonBlank("note", "remark"),
            credit = o.firstNonBlank("credit", "XF", "xf")
        )
    }

    // =========================================================================
    // 2. HTML PARSERS (新正方 DOM / 金智 Ehall DOM / 强智 / 老正方 / 通用周课表)
    // =========================================================================

    fun parseHtml(html: String): ParseResult {
        // Check embedded Shuwei TaskActivity inside <script> first
        if (html.contains("TaskActivity(")) {
            val eams = parseShuweiTaskActivity(html)
            if (eams.isNotEmpty()) {
                return ParseResult(eams, "树维教务页面")
            }
        }

        val doc: Document = Jsoup.parse(html)

        // Strategy A: 新正方 DOM (#kbgrid_table_0 or td[id^="1-"]..td[id^="7-"])
        val zfDom = parseNewZhengfangDom(doc)
        if (zfDom.isNotEmpty()) {
            return ParseResult(zfDom, "正方教务网页")
        }

        // Strategy B: 金智 Ehall DOM (.wdkb / [data-skxq] / .mtt_arrange_item)
        val ehallDom = parseEhallDom(doc)
        if (ehallDom.isNotEmpty()) {
            return ParseResult(ehallDom, "金智融合门户网页")
        }

        // Strategy C: 强智 / 老正方 / 青果 / 通用周课表 <table>
        val genericTable = parseGenericTimetableTable(doc)
        if (genericTable.isNotEmpty()) {
            return ParseResult(genericTable, "教务课表网页")
        }

        return ParseResult(emptyList(), "HTML未匹配")
    }

    /** Strategy A: New Zhengfang grid where td id is "<day>-<startSection>" e.g. id="1-1", id="3-5". */
    private fun parseNewZhengfangDom(doc: Document): List<Course> {
        val cells = doc.select("td[id]")
        val courses = mutableListOf<Course>()
        val idPattern = Regex("""^([1-7])-(\d{1,2})$""")

        for (td in cells) {
            val m = idPattern.matchEntire(td.id().trim()) ?: continue
            val day = m.groupValues[1].toInt()
            val startFromId = m.groupValues[2].toInt()
            val blocks = td.select("div.timetable_con")
            if (blocks.isNotEmpty()) {
                for (block in blocks) {
                    val title = block.selectFirst(".title")?.text()?.trim()
                        ?: block.selectFirst("span.title")?.text()?.trim()
                        ?: ""
                    val fullText = extractCleanLines(block)
                    val parsed = parseCourseBlockLines(
                        lines = if (title.isNotBlank() && fullText.firstOrNull() != title) listOf(title) + fullText else fullText,
                        defaultDay = day,
                        defaultStart = startFromId,
                        defaultSpan = td.attr("rowspan").toIntOrNull() ?: 2
                    )
                    courses.addAll(parsed)
                }
            } else {
                val text = td.text().trim()
                if (text.length >= 2) {
                    courses.addAll(
                        parseMultiCourseCell(
                            td = td,
                            day = day,
                            defaultStart = startFromId,
                            defaultSpan = td.attr("rowspan").toIntOrNull() ?: 2
                        )
                    )
                }
            }
        }
        return courses
    }

    /** Strategy B: Ehall WDKB DOM cards with data attributes or .mtt_arrange_item. */
    private fun parseEhallDom(doc: Document): List<Course> {
        val courses = mutableListOf<Course>()
        val attrNodes = doc.select("[data-skxq], [skxq]")
        for (node in attrNodes) {
            val day = parseDayOfWeek(node.attr("data-skxq").ifBlank { node.attr("skxq") })
            val start = node.attr("data-ksjc").ifBlank { node.attr("ksjc") }.toIntOrNull()
            val end = node.attr("data-jsjc").ifBlank { node.attr("jsjc") }.toIntOrNull()
            if (day in 1..7 && start != null) {
                val lines = extractCleanLines(node)
                val weekField = sequenceOf("data-skzc", "skzc", "data-zcmc", "zcmc")
                    .map(node::attr).firstOrNull { it.isNotBlank() }
                courses.addAll(
                    parseCourseBlockLines(
                        lines = lines,
                        defaultDay = day,
                        defaultStart = start,
                        defaultSpan = ((end ?: start) - start + 1).coerceAtLeast(1),
                        weekField = weekField
                    )
                )
            }
        }
        return courses
    }

    /** Strategy C: Universal weekly HTML <table> parser (handles 强智, 老正方, 青果, Ehall tables). */
    private fun parseGenericTimetableTable(doc: Document): List<Course> {
        val tables = doc.select("table")
        var bestCourses = emptyList<Course>()

        for (table in tables) {
            val rows = table.select("tr")
            if (rows.size < 2) continue

            // Locate header row containing 星期一..星期日 or 周一..周日
            var headerRowIndex = -1
            val colToDay = mutableMapOf<Int, Int>()

            for (rIdx in 0 until minOf(rows.size, 4)) {
                val headerCells = rows[rIdx].select("th, td")
                val mapping = mutableMapOf<Int, Int>()
                var colCursor = 0
                for (cell in headerCells) {
                    val colspan = cell.attr("colspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val d = parseWeekdayHeader(cell.text())
                    if (d in 1..7) {
                        mapping[colCursor] = d
                    }
                    colCursor += colspan
                }
                if (mapping.size >= 5) {
                    headerRowIndex = rIdx
                    colToDay.putAll(mapping)
                    break
                }
            }

            if (headerRowIndex < 0) continue

            // Build 2D occupancy grid to handle rowspan & colspan accurately
            val occupied = mutableMapOf<Pair<Int, Int>, Boolean>()
            val tableCourses = mutableListOf<Course>()
            var inferredSectionCursor = 1

            for (rIdx in (headerRowIndex + 1) until rows.size) {
                val row = rows[rIdx]
                val cells = row.select("th, td")
                var col = 0
                var rowStartSection: Int? = null
                var rowSectionSpan = 1

                for (cell in cells) {
                    while (occupied[rIdx to col] == true) {
                        col++
                    }
                    val rowspan = cell.attr("rowspan").toIntOrNull()?.coerceIn(1, 12) ?: 1
                    val colspan = cell.attr("colspan").toIntOrNull()?.coerceIn(1, 32) ?: 1
                    for (dr in 0 until rowspan) {
                        for (dc in 0 until colspan) {
                            occupied[(rIdx + dr) to (col + dc)] = true
                        }
                    }

                    val day = colToDay[col]
                    if (day == null) {
                        // Likely left-side period label column ("第一节", "1-2节", "第一大节", "第1节\n08:10")
                        val secRange = parseSectionLabel(cell.text())
                        if (secRange != null) {
                            rowStartSection = secRange.first
                            rowSectionSpan = (secRange.second - secRange.first + 1).coerceAtLeast(1)
                        }
                    } else {
                        val rawText = cell.text().trim()
                        if (rawText.length >= 2 && rawText != "&nbsp;" && rawText != "-") {
                            val startSec = rowStartSection ?: inferredSectionCursor
                            val span = if (rowspan > 1) rowspan else rowSectionSpan
                            tableCourses.addAll(
                                parseMultiCourseCell(
                                    td = cell,
                                    day = day,
                                    defaultStart = startSec,
                                    defaultSpan = span
                                )
                            )
                        }
                    }
                    col += colspan
                }

                inferredSectionCursor = if (rowStartSection != null) {
                    rowStartSection + rowSectionSpan
                } else {
                    inferredSectionCursor + 1
                }
            }

            if (tableCourses.size > bestCourses.size) {
                bestCourses = tableCourses
            }
        }

        return bestCourses
    }

    private fun parseMultiCourseCell(
        td: Element,
        day: Int,
        defaultStart: Int,
        defaultSpan: Int
    ): List<Course> {
        // 强智 often has `.kbcontent` (detailed) alongside `.kbcontent1` (abbreviated) inside the same <td>!
        val qzDetailed = td.select("div.kbcontent").filterNot { it === td }
        if (qzDetailed.size > 1) {
            return qzDetailed.flatMap { parseMultiCourseCell(it, day, defaultStart, defaultSpan) }
        }
        val targetElement = qzDetailed.firstOrNull() ?: td

        // Split by <hr> or 5+ dashes ("---------------------") used by 强智/老正方 for multiple courses in one cell
        val rawHtml = targetElement.html()
            .replace(Regex("(?i)<hr[^>]*>"), "\n===SPLIT===\n")
            .replace(Regex("-{5,}"), "\n===SPLIT===\n")
            .replace(Regex("(?i)<br\\s*/?>\\s*<br\\s*/?>"), "\n===SPLIT===\n")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(div|p|li)>"), "\n")

        val chunks = rawHtml.split("===SPLIT===")
        val courses = mutableListOf<Course>()

        for (chunk in chunks) {
            val cleanLines = Jsoup.parse(chunk).wholeText()
                .lines()
                .map { it.replace("\u00A0", " ").trim() }
                .filter { it.isNotBlank() && it != "-" && !it.startsWith("调课") }

            if (cleanLines.isEmpty()) continue
            courses.addAll(parseCourseBlockLines(cleanLines, day, defaultStart, defaultSpan))
        }
        return courses
    }

    private const val WEEK_RANGE = """第?\s*\d{1,2}(?:\s*[-~至到—–]\s*\d{1,2})?"""
    private val weekPattern = Regex(
        """(?<!\d)(?:$WEEK_RANGE\s*[,、;]\s*){0,24}$WEEK_RANGE\s*(?:周\s*(?:\([单双]周?\)|[单双])?|[单双]周|\([单双]周?\))"""
    )
    private val sectionInTextPattern =
        Regex("""[(\[]?第?(\d{1,2})(?:\s*[-~至到—–]\s*(\d{1,2}))?节[)\]]?""")

    /**
     * Heuristically extracts course name, teacher, location, weeks, and section override
     * from lines of a single course block inside an academic timetable cell.
     */
    private fun parseCourseBlockLines(
        lines: List<String>,
        defaultDay: Int,
        defaultStart: Int,
        defaultSpan: Int,
        weekField: String? = null
    ): List<Course> {
        if (lines.isEmpty()) return emptyList()

        // Filter out noise icons or pure labels
        val cleaned = lines
            .map { it.trim() }
            .filter { it.isNotBlank() && it !in listOf("课程", "详情", "查看", "调") }
        if (cleaned.isEmpty()) return emptyList()

        val name = cleanCourseName(cleaned[0])
        if (name.length < 2 || name.matches(Regex("^\\d+$"))) return emptyList()

        var teacher = ""
        var location = ""
        val weekParts = mutableListOf<String>()
        var startSec = defaultStart
        var endSec = (defaultStart + defaultSpan - 1).coerceAtLeast(defaultStart)

        for (rawLine in cleaned.drop(1)) {
            val normalized = java.text.Normalizer.normalize(rawLine, java.text.Normalizer.Form.NFKC)
            // Check section override inside text e.g. "(1-2节)" or "[01-02节]"
            sectionInTextPattern.find(normalized)?.let { m ->
                val s = m.groupValues[1].toIntOrNull()
                val e = m.groupValues[2].toIntOrNull() ?: s
                if (s != null && e != null && s in 1..12 && e in s..12) {
                    startSec = s
                    endSec = e
                }
            }

            val line = normalized.replace(sectionInTextPattern, "").trim()
            if (line.isBlank()) continue
            if (line == "单周" || line == "双周") {
                if (weekParts.isEmpty()) weekParts.add(line)
                else weekParts[weekParts.lastIndex] += "($line)"
                continue
            }
            // Explicit prefixed lines (e.g. "教师：张伟", "地点：西园A302", "周次：1-16周")
            when {
                line.startsWith("教师") || line.startsWith("老师") || line.startsWith("任课") -> {
                    teacher = line.substringAfter("：").substringAfter(":").trim()
                    continue
                }
                line.startsWith("地点") || line.startsWith("教室") || line.startsWith("上课地点") -> {
                    location = line.substringAfter("：").substringAfter(":").trim()
                    continue
                }
                line.startsWith("周次") || line.startsWith("上课周") -> {
                    val field = line.substringAfter(":").trim()
                    val expressions = weekPattern.findAll(field).map { it.value }.toList()
                    weekParts.addAll(expressions.ifEmpty { listOf(field) })
                    continue
                }
            }

            // Match week expressions
            val expressions = weekPattern.findAll(line).map { it.value }.toList()
            if (expressions.isNotEmpty()) {
                weekParts.addAll(expressions)
                // Remainder of this line might contain room or teacher (e.g. "1-16周 西园A302")
                val leftover = line.replace(weekPattern, "")
                    .replace(Regex("""周[一二三四五六日天]"""), "")
                    .trim(' ', '/', ',', '、', ';', '(', ')', '[', ']')
                if (leftover.isNotBlank()) {
                    if (looksLikeLocation(leftover) && location.isBlank()) {
                        location = leftover
                    } else if (teacher.isBlank() && leftover.length <= 10) {
                        teacher = leftover
                    }
                }
                continue
            }

            // Classify remaining lines into location vs teacher
            if (looksLikeLocation(line) && location.isBlank()) {
                location = line
            } else if (teacher.isBlank() && looksLikeTeacherName(line)) {
                teacher = line
            } else if (location.isBlank() && line.length <= 24) {
                location = line
            } else if (teacher.isBlank() && line.length <= 16) {
                teacher = line
            }
        }

        return listOf(
            Course(
                colorIndex = -1,
                name = name,
                teacher = cleanField(teacher),
                location = cleanField(location),
                dayOfWeek = defaultDay.coerceIn(1, 7),
                startSection = startSec.coerceIn(1, 12),
                endSection = endSec.coerceIn(startSec.coerceIn(1, 12), 12),
                weeks = WeekParser.parseWeeks(weekField ?: weekParts.joinToString(","))
            )
        )
    }

    // =========================================================================
    // 3. SHUWEI EAMS TaskActivity PARSER
    // =========================================================================

    fun parseShuweiTaskActivity(text: String): List<Course> {
        val result = mutableListOf<Course>()
        // Pattern: new TaskActivity(actTeacherId, actTeacherName, courseId, courseName, roomId, roomName, vaildWeeks, ...)
        val actRegex = Regex(
            """new\s+TaskActivity\s*\([^,]+,\s*"([^"]*)"\s*,[^,]+,\s*"([^"]*)"\s*,[^,]+,\s*"([^"]*)"\s*,\s*"([01]+)"[^)]*\)(.*?)(?=new\s+TaskActivity|table0\.marshalTable|$)""",
            RegexOption.DOT_MATCHES_ALL
        )
        val indexRegex = Regex("""index\s*=\s*(\d+)\s*\*\s*unitCount\s*\+\s*(\d+)""")

        for (m in actRegex.findAll(text)) {
            val teacher = m.groupValues[1].trim()
            val rawName = m.groupValues[2].trim()
            val room = m.groupValues[3].trim()
            val weekBits = m.groupValues[4].trim()
            val tail = m.groupValues[5]

            // EAMS bitstring has a leading dummy '0' at index 0 (week 1 is index 1)
            val normalizedBits = if (weekBits.length > 1 && weekBits.startsWith("0")) weekBits.substring(1) else weekBits
            val weeks = WeekParser.parseWeeks(normalizedBits)

            val dayToSections = mutableMapOf<Int, MutableList<Int>>()
            for (im in indexRegex.findAll(tail)) {
                val day = (im.groupValues[1].toIntOrNull() ?: continue) + 1 // 0-based -> 1..7
                val sec = (im.groupValues[2].toIntOrNull() ?: continue) + 1 // 0-based -> 1..12
                if (day in 1..7 && sec in 1..12) {
                    dayToSections.getOrPut(day) { mutableListOf() }.add(sec)
                }
            }

            for ((day, secs) in dayToSections) {
                val sorted = secs.distinct().sorted()
                var start = sorted.first()
                var prev = sorted.first()
                for (i in 1 until sorted.size) {
                    if (sorted[i] == prev + 1) {
                        prev = sorted[i]
                    } else {
                        result.add(
                            Course(
                                colorIndex = -1,
                                name = cleanCourseName(rawName),
                                teacher = cleanField(teacher),
                                location = cleanField(room),
                                dayOfWeek = day,
                                startSection = start,
                                endSection = prev,
                                weeks = weeks
                            )
                        )
                        start = sorted[i]
                        prev = sorted[i]
                    }
                }
                result.add(
                    Course(
                        colorIndex = -1,
                        name = cleanCourseName(rawName),
                        teacher = cleanField(teacher),
                        location = cleanField(room),
                        dayOfWeek = day,
                        startSection = start,
                        endSection = prev,
                        weeks = weeks
                    )
                )
            }
        }
        return result
    }

    // =========================================================================
    // 4. ICS & CSV / TEXT PARSERS
    // =========================================================================

    private fun parseIcs(text: String, activeStart: String?): ParseResult {
        data class Event(val date: Calendar, val declaredWeek: Int?, val course: Course)

        val events = mutableListOf<Event>()
        val unfolded = text.replace(Regex("""\r?\n[ \t]"""), "")
        for (ev in unfolded.split("BEGIN:VEVENT").drop(1)) {
            val block = ev.substringBefore("END:VEVENT")
            val summary = Regex("""SUMMARY[^:]*:(.*)""").find(block)?.groupValues?.get(1)?.trim() ?: continue
            val location = Regex("""LOCATION[^:]*:(.*)""").find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val desc = Regex("""DESCRIPTION[^:]*:(.*)""").find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val dtStart = Regex("""DTSTART[^:]*:(\d{8})T(\d{4})""").find(block) ?: continue
            val dtEnd = Regex("""DTEND[^:]*:(\d{8})T(\d{4})""").find(block)
            val date = dtStart.groupValues[1]
            val cal = ScheduleDateUtils.parseDate(date.take(4) + "-" + date.substring(4, 6) + "-" + date.takeLast(2))
                ?: continue

            val startHm = dtStart.groupValues[2]
            val endHm = dtEnd?.groupValues?.get(2) ?: startHm
            val startMin = startHm.take(2).toInt() * 60 + startHm.takeLast(2).toInt()
            val endMin = endHm.take(2).toInt() * 60 + endHm.takeLast(2).toInt()

            // Own exports carry the exact teaching week and period, even with custom bell times.
            val week = Regex("""第(\d{1,2})周""").find(desc)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..25 }
            val sections = sectionInTextPattern.find(desc)?.value?.let(::parseSectionRange)
            val startSec = sections?.first ?: approximateSection(startMin)
            val endSec = sections?.second ?: approximateSection((endMin - 20).coerceAtLeast(startMin)).coerceAtLeast(startSec)
            val teacher = Regex("""教师[:：]\s*([^\s\\,]+)""").find(desc)?.groupValues?.get(1).orEmpty()
            val course = Course(
                colorIndex = -1,
                name = cleanCourseName(summary),
                teacher = cleanField(teacher),
                location = cleanField(location),
                dayOfWeek = ScheduleDateUtils.todayDayOfWeek(cal),
                startSection = startSec,
                endSection = endSec,
                weeks = emptyList()
            )
            events.add(Event(cal, week, course))
        }

        val type = "ICS 日历文件"
        val earliest = events.minByOrNull { it.date } ?: return ParseResult(emptyList(), type)
        val explicitStart = events.firstNotNullOfOrNull { event ->
            event.declaredWeek?.let { ScheduleDateUtils.startForCurrentWeek(it, event.date) }
        }
        val compatibleStart = activeStart?.let(ScheduleDateUtils::firstMonday)?.takeIf { start ->
            events.all { ScheduleDateUtils.teachingWeek(start, 25, it.date).inTerm }
        }
        val start = explicitStart ?: compatibleStart ?: ScheduleDateUtils.formatDate(ScheduleDateUtils.toMonday(earliest.date))
        val courses = events.map { event ->
            val week = ScheduleDateUtils.teachingWeek(start, 25, event.date)
            if (!week.inTerm || (event.declaredWeek != null && event.declaredWeek != week.number)) {
                return ParseResult(emptyList(), type, "日历中的课程跨学期或周次与日期不符，请分学期导出后重试。")
            }
            event.course.copy(weeks = listOf(week.number))
        }
        return ParseResult(normalizeAndColorize(courses), type, detectedStartDate = start)
    }

    /**
     * Parses CSV (WakeUp / Excel export) with columns like:
     * 课程名称,星期,开始节数,结束节数,老师,地点,周数
     */
    private fun parseCsvOrLines(text: String): List<Course> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val result = mutableListOf<Course>()

        for ((idx, line) in lines.withIndex()) {
            val cols = splitCsvRow(line)
            if (cols.size < 3) continue
            // Skip header row
            if (idx == 0 && (cols[0] in listOf("课程", "课程名", "课程名称") || cols[0].equals("name", true))) continue

            val name = cleanCourseName(cols[0])
            if (name.isBlank()) continue
            val day = parseDayOfWeek(cols[1])
            if (day !in 1..7) continue

            // Support either (name, day, start, end, teacher, location, weeks) or (name, day, "1-2", location, teacher, weeks)
            val rangeCol = parseSectionRange(cols[2])
            val startSec: Int
            val endSec: Int
            val nextIdx: Int
            if (rangeCol != null && rangeCol.first != rangeCol.second) {
                startSec = rangeCol.first
                endSec = rangeCol.second
                nextIdx = 3
            } else {
                startSec = cols[2].toIntOrNull() ?: continue
                val maybeEnd = cols.getOrNull(3)?.toIntOrNull()
                if (maybeEnd != null && maybeEnd in startSec..12) {
                    endSec = maybeEnd
                    nextIdx = 4
                } else {
                    endSec = startSec
                    nextIdx = 3
                }
            }

            if (startSec !in 1..12) continue
            val teacher = cols.getOrNull(nextIdx).orEmpty()
            val location = cols.getOrNull(nextIdx + 1).orEmpty()
            // Unquoted comma-separated week lists also occur in pasted spreadsheet rows.
            val weeksStr = cols.drop(nextIdx + 2).joinToString(",")

            result.add(
                Course(
                    colorIndex = -1,
                    name = name,
                    teacher = cleanField(teacher),
                    location = cleanField(location),
                    dayOfWeek = day,
                    startSection = startSec,
                    endSection = endSec,
                    weeks = WeekParser.parseWeeks(weeksStr)
                )
            )
        }
        return result
    }

    private fun splitCsvRow(line: String): List<String> {
        if ('\t' in line) return line.split('\t').map { it.trim().trim('"') }
        val result = mutableListOf<String>()
        val value = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val char = line[i++]
            when {
                char == '"' && quoted && line.getOrNull(i) == '"' -> {
                    value.append('"')
                    i++
                }
                char == '"' -> quoted = !quoted
                !quoted && (char == ',' || char == '，') -> {
                    result.add(value.toString().trim())
                    value.clear()
                }
                else -> value.append(char)
            }
        }
        result.add(value.toString().trim())
        return result
    }

    private fun normalizeAndColorize(rawCourses: List<Course>): List<Course> {
        // Rows split over different weeks describe one session only if all its details agree.
        val sessions = rawCourses.filter { it.weeks.isNotEmpty() }
            .groupBy { it.copy(id = "", weeks = emptyList()) }
        // Assign deterministic harmonious colorIndex per course name
        val nameColorMap = mutableMapOf<String, Int>()
        var nextColor = 0
        return sessions.values.map { rows ->
            val course = rows.first()
            val color = if (course.colorIndex in 0..9) {
                nameColorMap.putIfAbsent(course.name, course.colorIndex)
                course.colorIndex
            } else {
                nameColorMap.getOrPut(course.name) {
                    val assigned = nextColor % 10
                    nextColor++
                    assigned
                }
            }
            course.copy(colorIndex = color, weeks = rows.flatMap { it.weeks }.distinct().sorted())
        }.sortedWith(compareBy({ it.dayOfWeek }, { it.startSection }, { it.name }))
    }

    private fun parseDayOfWeek(raw: String): Int {
        val s = raw.trim()
        s.toIntOrNull()?.let { if (it in 1..7) return it }
        return when {
            s.contains("一") || s.equals("Mon", true) || s.equals("Monday", true) -> 1
            s.contains("二") || s.equals("Tue", true) || s.equals("Tuesday", true) -> 2
            s.contains("三") || s.equals("Wed", true) || s.equals("Wednesday", true) -> 3
            s.contains("四") || s.equals("Thu", true) || s.equals("Thursday", true) -> 4
            s.contains("五") || s.equals("Fri", true) || s.equals("Friday", true) -> 5
            s.contains("六") || s.equals("Sat", true) || s.equals("Saturday", true) -> 6
            s.contains("日") || s.contains("天") || s.equals("Sun", true) || s.equals("Sunday", true) -> 7
            else -> 0
        }
    }

    private fun parseWeekdayHeader(raw: String): Int {
        val s = raw.replace(" ", "").trim()
        if (s.length > 10) return 0
        return when {
            s.contains("星期一") || s.contains("周一") || s.equals("一") -> 1
            s.contains("星期二") || s.contains("周二") || s.equals("二") -> 2
            s.contains("星期三") || s.contains("周三") || s.equals("三") -> 3
            s.contains("星期四") || s.contains("周四") || s.equals("四") -> 4
            s.contains("星期五") || s.contains("周五") || s.equals("五") -> 5
            s.contains("星期六") || s.contains("周六") || s.equals("六") -> 6
            s.contains("星期日") || s.contains("星期天") || s.contains("周日") || s.contains("周天") || s.equals("日") -> 7
            else -> 0
        }
    }

    private fun parseSectionRange(raw: String): Pair<Int, Int>? {
        if (raw.isBlank()) return null
        val value = WeekParser.normalize(raw).removeSuffix("节")
        val numbers = when {
            value.length in 4..24 && value.length % 2 == 0 && value.all(Char::isDigit) ->
                value.chunked(2).map { it.toInt() }
            ',' in value -> value.split(',').map { it.toIntOrNull() ?: return null }
            else -> {
                val match = Regex("""(?<!\d)(\d{1,2})(?:-(\d{1,2}))?(?!\d)""").find(value) ?: return null
                val first = match.groupValues[1].toInt()
                listOf(first, match.groupValues[2].toIntOrNull() ?: first)
            }
        }
        if (numbers.any { it !in 1..12 }) return null
        return numbers.min() to numbers.max()
    }

    private fun parseSectionLabel(raw: String): Pair<Int, Int>? {
        val s = raw.trim()
        parseSectionRange(s)?.let { if (it.first != it.second) return it }
        if (s.contains("第一大节") || s.contains("第1大节") || s.contains("一二节") || s.contains("1-2") || s.contains("0102")) return 1 to 2
        if (s.contains("第二大节") || s.contains("第2大节") || s.contains("三四节") || s.contains("3-4") || s.contains("0304")) return 3 to 4
        if (s.contains("第三大节") || s.contains("第3大节") || s.contains("五六节") || s.contains("5-6") || s.contains("0506")) return 5 to 6
        if (s.contains("第四大节") || s.contains("第4大节") || s.contains("七八节") || s.contains("7-8") || s.contains("0708")) return 7 to 8
        if (s.contains("第五大节") || s.contains("第5大节") || s.contains("九十节") || s.contains("9-10") || s.contains("0910")) return 9 to 10
        if (s.contains("11-12") || s.contains("第六大节")) return 11 to 12

        val m = Regex("""第?(\d{1,2})节?""").find(s)
        val n = m?.groupValues?.get(1)?.toIntOrNull()
        if (n != null && n in 1..12) return n to n
        return null
    }

    private fun extractCleanLines(element: Element): List<String> {
        val html = element.html()
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(div|p|li|tr)>"), "\n")
        return Jsoup.parse(html).wholeText()
            .lines()
            .map { it.replace("\u00A0", " ").trim() }
            .filter { it.isNotBlank() }
    }

    private fun looksLikeLocation(text: String): Boolean {
        val keywords = listOf(
            "楼", "室", "馆", "场", "园", "区", "基地", "中心", "机房", "实训", "实验", "阶梯",
            "教学", "综合", "西园", "东山", "相城", "温室", "操场", "田径", "报告厅"
        )
        return keywords.any { text.contains(it) } || Regex("""[A-Za-z]-?\d{3}""").containsMatchIn(text)
    }

    private fun looksLikeTeacherName(text: String): Boolean {
        val clean = text.replace(Regex("""[\(\[（].*?[\)\]）]"""), "").trim()
        if (clean.length in 2..4 && clean.all { it in '\u4e00'..'\u9fa5' }) return true
        if (clean.contains("老师") || clean.contains("教授") || clean.contains("讲师")) return true
        return false
    }

    private fun cleanCourseName(raw: String): String {
        return raw.trim()
            .removePrefix("★")
            .removePrefix("☆")
            .removePrefix("◆")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun cleanField(raw: String): String {
        return raw.trim()
            .replace(Regex("""^(教师|老师|地点|教室|上课地点)[:：]\s*"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun approximateSection(minutes: Int): Int {
        val starts = listOf(490, 545, 610, 665, 810, 865, 925, 980, 1110, 1160, 1215, 1265)
        var bestIdx = 0
        var bestDiff = Int.MAX_VALUE
        for (i in starts.indices) {
            val diff = abs(minutes - starts[i])
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = i
            }
        }
        return bestIdx + 1
    }

    private fun buildFriendlyDiagnostic(
        title: String,
        url: String,
        tableCount: Int,
        frameCount: Int
    ): String {
        val lowerUrl = url.lowercase()
        return when {
            lowerUrl.contains("authserver") || lowerUrl.contains("login") || title.contains("登录") || title.contains("认证") ->
                "当前页面仍是统一身份认证/登录页，请先完成登录后进入「我的课表」页面，再点击下方“识别当前页课表”。"
            tableCount == 0 && frameCount == 0 ->
                "当前页面未发现课表表格或教务接口数据。请确认已打开「我的课表」页面；如果手机版页面未展示周课表，请先点底部“电脑版”刷新后再试。"
            else ->
                "已扫描当前页面（发现 $tableCount 个表格、$frameCount 个内嵌窗口），暂未匹配到标准课表结构。建议切换至“学期周课表”视图或点击底部“电脑版”后再试。"
        }
    }

    private fun JsonObject.startDate(): String? {
        val value = firstNonBlank("semesterStartDate", "XQKSRQ").substringBefore(" ").substringBefore("T")
        val date = if (value.length == 8 && value.all(Char::isDigit)) {
            value.take(4) + "-" + value.substring(4, 6) + "-" + value.takeLast(2)
        } else value.replace('/', '-')
        return ScheduleDateUtils.parseDate(date)?.let(ScheduleDateUtils::formatDate)
    }

    private fun JsonObject.optArray(key: String): JsonArray? =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun JsonObject.optString(key: String): String {
        val el = get(key) ?: return ""
        return if (el.isJsonPrimitive) el.asString else ""
    }

    private fun JsonObject.optInt(key: String, default: Int = 0): Int {
        return get(key)?.asIntOrNull() ?: default
    }

    private fun JsonObject.optObject(key: String): JsonObject? {
        val el = get(key) ?: return null
        return if (el.isJsonObject) el.asJsonObject else null
    }

    private fun JsonObject.firstNonBlank(vararg keys: String): String {
        for (k in keys) {
            val v = optString(k).trim()
            if (v.isNotBlank() && v != "null") return v
        }
        return ""
    }

    private fun JsonElement.asIntOrNull(): Int? {
        return try {
            if (isJsonNull) null else asInt
        } catch (_: Exception) {
            try { asString.toIntOrNull() } catch (_: Exception) { null }
        }
    }
}
