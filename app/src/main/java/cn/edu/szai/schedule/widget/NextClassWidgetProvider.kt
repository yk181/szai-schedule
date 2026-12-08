package cn.edu.szai.schedule.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import cn.edu.szai.schedule.MainActivity
import cn.edu.szai.schedule.R
import cn.edu.szai.schedule.data.ScheduleRepository
import cn.edu.szai.schedule.model.ScheduleDateUtils

class NextClassWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == TodayScheduleWidgetProvider.ACTION_WIDGET_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NextClassWidgetProvider::class.java))
            onUpdate(context, manager, ids)
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            val intent = Intent(context, NextClassWidgetProvider::class.java).apply {
                action = TodayScheduleWidgetProvider.ACTION_WIDGET_REFRESH
            }
            context.sendBroadcast(intent)
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_next_class)
            val pi = PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.next_widget_root, pi)

            val repo = ScheduleRepository(context)
            val state = repo.loadState()
            val settings = repo.loadSettings()
            val table = state.schedules.firstOrNull { it.id == state.activeScheduleId } ?: state.schedules.first()
            val curWeek = ScheduleDateUtils.calculateCurrentWeek(table.semesterStartDate, table.totalWeeks)
            val todayDow = ScheduleDateUtils.todayDayOfWeek()
            val nowMin = ScheduleDateUtils.currentMinutesOfDay()

            val todayCourses = table.courses
                .filter { it.dayOfWeek == todayDow && it.isInWeek(curWeek) }
                .sortedBy { it.startSection }

            val ongoing = todayCourses.firstOrNull { c ->
                val s = settings.periodTimes.firstOrNull { it.section == c.startSection }?.startMinutes() ?: 0
                val e = settings.periodTimes.firstOrNull { it.section == c.endSection }?.endMinutes() ?: 0
                nowMin in s..e
            }
            val next = ongoing ?: todayCourses.firstOrNull { c ->
                val s = settings.periodTimes.firstOrNull { it.section == c.startSection }?.startMinutes() ?: 0
                s > nowMin
            }

            if (next != null) {
                val startP = settings.periodTimes.firstOrNull { it.section == next.startSection }
                val endP = settings.periodTimes.firstOrNull { it.section == next.endSection }
                val statusText = if (ongoing != null) {
                    val rem = ((endP?.endMinutes() ?: nowMin) - nowMin).coerceAtLeast(1)
                    "上课中 · 剩${rem}分"
                } else {
                    val diff = ((startP?.startMinutes() ?: nowMin) - nowMin).coerceAtLeast(1)
                    if (diff >= 60) "${diff / 60}小时${diff % 60}分后" else "${diff}分钟后"
                }
                views.setTextViewText(R.id.next_widget_status, statusText)
                views.setTextViewText(R.id.next_widget_course, next.name)
                views.setTextViewText(
                    R.id.next_widget_time,
                    "${startP?.startTime ?: "第${next.startSection}节"} - ${endP?.endTime ?: "第${next.endSection}节"}"
                )
                views.setTextViewText(
                    R.id.next_widget_location,
                    next.location.ifBlank { settings.schoolName }
                )
            } else {
                views.setTextViewText(R.id.next_widget_status, "第${curWeek}周 · ${ScheduleDateUtils.dayOfWeekShortLabel(todayDow)}")
                views.setTextViewText(
                    R.id.next_widget_course,
                    if (todayCourses.isEmpty()) "今日无排课" else "今日课程已结束"
                )
                views.setTextViewText(R.id.next_widget_time, "享受课余时光")
                views.setTextViewText(R.id.next_widget_location, settings.schoolName)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
