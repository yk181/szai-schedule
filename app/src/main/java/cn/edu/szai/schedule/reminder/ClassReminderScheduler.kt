package cn.edu.szai.schedule.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import cn.edu.szai.schedule.MainActivity
import cn.edu.szai.schedule.R
import cn.edu.szai.schedule.data.ScheduleRepository
import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.PeriodTime
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.model.ScheduleTable
import java.util.Calendar

data class ScheduledClassAlarm(
    val triggerAtMillis: Long,
    val course: Course,
    val startTime: String,
    val endTime: String,
    val leadMinutes: Int
)

object ClassReminderScheduler {

    const val CHANNEL_ID = "szai_class_reminders"
    const val ACTION_CLASS_REMINDER = "cn.edu.szai.schedule.ACTION_CLASS_REMINDER"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_CONTENT = "extra_content"
    const val EXTRA_SUBTEXT = "extra_subtext"
    private const val REQUEST_CODE_ALARM = 4201

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "上课前提醒",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "苏州农业职业技术学院课程开始前准时提醒"
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /** Pure logic: finds the earliest upcoming class reminder in the next 14 days after [nowMillis]. */
    fun findNextReminder(
        table: ScheduleTable,
        settings: AppSettings,
        nowMillis: Long = System.currentTimeMillis()
    ): ScheduledClassAlarm? {
        if (table.courses.isEmpty()) return null
        val startCal = ScheduleDateUtils.parseDate(table.semesterStartDate)
            ?.let { ScheduleDateUtils.toMonday(it) } ?: return null
        val leadMin = settings.reminderLeadMinutes.coerceIn(5, 60)

        var best: ScheduledClassAlarm? = null
        val dayCursor = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (dayOffset in 0..13) {
            val checkDay = (dayCursor.clone() as Calendar).apply {
                add(Calendar.DAY_OF_MONTH, dayOffset)
            }
            val diffDays = ((checkDay.timeInMillis - startCal.timeInMillis) / (24L * 60L * 60L * 1000L)).toInt()
            if (diffDays < 0) continue
            val week = (diffDays / 7) + 1
            if (week !in 1..table.totalWeeks) continue
            val dow = checkDay.get(Calendar.DAY_OF_WEEK).let { if (it == Calendar.SUNDAY) 7 else it - 1 }

            val dayCourses = table.courses
                .filter { it.dayOfWeek == dow && it.isInWeek(week) }
                .sortedBy { it.startSection }
            if (dayCourses.isEmpty()) continue

            val candidates = if (settings.reminderOnlyFirstClass) listOf(dayCourses.first()) else dayCourses
            for (course in candidates) {
                val startPeriod = settings.periodTimes.firstOrNull { it.section == course.startSection } ?: continue
                val endPeriod = settings.periodTimes.firstOrNull { it.section == course.endSection } ?: startPeriod
                val startMins = PeriodTime.parseMinutes(startPeriod.startTime)
                val classStartCal = (checkDay.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, startMins / 60)
                    set(Calendar.MINUTE, startMins % 60)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val triggerMillis = classStartCal.timeInMillis - leadMin * 60_000L
                if (triggerMillis > nowMillis + 10_000L) {
                    val alarm = ScheduledClassAlarm(
                        triggerAtMillis = triggerMillis,
                        course = course,
                        startTime = startPeriod.startTime,
                        endTime = endPeriod.endTime,
                        leadMinutes = leadMin
                    )
                    if (best == null || alarm.triggerAtMillis < best.triggerAtMillis) {
                        best = alarm
                    }
                    break
                }
            }
            if (best != null) break
        }
        return best
    }

    fun rescheduleNextReminder(context: Context): ScheduledClassAlarm? {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelExisting(context, alarmManager)

        val repo = ScheduleRepository(context)
        val settings = repo.loadSettings()
        if (!settings.reminderEnabled) return null

        val state = repo.loadState()
        val active = state.schedules.firstOrNull { it.id == state.activeScheduleId }
            ?: state.schedules.firstOrNull() ?: return null

        val next = findNextReminder(active, settings) ?: return null
        ensureNotificationChannel(context)

        val title = "${next.leadMinutes} 分钟后上课 · ${next.course.name}"
        val room = next.course.location.ifBlank { "查看教室" }
        val teacher = if (next.course.teacher.isNotBlank()) " · ${next.course.teacher}" else ""
        val content = "$room · ${next.startTime}-${next.endTime}$teacher"
        val subText = "第${next.course.startSection}-${next.course.endSection}节"

        val intent = Intent(context, ClassReminderReceiver::class.java).apply {
            action = ACTION_CLASS_REMINDER
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_CONTENT, content)
            putExtra(EXTRA_SUBTEXT, subText)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.triggerAtMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.triggerAtMillis, pi)
        }
        return next
    }

    fun cancelReminder(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelExisting(context, alarmManager)
    }

    private fun cancelExisting(context: Context, alarmManager: AlarmManager) {
        val intent = Intent(context, ClassReminderReceiver::class.java).apply {
            action = ACTION_CLASS_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_ALARM,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun showNotification(
        context: Context,
        title: String,
        content: String,
        subText: String = "苏农课表"
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureNotificationChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            4202,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val largeIcon = try {
            BitmapFactory.decodeResource(context.resources, R.drawable.ic_szai_emblem)
        } catch (_: Exception) {
            null
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_szai_emblem)
            .setLargeIcon(largeIcon)
            .setContentTitle(title)
            .setContentText(content)
            .setSubText(subText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()

        nm.notify((System.currentTimeMillis() % 100000).toInt(), notification)
        return true
    }

    fun sendTestNotification(context: Context): Boolean {
        return showNotification(
            context = context,
            title = "15 分钟后上课 · 现代园艺设施与环境调控",
            content = "西园教学楼 A302 · 08:10-09:50 · 陈明远（测试提醒）",
            subText = "苏农课表提醒已就绪"
        )
    }
}
