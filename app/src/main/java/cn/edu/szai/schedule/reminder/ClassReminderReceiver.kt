package cn.edu.szai.schedule.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cn.edu.szai.schedule.widget.NextClassWidgetProvider
import cn.edu.szai.schedule.widget.TodayScheduleWidgetProvider

class ClassReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(ClassReminderScheduler.EXTRA_TITLE) ?: "即将上课"
        val content = intent.getStringExtra(ClassReminderScheduler.EXTRA_CONTENT) ?: "请提前前往教室准备上课"
        val subText = intent.getStringExtra(ClassReminderScheduler.EXTRA_SUBTEXT) ?: "苏农课表"

        ClassReminderScheduler.showNotification(context, title, content, subText)
        // Automatically chain the next upcoming class alarm
        ClassReminderScheduler.rescheduleNextReminder(context)
        TodayScheduleWidgetProvider.requestUpdate(context)
        NextClassWidgetProvider.requestUpdate(context)
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ClassReminderScheduler.rescheduleNextReminder(context)
        TodayScheduleWidgetProvider.requestUpdate(context)
        NextClassWidgetProvider.requestUpdate(context)
    }
}
