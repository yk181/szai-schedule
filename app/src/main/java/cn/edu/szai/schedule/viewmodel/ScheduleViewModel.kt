package cn.edu.szai.schedule.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.edu.szai.schedule.BuildConfig
import cn.edu.szai.schedule.data.PersistedScheduleState
import cn.edu.szai.schedule.data.ScheduleRepository
import cn.edu.szai.schedule.export.ScheduleImageExporter
import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.CountdownEvent
import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.DefaultSzaiData
import cn.edu.szai.schedule.model.ImportMode
import cn.edu.szai.schedule.model.ParseResult
import cn.edu.szai.schedule.model.PeriodTime
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.model.ScheduleTable
import cn.edu.szai.schedule.model.ThemeMode
import cn.edu.szai.schedule.parser.EduScheduleParser
import cn.edu.szai.schedule.reminder.ClassReminderScheduler
import cn.edu.szai.schedule.update.AppUpdateInfo
import cn.edu.szai.schedule.update.AppUpdateManager
import cn.edu.szai.schedule.update.UpdateCheckResult
import cn.edu.szai.schedule.widget.NextClassWidgetProvider
import cn.edu.szai.schedule.widget.TodayScheduleWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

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

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ScheduleRepository(application)
    private val _uiState = MutableStateFlow(ScheduleUiState())
    val uiState: StateFlow<ScheduleUiState> = _uiState.asStateFlow()
    private var downloadJob: Job? = null

    init {
        loadInitialData()
        startClockTicker()
        triggerAutoUpdateCheck()
    }

    private fun loadInitialData() {
        val persisted = repository.loadState()
        val settings = repository.loadSettings()
        val countdowns = repository.loadCountdowns()
        val active = persisted.schedules.firstOrNull { it.id == persisted.activeScheduleId }
            ?: persisted.schedules.first()
        val curWeek = ScheduleDateUtils.calculateCurrentWeek(active.semesterStartDate, active.totalWeeks)

        _uiState.value = ScheduleUiState(
            schedules = persisted.schedules,
            activeScheduleId = active.id,
            selectedWeek = curWeek,
            currentWeek = curWeek,
            settings = settings,
            countdowns = countdowns,
            currentMinutesOfDay = ScheduleDateUtils.currentMinutesOfDay(),
            todayDayOfWeek = ScheduleDateUtils.todayDayOfWeek()
        )
        if (settings.reminderEnabled) {
            ClassReminderScheduler.rescheduleNextReminder(getApplication())
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                val active = _uiState.value.activeSchedule
                val curWeek = ScheduleDateUtils.calculateCurrentWeek(active.semesterStartDate, active.totalWeeks)
                _uiState.update {
                    it.copy(
                        currentMinutesOfDay = ScheduleDateUtils.currentMinutesOfDay(),
                        todayDayOfWeek = ScheduleDateUtils.todayDayOfWeek(),
                        currentWeek = curWeek
                    )
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun setViewMode(mode: ScheduleViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun selectWeek(week: Int) {
        val total = _uiState.value.activeSchedule.totalWeeks
        _uiState.update { it.copy(selectedWeek = week.coerceIn(1, total)) }
    }

    fun jumpToCurrentWeek() {
        val cur = _uiState.value.currentWeek
        _uiState.update { it.copy(selectedWeek = cur) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    // =========================================================================
    // COURSE CRUD
    // =========================================================================

    fun saveCourse(course: Course) {
        updateActiveSchedule { table ->
            val exists = table.courses.any { it.id == course.id }
            val updatedCourses = if (exists) {
                table.courses.map { if (it.id == course.id) course else it }
            } else {
                table.courses + course
            }
            table.copy(courses = updatedCourses)
        }
        showToast("已保存课程《${course.name}》")
    }

    fun deleteCourse(courseId: String) {
        var removedName = ""
        updateActiveSchedule { table ->
            removedName = table.courses.firstOrNull { it.id == courseId }?.name.orEmpty()
            table.copy(courses = table.courses.filterNot { it.id == courseId })
        }
        if (removedName.isNotBlank()) {
            showToast("已删除《$removedName》")
        }
    }

    fun batchRecolorByName(courseName: String, colorIndex: Int) {
        updateActiveSchedule { table ->
            table.copy(
                courses = table.courses.map { c ->
                    if (c.name == courseName) c.copy(colorIndex = colorIndex) else c
                }
            )
        }
        showToast("已统一更新《$courseName》卡片配色")
    }

    // =========================================================================
    // COUNTDOWN EVENTS (EXAMS & MILESTONES)
    // =========================================================================

    fun saveCountdown(event: CountdownEvent) {
        _uiState.update { state ->
            val exists = state.countdowns.any { it.id == event.id }
            val updated = if (exists) {
                state.countdowns.map { if (it.id == event.id) event else it }
            } else {
                state.countdowns + event
            }.sortedBy { ScheduleDateUtils.daysUntil(it.targetDate) }
            repository.saveCountdowns(updated)
            state.copy(countdowns = updated)
        }
        showToast("已保存倒数日「${event.title}」")
    }

    fun deleteCountdown(eventId: String) {
        _uiState.update { state ->
            val updated = state.countdowns.filterNot { it.id == eventId }
            repository.saveCountdowns(updated)
            state.copy(countdowns = updated)
        }
        showToast("已删除倒数日")
    }

    // =========================================================================
    // CLASS REMINDERS, WALLPAPER & IMAGE EXPORT
    // =========================================================================

    fun setReminderEnabled(enabled: Boolean) {
        updateSettings { it.copy(reminderEnabled = enabled) }
        val ctx = getApplication<Application>()
        if (enabled) {
            val next = ClassReminderScheduler.rescheduleNextReminder(ctx)
            if (next != null) {
                showToast("已开启提醒 · 下一节：${next.course.name} (${next.startTime})")
            } else {
                showToast("已开启上课提醒（当前近期暂无待提醒课程）")
            }
        } else {
            ClassReminderScheduler.cancelReminder(ctx)
            showToast("已关闭上课前提醒")
        }
    }

    fun setReminderLeadMinutes(minutes: Int) {
        updateSettings { it.copy(reminderLeadMinutes = minutes.coerceIn(5, 60)) }
        if (_uiState.value.settings.reminderEnabled) {
            ClassReminderScheduler.rescheduleNextReminder(getApplication())
        }
        showToast("提醒时间已设为课前 $minutes 分钟")
    }

    fun setReminderOnlyFirstClass(onlyFirst: Boolean) {
        updateSettings { it.copy(reminderOnlyFirstClass = onlyFirst) }
        if (_uiState.value.settings.reminderEnabled) {
            ClassReminderScheduler.rescheduleNextReminder(getApplication())
        }
    }

    fun sendTestReminder() {
        val ok = ClassReminderScheduler.sendTestNotification(getApplication())
        showToast(if (ok) "已发送测试提醒通知，请查看手机顶部通知栏" else "请先允许「苏农课表」发送系统通知权限")
    }

    fun saveWallpaperFromUri(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val savedPath = withContext(Dispatchers.IO) {
                try {
                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sampleSize = 1
                    while (bounds.outWidth / sampleSize > 1600 || bounds.outHeight / sampleSize > 2400) {
                        sampleSize *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@withContext null
                    val outFile = File(ctx.filesDir, "schedule_wallpaper_${System.currentTimeMillis()}.jpg")
                    // Remove older wallpaper files
                    ctx.filesDir.listFiles { f -> f.name.startsWith("schedule_wallpaper_") }?.forEach { it.delete() }
                    FileOutputStream(outFile).use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    }
                    bmp.recycle()
                    outFile.absolutePath
                } catch (_: Exception) {
                    null
                }
            }
            if (savedPath != null) {
                updateSettings { it.copy(backgroundImagePath = savedPath) }
                showToast("已应用自定义毛玻璃课表背景")
            } else {
                showToast("读取背景图片失败，请换一张图片试试")
            }
        }
    }

    fun clearWallpaper() {
        val ctx = getApplication<Application>()
        ctx.filesDir.listFiles { f -> f.name.startsWith("schedule_wallpaper_") }?.forEach { it.delete() }
        updateSettings { it.copy(backgroundImagePath = "") }
        showToast("已恢复默认纯色苹果背景")
    }

    fun exportSelectedWeekImage(isDark: Boolean) {
        val state = _uiState.value
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                ScheduleImageExporter.exportWeekToGallery(
                    context = getApplication(),
                    table = state.activeSchedule,
                    settings = state.settings,
                    week = state.selectedWeek,
                    isDark = isDark
                )
            }
            res.onSuccess {
                showToast("已保存第 ${state.selectedWeek} 周高清课表图片至相册")
            }.onFailure { err ->
                showToast("导出图片失败：${err.message ?: "未知错误"}")
            }
        }
    }

    // =========================================================================
    // SCHEDULE TABLE MANAGEMENT
    // =========================================================================

    fun switchSchedule(scheduleId: String) {
        val target = _uiState.value.schedules.firstOrNull { it.id == scheduleId } ?: return
        val curWeek = ScheduleDateUtils.calculateCurrentWeek(target.semesterStartDate, target.totalWeeks)
        _uiState.update {
            it.copy(
                activeScheduleId = target.id,
                currentWeek = curWeek,
                selectedWeek = curWeek
            )
        }
        persistCurrentSchedules()
        showToast("已切换至「${target.name}」")
    }

    fun createSchedule(name: String, semesterStartDate: String = ScheduleDateUtils.defaultTermStartMonday()) {
        val trimmed = name.trim().ifBlank { "新建课表" }
        val table = ScheduleTable(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            semesterStartDate = semesterStartDate,
            totalWeeks = 20,
            courses = emptyList()
        )
        val curWeek = ScheduleDateUtils.calculateCurrentWeek(table.semesterStartDate, table.totalWeeks)
        _uiState.update {
            it.copy(
                schedules = it.schedules + table,
                activeScheduleId = table.id,
                currentWeek = curWeek,
                selectedWeek = curWeek
            )
        }
        persistCurrentSchedules()
        showToast("已创建课表「$trimmed」")
    }

    fun renameActiveSchedule(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        updateActiveSchedule { it.copy(name = trimmed) }
        showToast("课表已重命名为「$trimmed」")
    }

    fun deleteSchedule(scheduleId: String) {
        val current = _uiState.value.schedules
        if (current.size <= 1) {
            showToast("至少需要保留一个课表")
            return
        }
        val remaining = current.filterNot { it.id == scheduleId }
        val newActive = if (_uiState.value.activeScheduleId == scheduleId) remaining.first() else _uiState.value.activeSchedule
        val curWeek = ScheduleDateUtils.calculateCurrentWeek(newActive.semesterStartDate, newActive.totalWeeks)
        _uiState.update {
            it.copy(
                schedules = remaining,
                activeScheduleId = newActive.id,
                currentWeek = curWeek,
                selectedWeek = curWeek
            )
        }
        persistCurrentSchedules()
        showToast("已删除课表")
    }

    fun updateSemesterStartDate(dateStr: String) {
        val parsed = ScheduleDateUtils.parseDate(dateStr) ?: return
        val mondayStr = ScheduleDateUtils.formatDate(ScheduleDateUtils.toMonday(parsed))
        updateActiveSchedule { it.copy(semesterStartDate = mondayStr) }
        val active = _uiState.value.activeSchedule
        val curWeek = ScheduleDateUtils.calculateCurrentWeek(mondayStr, active.totalWeeks)
        _uiState.update { it.copy(currentWeek = curWeek, selectedWeek = curWeek) }
        showToast("第一周起始日已设为 $mondayStr（当前第${curWeek}周）")
    }

    fun updateTotalWeeks(totalWeeks: Int) {
        val clamped = totalWeeks.coerceIn(12, 25)
        updateActiveSchedule { it.copy(totalWeeks = clamped) }
        _uiState.update {
            it.copy(
                selectedWeek = it.selectedWeek.coerceAtMost(clamped),
                currentWeek = it.currentWeek.coerceAtMost(clamped)
            )
        }
    }

    fun clearActiveScheduleCourses() {
        updateActiveSchedule { it.copy(courses = emptyList()) }
        showToast("已清空当前课表课程")
    }

    // =========================================================================
    // IMPORT ENGINE
    // =========================================================================

    fun parseWebViewPayload(payloadJson: String, onResult: (ParseResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                EduScheduleParser.parseFromWebPayload(payloadJson)
            }
            if (result.courses.isNotEmpty()) {
                _uiState.update { it.copy(pendingImport = result) }
            }
            onResult(result)
        }
    }

    fun parseRawTextOrFile(content: String, onResult: (ParseResult) -> Unit = {}) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                EduScheduleParser.parseAny(content)
            }
            if (result.courses.isNotEmpty()) {
                _uiState.update { it.copy(pendingImport = result) }
            } else {
                showToast(result.diagnostic.ifBlank { "未识别到课程数据" })
            }
            onResult(result)
        }
    }

    fun loadSzaiDemoPreview() {
        val demo = DefaultSzaiData.createSzaiDemoSchedule()
        _uiState.update {
            it.copy(
                pendingImport = ParseResult(
                    courses = demo.courses,
                    sourceType = "苏州农职院示例课表",
                    diagnostic = "内置苏州农业职业技术学院西园校区示例课程，便于快速体验。",
                    detectedTermName = "苏州农职院 · 示范学期"
                )
            )
        }
    }

    fun dismissPendingImport() {
        _uiState.update { it.copy(pendingImport = null) }
    }

    fun confirmImport(
        selectedCourses: List<Course>,
        mode: ImportMode,
        newScheduleName: String = ""
    ) {
        if (selectedCourses.isEmpty()) {
            dismissPendingImport()
            return
        }
        val detectedStart = _uiState.value.pendingImport?.detectedStartDate
            ?.let { ScheduleDateUtils.parseDate(it) }
            ?.let { ScheduleDateUtils.formatDate(ScheduleDateUtils.toMonday(it)) }

        when (mode) {
            ImportMode.REPLACE_CURRENT -> {
                updateActiveSchedule { table ->
                    table.copy(
                        courses = selectedCourses,
                        semesterStartDate = detectedStart ?: table.semesterStartDate
                    )
                }
                if (detectedStart != null) {
                    val active = _uiState.value.activeSchedule
                    val curWeek = ScheduleDateUtils.calculateCurrentWeek(detectedStart, active.totalWeeks)
                    _uiState.update { it.copy(currentWeek = curWeek, selectedWeek = curWeek) }
                }
                showToast("已成功导入 ${selectedCourses.size} 门课程（覆盖当前课表）")
            }
            ImportMode.MERGE_CURRENT -> {
                updateActiveSchedule { table ->
                    val existingKeys = table.courses.map {
                        "${it.name}|${it.dayOfWeek}|${it.startSection}|${it.endSection}"
                    }.toSet()
                    val added = selectedCourses.filterNot {
                        "${it.name}|${it.dayOfWeek}|${it.startSection}|${it.endSection}" in existingKeys
                    }
                    table.copy(courses = table.courses + added)
                }
                showToast("已合并导入课程至当前课表")
            }
            ImportMode.CREATE_NEW -> {
                val name = newScheduleName.trim().ifBlank {
                    _uiState.value.pendingImport?.detectedTermName ?: "教务导入课表"
                }
                val newTable = ScheduleTable(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    semesterStartDate = detectedStart ?: _uiState.value.activeSchedule.semesterStartDate,
                    totalWeeks = 20,
                    courses = selectedCourses
                )
                val curWeek = ScheduleDateUtils.calculateCurrentWeek(newTable.semesterStartDate, newTable.totalWeeks)
                _uiState.update {
                    it.copy(
                        schedules = it.schedules + newTable,
                        activeScheduleId = newTable.id,
                        currentWeek = curWeek,
                        selectedWeek = curWeek
                    )
                }
                persistCurrentSchedules()
                showToast("已新建课表「$name」并导入 ${selectedCourses.size} 门课程")
            }
        }
        _uiState.update {
            it.copy(
                pendingImport = null,
                activeTab = MainTab.SCHEDULE
            )
        }
    }

    // =========================================================================
    // SETTINGS & EXPORT
    // =========================================================================

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _uiState.update { state ->
            val updated = transform(state.settings)
            repository.saveSettings(updated)
            state.copy(settings = updated)
        }
        refreshHomeWidget()
    }

    fun setThemeMode(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }

    fun updatePeriodTimes(periods: List<PeriodTime>) {
        updateSettings { it.copy(periodTimes = periods) }
        showToast("已保存作息时间表")
    }

    fun resetPeriodTimes() {
        updateSettings { it.copy(periodTimes = DefaultSzaiData.defaultPeriodTimes()) }
        showToast("已恢复默认作息时间")
    }

    fun buildIcsExportContent(): String {
        return repository.exportScheduleToIcs(_uiState.value.activeSchedule, _uiState.value.settings)
    }

    fun buildJsonExportContent(): String {
        return repository.exportScheduleToJson(_uiState.value.activeSchedule)
    }

    // =========================================================================
    // IN-APP OTA UPDATE ENGINE
    // =========================================================================

    private fun triggerAutoUpdateCheck() {
        val settings = _uiState.value.settings
        if (settings.autoCheckUpdate && settings.updateFeedUrl.isNotBlank()) {
            checkForUpdates(silent = true)
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        val settings = _uiState.value.settings
        val feedUrl = settings.updateFeedUrl
        if (feedUrl.isBlank()) {
            if (!silent) {
                _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            isChecking = false,
                            statusText = "请先填写更新源地址（局域网或云端 update.json / GitHub / Gitee）"
                        )
                    )
                }
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateState = it.updateState.copy(
                        isChecking = true,
                        statusText = if (silent) it.updateState.statusText else "正在连接更新源检查新版本..."
                    )
                )
            }
            val result = AppUpdateManager.checkForUpdate(
                rawFeedUrl = feedUrl,
                localVersionCode = BuildConfig.VERSION_CODE,
                localVersionName = BuildConfig.VERSION_NAME
            )
            when (result) {
                is UpdateCheckResult.Available -> {
                    val ignored = silent && !result.info.forceUpdate &&
                        result.info.versionCode > 0 &&
                        result.info.versionCode == settings.ignoredVersionCode
                    _uiState.update {
                        it.copy(
                            updateState = it.updateState.copy(
                                isChecking = false,
                                availableUpdate = result.info,
                                showUpdateDialog = !ignored,
                                statusText = "发现新版本 v${result.info.versionName}（${result.info.sourceLabel}）",
                                downloadState = UpdateDownloadState.Idle
                            )
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            updateState = it.updateState.copy(
                                isChecking = false,
                                availableUpdate = null,
                                statusText = "当前已是最新版本 v${BuildConfig.VERSION_NAME}"
                            )
                        )
                    }
                    if (!silent) showToast("当前已是最新版本 v${BuildConfig.VERSION_NAME}")
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            updateState = it.updateState.copy(
                                isChecking = false,
                                statusText = if (silent) "" else result.message
                            )
                        )
                    }
                    if (!silent) showToast(result.message)
                }
            }
        }
    }

    fun openUpdateSheet() {
        _uiState.update { it.copy(updateState = it.updateState.copy(showUpdateDialog = true)) }
    }

    fun dismissUpdateSheet() {
        _uiState.update { it.copy(updateState = it.updateState.copy(showUpdateDialog = false)) }
    }

    fun ignoreAvailableVersion() {
        val code = _uiState.value.updateState.availableUpdate?.versionCode ?: 0
        if (code > 0) {
            updateSettings { it.copy(ignoredVersionCode = code) }
        }
        dismissUpdateSheet()
        showToast("已暂时忽略此版本，随时可在「设置 - 软件更新」中重新更新")
    }

    fun updateFeedUrl(url: String) {
        updateSettings { it.copy(updateFeedUrl = url.trim(), ignoredVersionCode = 0) }
        showToast("已保存更新源地址")
    }

    fun startApkDownloadAndInstall() {
        val info = _uiState.value.updateState.availableUpdate ?: return
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateState = it.updateState.copy(
                        downloadState = UpdateDownloadState.Downloading(0L, info.fileSizeBytes),
                        needsInstallPermissionForFile = null
                    )
                )
            }
            val result = AppUpdateManager.downloadApk(
                context = getApplication(),
                info = info,
                onProgress = { downloaded, total ->
                    _uiState.update {
                        it.copy(
                            updateState = it.updateState.copy(
                                downloadState = UpdateDownloadState.Downloading(downloaded, total)
                            )
                        )
                    }
                }
            )
            result.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            downloadState = UpdateDownloadState.ReadyToInstall(file)
                        )
                    )
                }
                triggerInstallForDownloadedFile(file)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            downloadState = UpdateDownloadState.Failed(err.message ?: "下载失败")
                        )
                    )
                }
            }
        }
    }

    fun cancelApkDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _uiState.update {
            it.copy(
                updateState = it.updateState.copy(
                    downloadState = UpdateDownloadState.Idle
                )
            )
        }
    }

    fun triggerInstallForDownloadedFile(file: File) {
        val ctx = getApplication<Application>()
        if (!AppUpdateManager.canRequestPackageInstalls(ctx)) {
            _uiState.update {
                it.copy(updateState = it.updateState.copy(needsInstallPermissionForFile = file))
            }
            return
        }
        _uiState.update {
            it.copy(updateState = it.updateState.copy(needsInstallPermissionForFile = null))
        }
        val launched = AppUpdateManager.launchApkInstaller(ctx, file)
        if (!launched) {
            showToast("未能拉起系统安装界面，请检查应用安装权限")
        }
    }

    fun clearPendingInstallPermission() {
        _uiState.update {
            it.copy(updateState = it.updateState.copy(needsInstallPermissionForFile = null))
        }
    }

    private fun updateActiveSchedule(transform: (ScheduleTable) -> ScheduleTable) {
        _uiState.update { state ->
            val updatedList = state.schedules.map { table ->
                if (table.id == state.activeScheduleId) transform(table) else table
            }
            state.copy(schedules = updatedList)
        }
        persistCurrentSchedules()
    }

    private fun persistCurrentSchedules() {
        val state = _uiState.value
        repository.saveState(
            PersistedScheduleState(
                activeScheduleId = state.activeScheduleId,
                schedules = state.schedules
            )
        )
        refreshHomeWidget()
    }

    private fun refreshHomeWidget() {
        val app = getApplication<Application>()
        TodayScheduleWidgetProvider.requestUpdate(app)
        NextClassWidgetProvider.requestUpdate(app)
        if (_uiState.value.settings.reminderEnabled) {
            ClassReminderScheduler.rescheduleNextReminder(app)
        }
    }
}
