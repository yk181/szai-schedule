package cn.edu.szai.schedule.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import cn.edu.szai.schedule.MainActivity
import cn.edu.szai.schedule.R
import cn.edu.szai.schedule.data.ScheduleRepository
import cn.edu.szai.schedule.model.ScheduleDateUtils

class TodayScheduleWidgetProvider : AppWidgetProvider() {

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
        if (intent.action == ACTION_WIDGET_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayScheduleWidgetProvider::class.java))
            onUpdate(context, manager, ids)
        }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "cn.edu.szai.schedule.ACTION_WIDGET_REFRESH"

        fun requestUpdate(context: Context) {
            val intent = Intent(context, TodayScheduleWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_REFRESH
            }
            context.sendBroadcast(intent)
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_today_schedule)

            // Open app on tap
            val launchIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            val repo = ScheduleRepository(context)
            val state = repo.loadState()
            val settings = repo.loadSettings()
            val table = state.schedules.firstOrNull { it.id == state.activeScheduleId } ?: state.schedules.first()

            val currentWeek = ScheduleDateUtils.calculateCurrentWeek(table.semesterStartDate, table.totalWeeks)
            val todayDow = ScheduleDateUtils.todayDayOfWeek()
            val todayLabel = ScheduleDateUtils.dayOfWeekShortLabel(todayDow)

            views.setTextViewText(R.id.widget_title, "苏农课表 · $todayLabel")
            views.setTextViewText(R.id.widget_week_badge, "第${currentWeek}周")

            val todayCourses = table.courses
                .filter { it.dayOfWeek == todayDow && it.isInWeek(currentWeek) }
                .sortedBy { it.startSection }
                .take(3)

            val slots = listOf(
                Triple(R.id.widget_item_1, R.id.widget_item_1_name, R.id.widget_item_1_meta),
                Triple(R.id.widget_item_2, R.id.widget_item_2_name, R.id.widget_item_2_meta),
                Triple(R.id.widget_item_3, R.id.widget_item_3_name, R.id.widget_item_3_meta)
            )

            if (todayCourses.isEmpty()) {
                views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                slots.forEach { (containerId, _, _) -> views.setViewVisibility(containerId, View.GONE) }
            } else {
                views.setViewVisibility(R.id.widget_empty, View.GONE)
                slots.forEachIndexed { idx, (containerId, nameId, metaId) ->
                    val course = todayCourses.getOrNull(idx)
                    if (course != null) {
                        views.setViewVisibility(containerId, View.VISIBLE)
                        views.setTextViewText(nameId, course.name)
                        val startTime = settings.periodTimes.firstOrNull { it.section == course.startSection }?.startTime
                            ?: "第${course.startSection}节"
                        val room = if (course.location.isNotBlank()) " · ${course.location}" else ""
                        views.setTextViewText(metaId, "$startTime$room")
                    } else {
                        views.setViewVisibility(containerId, View.GONE)
                    }
                }
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
