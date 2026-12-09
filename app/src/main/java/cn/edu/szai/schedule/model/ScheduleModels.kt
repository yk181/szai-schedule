package cn.edu.szai.schedule.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class ImportMode {
    REPLACE_CURRENT,
    MERGE_CURRENT,
    CREATE_NEW
}

data class Course(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val teacher: String = "",
    val location: String = "",
    val dayOfWeek: Int, // 1 = 周一 .. 7 = 周日
    val startSection: Int, // 1..12
    val endSection: Int,   // 1..12
    val weeks: List<Int> = (1..16).toList(),
    val colorIndex: Int = 0,
    val note: String = "",
    val credit: String = ""
) {
    fun isInWeek(week: Int): Boolean = weeks.contains(week)
    fun spanCount(): Int = (endSection - startSection + 1).coerceAtLeast(1)
}

data class PeriodTime(
    val section: Int,
    val startTime: String, // "HH:mm"
    val endTime: String    // "HH:mm"
) {
    fun startMinutes(): Int = parseMinutes(startTime)
    fun endMinutes(): Int = parseMinutes(endTime)

    companion object {
        fun parseMinutes(hhmm: String): Int {
            val parts = hhmm.trim().split(":")
            if (parts.size != 2) return 0
            val h = parts[0].toIntOrNull() ?: 0
            val m = parts[1].toIntOrNull() ?: 0
            return h * 60 + m
        }
    }
}

data class ScheduleTable(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val semesterStartDate: String, // "yyyy-MM-dd", Monday of Week 1
    val totalWeeks: Int = 20,
    val courses: List<Course> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class CountdownEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val targetDate: String, // "yyyy-MM-dd"
    val location: String = "",
    val note: String = "",
    val colorIndex: Int = 0
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val showWeekend: Boolean = true,
    val showNonCurrentWeek: Boolean = true,
    val dailySections: Int = 12,
    val periodTimes: List<PeriodTime> = DefaultSzaiData.defaultPeriodTimes(),
    val customPortalUrl: String = "",
    val schoolName: String = "苏州农业职业技术学院",
    val campusName: String = "西园校区",
    val updateFeedUrl: String = "github:yk181/szai-schedule",
    val autoCheckUpdate: Boolean = true,
    val ignoredVersionCode: Int = 0,
    // Class Reminder Settings
    val reminderEnabled: Boolean = false,
    val reminderLeadMinutes: Int = 15,
    val reminderOnlyFirstClass: Boolean = false,
    // Liquid Glass Wallpaper Settings
    val backgroundImagePath: String = "",
    val backgroundBlurDp: Float = 8f,
    val backgroundScrimAlpha: Float = 0.28f,
    val courseCardAlpha: Float = 0.92f,
    // Tactile Haptic Feedback
    val hapticFeedbackEnabled: Boolean = true
)

data class PortalPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val badge: String,
    val accentHex: Long
)

data class ParseResult(
    val courses: List<Course>,
    val sourceType: String,
    val diagnostic: String = "",
    val detectedTermName: String? = null,
    val detectedStartDate: String? = null
)

object ScheduleDateUtils {
    private fun newDateFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)

    fun formatDate(cal: Calendar): String = newDateFormat().format(cal.time)

    fun parseDate(dateStr: String): Calendar? {
        return try {
            val d: Date = newDateFormat().parse(dateStr) ?: return null
            Calendar.getInstance().apply {
                time = d
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Returns Monday 00:00 of the week containing [cal]. */
    fun toMonday(cal: Calendar): Calendar {
        val c = cal.clone() as Calendar
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        val dow = c.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2 .. Sat=7
        val diff = if (dow == Calendar.SUNDAY) -6 else Calendar.MONDAY - dow
        c.add(Calendar.DAY_OF_MONTH, diff)
        return c
    }

    /** Returns a sensible Monday start date for the current academic semester. */
    fun defaultTermStartMonday(): String {
        val now = Calendar.getInstance()
        val year = now.get(Calendar.YEAR)
        val month = now.get(Calendar.MONTH) + 1 // 1..12
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            when {
                month >= 9 -> {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, Calendar.SEPTEMBER)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                month == 1 -> {
                    set(Calendar.YEAR, year - 1)
                    set(Calendar.MONTH, Calendar.SEPTEMBER)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                else -> {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, Calendar.MARCH)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
            }
        }
        return formatDate(toMonday(target))
    }

    /** Calculates current week number (1-based) relative to [semesterStartDate]. */
    fun calculateCurrentWeek(semesterStartDate: String, totalWeeks: Int): Int {
        val start = parseDate(semesterStartDate)?.let { toMonday(it) } ?: return 1
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMillis = today.timeInMillis - start.timeInMillis
        val diffDays = (diffMillis / (24L * 60L * 60L * 1000L)).toInt()
        val rawWeek = if (diffDays < 0) 1 else (diffDays / 7) + 1
        return rawWeek.coerceIn(1, totalWeeks.coerceAtLeast(1))
    }

    /** Returns Calendar for a specific [week] (1-based) and [dayOfWeek] (1=Mon..7=Sun). */
    fun dateForWeekAndDay(semesterStartDate: String, week: Int, dayOfWeek: Int): Calendar {
        val start = parseDate(semesterStartDate)?.let { toMonday(it) }
            ?: toMonday(Calendar.getInstance())
        start.add(Calendar.DAY_OF_MONTH, (week - 1) * 7 + (dayOfWeek - 1))
        return start
    }

    /** Returns 1=Mon .. 7=Sun for today. */
    fun todayDayOfWeek(): Int {
        val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        return if (dow == Calendar.SUNDAY) 7 else dow - 1
    }

    fun isSameDay(a: Calendar, b: Calendar): Boolean {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }

    fun dayOfWeekShortLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> "周一"
    }

    fun dayOfWeekFullLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "星期一"
        2 -> "星期二"
        3 -> "星期三"
        4 -> "星期四"
        5 -> "星期五"
        6 -> "星期六"
        7 -> "星期日"
        else -> "星期一"
    }

    fun currentMinutesOfDay(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    /** Days remaining from today (00:00) to [targetDateStr] ("yyyy-MM-dd"). Negative if past. */
    fun daysUntil(targetDateStr: String): Int {
        val target = parseDate(targetDateStr) ?: return 0
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diff = target.timeInMillis - today.timeInMillis
        return (diff / (24L * 60L * 60L * 1000L)).toInt()
    }
}

object DefaultSzaiData {
    val szaiPortals: List<PortalPreset> = listOf(
        PortalPreset(
            id = "wdkb_direct",
            title = "一键直达 · 我的课表",
            subtitle = "统一身份认证登录后直接进入苏农「我的课表」页面",
            url = "https://ehall.szai.edu.cn/jwapp/sys/wdkb/*default/index.do",
            badge = "最推荐",
            accentHex = 0xFF007AFF
        ),
        PortalPreset(
            id = "ehall",
            title = "苏农融合服务平台 (登录直达)",
            subtitle = "直达统一身份认证登录，进入融合门户后即可自动抓取全学期课表",
            url = "https://ehall.szai.edu.cn/login?service=https://ehall.szai.edu.cn/new/indexszai.html",
            badge = "融合门户",
            accentHex = 0xFF34C759
        ),
        PortalPreset(
            id = "ehallapp_wdkb",
            title = "苏农课表备用线路 (ehallapp)",
            subtitle = "融合平台课表应用备用节点，主线路拥堵时可切换",
            url = "https://ehallapp.szai.edu.cn/jwapp/sys/wdkb/*default/index.do",
            badge = "备用",
            accentHex = 0xFF5856D6
        ),
        PortalPreset(
            id = "vpn",
            title = "校外远程接入 (官方 VPN)",
            subtitle = "不在校园网时通过学校官方 vpn.szai.edu.cn 访问校内系统",
            url = "https://vpn.szai.edu.cn",
            badge = "校外",
            accentHex = 0xFFAF52DE
        ),
        PortalPreset(
            id = "portal_home",
            title = "苏州农职院官网",
            subtitle = "访问学校官方网站主页查阅校历、教务通知与各类入口",
            url = "https://www.szai.edu.cn/",
            badge = "官网",
            accentHex = 0xFFFF9500
        )
    )

    /** Standard Jiangsu vocational college 12-section timetable (08:10 start). */
    fun defaultPeriodTimes(): List<PeriodTime> = listOf(
        PeriodTime(1, "08:10", "08:55"),
        PeriodTime(2, "09:05", "09:50"),
        PeriodTime(3, "10:10", "10:55"),
        PeriodTime(4, "11:05", "11:50"),
        PeriodTime(5, "13:30", "14:15"),
        PeriodTime(6, "14:25", "15:10"),
        PeriodTime(7, "15:25", "16:10"),
        PeriodTime(8, "16:20", "17:05"),
        PeriodTime(9, "18:30", "19:15"),
        PeriodTime(10, "19:20", "20:05"),
        PeriodTime(11, "20:15", "21:00"),
        PeriodTime(12, "21:05", "21:50")
    )

    /** 08:00 early start preset. */
    fun earlyEightPeriodTimes(): List<PeriodTime> = listOf(
        PeriodTime(1, "08:00", "08:45"),
        PeriodTime(2, "08:55", "09:40"),
        PeriodTime(3, "10:00", "10:45"),
        PeriodTime(4, "10:55", "11:40"),
        PeriodTime(5, "13:30", "14:15"),
        PeriodTime(6, "14:25", "15:10"),
        PeriodTime(7, "15:20", "16:05"),
        PeriodTime(8, "16:15", "17:00"),
        PeriodTime(9, "18:30", "19:15"),
        PeriodTime(10, "19:20", "20:05"),
        PeriodTime(11, "20:15", "21:00"),
        PeriodTime(12, "21:05", "21:50")
    )

    /** 08:20 winter/relaxed start preset. */
    fun winterPeriodTimes(): List<PeriodTime> = listOf(
        PeriodTime(1, "08:20", "09:05"),
        PeriodTime(2, "09:15", "10:00"),
        PeriodTime(3, "10:20", "11:05"),
        PeriodTime(4, "11:15", "12:00"),
        PeriodTime(5, "13:30", "14:15"),
        PeriodTime(6, "14:25", "15:10"),
        PeriodTime(7, "15:25", "16:10"),
        PeriodTime(8, "16:20", "17:05"),
        PeriodTime(9, "18:30", "19:15"),
        PeriodTime(10, "19:20", "20:05"),
        PeriodTime(11, "20:15", "21:00"),
        PeriodTime(12, "21:05", "21:50")
    )

    fun defaultCountdowns(): List<CountdownEvent> {
        val c1 = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 14) }
        val c2 = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 32) }
        return listOf(
            CountdownEvent(
                title = "全国大学英语四六级",
                targetDate = ScheduleDateUtils.formatDate(c1),
                location = "西园教学楼考场",
                note = "请提前准备准考证、身份证及2B铅笔",
                colorIndex = 0
            ),
            CountdownEvent(
                title = "本学期期末考试周",
                targetDate = ScheduleDateUtils.formatDate(c2),
                location = "各专业教学楼",
                note = "提前复习核心专业课与实训报告",
                colorIndex = 2
            )
        )
    }

    fun createSzaiDemoSchedule(): ScheduleTable {
        val startDate = ScheduleDateUtils.defaultTermStartMonday()
        val courses = listOf(
            Course(
                name = "现代园艺设施与环境调控",
                teacher = "陈明远",
                location = "西园教学楼 A302",
                dayOfWeek = 1,
                startSection = 1,
                endSection = 2,
                weeks = (1..16).toList(),
                colorIndex = 1,
                credit = "3.0"
            ),
            Course(
                name = "大学英语（高职进阶）",
                teacher = "周婉清",
                location = "博雅楼 B205",
                dayOfWeek = 1,
                startSection = 3,
                endSection = 4,
                weeks = (1..16).toList(),
                colorIndex = 0,
                credit = "2.5"
            ),
            Course(
                name = "园林规划与CAD制图实训",
                teacher = "林建国",
                location = "园林实训中心 401",
                dayOfWeek = 1,
                startSection = 5,
                endSection = 6,
                weeks = (1..16).toList(),
                colorIndex = 2,
                credit = "4.0"
            ),
            Course(
                name = "植物生理与生物化学",
                teacher = "苏静娴",
                location = "农科实验楼 208",
                dayOfWeek = 2,
                startSection = 1,
                endSection = 2,
                weeks = (1..16).toList(),
                colorIndex = 8,
                credit = "3.0"
            ),
            Course(
                name = "高等应用数学",
                teacher = "陆志强",
                location = "西园教学楼 B104",
                dayOfWeek = 2,
                startSection = 3,
                endSection = 4,
                weeks = (1..16).toList(),
                colorIndex = 7,
                credit = "3.0"
            ),
            Course(
                name = "智慧农业物联网导论",
                teacher = "赵子轩",
                location = "信息实训楼 305",
                dayOfWeek = 2,
                startSection = 7,
                endSection = 8,
                weeks = (1..15 step 2).toList(),
                colorIndex = 5,
                note = "单周实验课，请携带校园卡签到",
                credit = "2.0"
            ),
            Course(
                name = "园林规划与CAD制图实训",
                teacher = "林建国",
                location = "园林实训中心 401",
                dayOfWeek = 3,
                startSection = 1,
                endSection = 2,
                weeks = (1..16).toList(),
                colorIndex = 2,
                credit = "4.0"
            ),
            Course(
                name = "体育与健康（太极/羽毛球）",
                teacher = "吴浩然",
                location = "西园体育馆",
                dayOfWeek = 3,
                startSection = 5,
                endSection = 6,
                weeks = (1..16).toList(),
                colorIndex = 4,
                credit = "1.5"
            ),
            Course(
                name = "江南园林美学赏析",
                teacher = "顾晓梅",
                location = "综合楼阶梯教室 102",
                dayOfWeek = 3,
                startSection = 9,
                endSection = 10,
                weeks = (2..16).toList(),
                colorIndex = 3,
                note = "校级人文公选课",
                credit = "1.5"
            ),
            Course(
                name = "现代园艺设施与环境调控",
                teacher = "陈明远",
                location = "智能温室实训基地",
                dayOfWeek = 4,
                startSection = 3,
                endSection = 4,
                weeks = (1..16).toList(),
                colorIndex = 1,
                credit = "3.0"
            ),
            Course(
                name = "农产品电商运营实务",
                teacher = "沈嘉怡",
                location = "经管实训楼 503",
                dayOfWeek = 4,
                startSection = 5,
                endSection = 6,
                weeks = (1..16).toList(),
                colorIndex = 6,
                credit = "2.5"
            ),
            Course(
                name = "思想道德与法治",
                teacher = "徐德明",
                location = "博雅楼 A101",
                dayOfWeek = 5,
                startSection = 1,
                endSection = 2,
                weeks = (1..16).toList(),
                colorIndex = 9,
                credit = "2.0"
            ),
            Course(
                name = "大学生创新创业基础",
                teacher = "许文博",
                location = "西园教学楼 C203",
                dayOfWeek = 5,
                startSection = 5,
                endSection = 6,
                weeks = (2..16 step 2).toList(),
                colorIndex = 3,
                note = "双周授课",
                credit = "1.5"
            )
        )
        return ScheduleTable(
            name = "苏州农职院 · 示例课表",
            semesterStartDate = startDate,
            totalWeeks = 20,
            courses = courses
        )
    }
}
