package cn.edu.szai.schedule.viewmodel

import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.CountdownEvent
import cn.edu.szai.schedule.model.DefaultSzaiData
import cn.edu.szai.schedule.model.ParseResult
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.model.ScheduleTable
import cn.edu.szai.schedule.model.weekOn
import cn.edu.szai.schedule.update.AppUpdateInfo
import java.io.File
import java.util.Calendar

enum class MainTab {
    SCHEDULE, IMPORT, SETTINGS
}

enum class ScheduleViewMode {
    WEEK, TODAY
}

sealed class UpdateDownloadState {
    data object Idle : UpdateDownloadState()
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : UpdateDownloadState() {
        val progress: Float
            get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState()
    data class Failed(val message: String) : UpdateDownloadState()
}

data class UpdateUiState(
    val isChecking: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val statusText: String = "",
    val downloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    val needsInstallPermissionForFile: File? = null
)

data class ScheduleUiState(
    val activeTab: MainTab = MainTab.SCHEDULE,
    val viewMode: ScheduleViewMode = ScheduleViewMode.WEEK,
    val schedules: List<ScheduleTable> = emptyList(),
    val activeScheduleId: String = "",
    val selectedWeek: Int = 1,
    val currentWeek: Int = 1,
    val isInTerm: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val countdowns: List<CountdownEvent> = emptyList(),
    val currentMinutesOfDay: Int = ScheduleDateUtils.currentMinutesOfDay(),
    val todayDayOfWeek: Int = ScheduleDateUtils.todayDayOfWeek(),
    val pendingImport: ParseResult? = null,
    val updateState: UpdateUiState = UpdateUiState(),
    val toastMessage: String? = null
) {
    val activeSchedule: ScheduleTable
        get() = schedules.firstOrNull { it.id == activeScheduleId }
            ?: schedules.firstOrNull()
            ?: DefaultSzaiData.createSzaiDemoSchedule()
}

/** A single snapshot keeps the selected page, current week and today's date consistent. */
internal fun ScheduleUiState.syncCalendar(
    now: Calendar = Calendar.getInstance(),
    jumpToCurrent: Boolean = false
): ScheduleUiState {
    val week = activeSchedule.weekOn(now)
    val follow = jumpToCurrent || selectedWeek == currentWeek
    return copy(
        currentWeek = week.page,
        isInTerm = week.inTerm,
        selectedWeek = if (follow) week.page else selectedWeek.coerceIn(1, week.totalWeeks.coerceAtLeast(1)),
        todayDayOfWeek = ScheduleDateUtils.todayDayOfWeek(now),
        currentMinutesOfDay = ScheduleDateUtils.currentMinutesOfDay(now)
    )
}

internal fun ScheduleUiState.afterImport(table: ScheduleTable, now: Calendar = Calendar.getInstance()): ScheduleUiState {
    val updated = if (schedules.any { it.id == table.id }) {
        schedules.map { if (it.id == table.id) table else it }
    } else schedules + table
    return copy(
        schedules = updated,
        activeScheduleId = table.id,
        pendingImport = null,
        activeTab = MainTab.SCHEDULE,
        viewMode = ScheduleViewMode.WEEK
    ).syncCalendar(now, jumpToCurrent = true)
}
