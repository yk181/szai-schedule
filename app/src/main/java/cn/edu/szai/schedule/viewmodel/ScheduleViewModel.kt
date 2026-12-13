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
import cn.edu.szai.schedule.model.ImportTerm
import cn.edu.szai.schedule.model.importInto
import cn.edu.szai.schedule.model.ParseResult
import cn.edu.szai.schedule.model.PeriodTime
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.model.ScheduleTable
import cn.edu.szai.schedule.model.ThemeMode
import cn.edu.szai.schedule.parser.EduScheduleParser
import cn.edu.szai.schedule.reminder.ClassReminderScheduler
import cn.edu.szai.schedule.update.AppUpdateManager
import cn.edu.szai.schedule.update.UpdateCheckResult
import cn.edu.szai.schedule.widget.NextClassWidgetProvider
import cn.edu.szai.schedule.widget.TodayScheduleWidgetProvider
import kotlinx.coroutines.CancellationException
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
import java.io.IOException
import java.util.Calendar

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
        _uiState.value = ScheduleUiState(
            schedules = persisted.schedules,
            activeScheduleId = active.id,
            settings = settings,
            countdowns = countdowns
        ).syncCalendar(jumpToCurrent = true)
        if (settings.reminderEnabled) {
            ClassReminderScheduler.rescheduleNextReminder(getApplication())
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                refreshClock()
            }
        }
    }

    fun refreshClock() {
        val now = Calendar.getInstance()
        _uiState.update { it.syncCalendar(now) }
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
        updateActiveSchedule("已保存课程《${course.name}》") { table ->
            val courses = if (table.courses.any { it.id == course.id }) {
                table.courses.map { if (it.id == course.id) course else it }
            } else table.courses + course
            table.copy(courses = courses)
        }
    }

    fun deleteCourse(courseId: String) {
        val course = _uiState.value.activeSchedule.courses.find { it.id == courseId } ?: return
        updateActiveSchedule("已删除《${course.name}》") { table ->
            table.copy(courses = table.courses.filterNot { it.id == courseId })
        }
    }

    fun batchRecolorByName(courseName: String, colorIndex: Int) {
        updateActiveSchedule("已统一更新《$courseName》卡片配色") { table ->
            table.copy(courses = table.courses.map { c ->
                if (c.name == courseName) c.copy(colorIndex = colorIndex) else c
            })
        }
    }

    // =========================================================================
    // COUNTDOWN EVENTS (EXAMS & MILESTONES)
    // =========================================================================

    fun saveCountdown(event: CountdownEvent) {
        val events = _uiState.value.countdowns
        val updated = if (events.any { it.id == event.id }) {
            events.map { if (it.id == event.id) event else it }
        } else events + event
        saveCountdowns(updated.sortedBy { it.targetDate }, "已保存倒数日「${event.title}」")
    }

    fun deleteCountdown(eventId: String) {
        saveCountdowns(_uiState.value.countdowns.filterNot { it.id == eventId }, "已删除倒数日")
    }

    private fun saveCountdowns(events: List<CountdownEvent>, message: String) {
        if (saveData { repository.saveCountdowns(events) }) {
            _uiState.update { it.copy(countdowns = events, toastMessage = message) }
        }
    }

    // =========================================================================
    // CLASS REMINDERS, WALLPAPER & IMAGE EXPORT
    // =========================================================================

    fun setReminderEnabled(enabled: Boolean) {
        if (!updateSettings { it.copy(reminderEnabled = enabled) }) return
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
        if (!updateSettings { it.copy(reminderLeadMinutes = minutes.coerceIn(5, 60)) }) return
        if (_uiState.value.settings.reminderEnabled) {
            ClassReminderScheduler.rescheduleNextReminder(getApplication())
        }
        showToast("提醒时间已设为课前 $minutes 分钟")
    }

    fun setReminderOnlyFirstClass(onlyFirst: Boolean) {
        if (!updateSettings { it.copy(reminderOnlyFirstClass = onlyFirst) }) return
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
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                    var sampleSize = 1
                    while (bounds.outWidth / sampleSize > 1600 || bounds.outHeight / sampleSize > 2400) {
                        sampleSize *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                        ?: return@withContext null
                    val outFile = File(ctx.filesDir, "schedule_wallpaper_${System.currentTimeMillis()}.jpg")
                    try {
                        FileOutputStream(outFile).use { out ->
                            check(bmp.compress(Bitmap.CompressFormat.JPEG, 88, out))
                        }
                        outFile.absolutePath
                    } catch (e: Exception) {
                        outFile.delete()
                        throw e
                    } finally {
                        bmp.recycle()
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (savedPath == null) {
                showToast("读取背景图片失败，请换一张图片试试")
            } else if (applyWallpaper(savedPath)) {
                showToast("已应用自定义课表背景")
            } else {
                File(savedPath).delete()
            }
        }
    }

    private fun applyWallpaper(path: String): Boolean {
        val directory = getApplication<Application>().filesDir
        val old = File(_uiState.value.settings.backgroundImagePath)
        if (!updateSettings { it.copy(backgroundImagePath = path) }) return false
        if (old.parentFile == directory && old.name.startsWith("schedule_wallpaper_") && old.path != path) {
            old.delete()
        }
        return true
    }

    fun clearWallpaper() {
        if (applyWallpaper("")) showToast("已恢复默认背景")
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
        val next = _uiState.value.copy(activeScheduleId = target.id).syncCalendar(jumpToCurrent = true)
        commitSchedules(next, "已切换至「${target.name}」")
    }

    fun createSchedule(name: String, semesterStartDate: String = ScheduleDateUtils.defaultTermStartMonday()) {
        val trimmed = name.trim().ifBlank { "新建课表" }
        val table = ScheduleTable(
            name = trimmed,
            semesterStartDate = ScheduleDateUtils.firstMonday(semesterStartDate) ?: return
        )
        val state = _uiState.value
        val next = state.copy(schedules = state.schedules + table, activeScheduleId = table.id)
        commitSchedules(next.syncCalendar(jumpToCurrent = true), "已创建课表「$trimmed」")
    }

    fun renameActiveSchedule(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        updateActiveSchedule("课表已重命名为「$trimmed」") { it.copy(name = trimmed) }
    }

    fun deleteSchedule(scheduleId: String) {
        val state = _uiState.value
        if (state.schedules.size <= 1) {
            showToast("至少需要保留一个课表")
            return
        }
        val remaining = state.schedules.filterNot { it.id == scheduleId }
        val switched = state.activeScheduleId == scheduleId
        val next = state.copy(
            schedules = remaining,
            activeScheduleId = if (switched) remaining.first().id else state.activeScheduleId
        )
        commitSchedules(next.syncCalendar(jumpToCurrent = switched), "已删除课表")
    }

    fun updateSemesterStartDate(dateStr: String) {
        val monday = ScheduleDateUtils.firstMonday(dateStr) ?: return
        updateActiveSchedule("第一周从 $monday 开始", jumpToCurrent = true) {
            it.copy(semesterStartDate = monday)
        }
    }

    fun updateTotalWeeks(totalWeeks: Int) {
        updateActiveSchedule { it.copy(totalWeeks = totalWeeks.coerceIn(1, 25)) }
    }

    fun clearActiveScheduleCourses() {
        updateActiveSchedule("已清空当前课表课程") { it.copy(courses = emptyList()) }
    }

    // =========================================================================
    // IMPORT ENGINE
    // =========================================================================

    fun parseWebViewPayload(payloadJson: String, onResult: (ParseResult) -> Unit) {
        parseImport(onResult) { EduScheduleParser.parseFromWebPayload(payloadJson) }
    }

    fun parseRawTextOrFile(content: String) {
        val start = _uiState.value.activeSchedule.semesterStartDate
        parseImport { EduScheduleParser.parseAny(content, start) }
    }

    fun importDocument(uri: Uri) {
        val start = _uiState.value.activeSchedule.semesterStartDate
        parseImport {
            val text = withContext(Dispatchers.IO) {
                val resolver = getApplication<Application>().contentResolver
                resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                    val text = StringBuilder()
                    val buffer = CharArray(8192)
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        require(text.length + count <= 8 * 1024 * 1024) { "文件过大，请选择单个学期的课表文件" }
                        text.append(buffer, 0, count)
                    }
                    text.toString().removePrefix("\uFEFF")
                } ?: error("无法打开课表文件")
            }
            EduScheduleParser.parseAny(text, start)
        }
    }

    private var parseJob: Job? = null

    private fun parseImport(onResult: ((ParseResult) -> Unit)? = null, parse: suspend () -> ParseResult) {
        parseJob?.cancel()
        parseJob = viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.Default) { parse() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ParseResult(emptyList(), "导入失败", e.message ?: "无法读取课表，请检查数据格式")
            }
            if (result.courses.isNotEmpty()) {
                _uiState.update { it.copy(pendingImport = result) }
            } else if (onResult == null) {
                showToast(result.diagnostic.ifBlank { "未识别到课程数据" })
            }
            onResult?.invoke(result)
        }
    }

    fun loadSzaiDemoPreview() {
        parseJob?.cancel()
        val demo = DefaultSzaiData.createSzaiDemoSchedule()
        _uiState.update {
            it.copy(
                pendingImport = ParseResult(
                    courses = demo.courses,
                    sourceType = "苏州农职院示例课表",
                    diagnostic = "内置苏州农业职业技术学院西园校区示例课程，便于快速体验。",
                    detectedTermName = DefaultSzaiData.DEMO_NAME,
                    detectedStartDate = demo.semesterStartDate,
                    detectedTotalWeeks = demo.totalWeeks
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
        newScheduleName: String,
        term: ImportTerm
    ) {
        val state = _uiState.value
        val pending = state.pendingImport ?: return
        if (selectedCourses.isEmpty()) return
        val table = pending.importInto(state.activeSchedule, mode, selectedCourses, newScheduleName, term)
        val updated = state.afterImport(table)
        val result = if (updated.isInTerm) {
            val count = table.courses.count { it.isInWeek(updated.currentWeek) }
            "第${updated.currentWeek}周有 ${count} 次课"
        } else "今天不在该学期内"
        commitSchedules(updated, "已导入「${table.name}」，$result")
    }

    // =========================================================================
    // SETTINGS & EXPORT
    // =========================================================================

    fun updateSettings(transform: (AppSettings) -> AppSettings): Boolean {
        val current = _uiState.value.settings
        val updated = transform(current)
        if (updated == current) return true
        if (!saveData { repository.saveSettings(updated) }) return false
        _uiState.update { it.copy(settings = updated) }
        // Appearance changes don't affect alarms or the data displayed by the widgets.
        if (updated.periodTimes != current.periodTimes || updated.schoolName != current.schoolName) {
            refreshHomeWidget()
        }
        return true
    }

    fun setThemeMode(mode: ThemeMode) {
        updateSettings { it.copy(themeMode = mode) }
    }

    fun updatePeriodTimes(periods: List<PeriodTime>) {
        if (!updateSettings { it.copy(periodTimes = periods) }) return
        showToast("已保存作息时间表")
    }

    fun resetPeriodTimes() {
        if (!updateSettings { it.copy(periodTimes = DefaultSzaiData.defaultPeriodTimes()) }) return
        showToast("已恢复默认作息时间")
    }

    fun exportDocument(uri: Uri, asCalendar: Boolean) {
        val state = _uiState.value
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val content = if (asCalendar) {
                        repository.exportScheduleToIcs(state.activeSchedule, state.settings)
                    } else repository.exportScheduleToJson(state.activeSchedule)
                    val stream = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("无法创建文件")
                    stream.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                }
                showToast(if (asCalendar) "已导出 ICS 日历文件" else "已导出 JSON 课表备份文件")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showToast("导出失败：${e.message ?: "请检查文件权限和剩余空间"}")
            }
        }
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
            if (!updateSettings { it.copy(ignoredVersionCode = code) }) return
        }
        dismissUpdateSheet()
        showToast("已暂时忽略此版本，随时可在「设置 - 软件更新」中重新更新")
    }

    fun updateFeedUrl(url: String) {
        if (!updateSettings { it.copy(updateFeedUrl = url.trim(), ignoredVersionCode = 0) }) return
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

    private fun updateActiveSchedule(
        message: String? = null,
        jumpToCurrent: Boolean = false,
        transform: (ScheduleTable) -> ScheduleTable
    ) {
        val state = _uiState.value
        val updated = state.schedules.map { table ->
            if (table.id == state.activeScheduleId) transform(table) else table
        }
        commitSchedules(state.copy(schedules = updated).syncCalendar(jumpToCurrent = jumpToCurrent), message)
    }

    private fun commitSchedules(next: ScheduleUiState, message: String?) {
        val data = PersistedScheduleState(next.activeScheduleId, next.schedules)
        if (!saveData { repository.saveState(data) }) return
        _uiState.value = next.copy(toastMessage = message)
        refreshHomeWidget()
    }

    private inline fun saveData(write: () -> Unit): Boolean = try {
        write()
        true
    } catch (_: IOException) {
        showToast("保存失败，请检查剩余空间后重试")
        false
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
