package cn.edu.szai.schedule

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.szai.schedule.model.CountdownEvent
import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.ThemeMode
import cn.edu.szai.schedule.reminder.ClassReminderScheduler
import cn.edu.szai.schedule.ui.components.AppleFloatingTabBar
import cn.edu.szai.schedule.ui.components.AppleToastBanner
import cn.edu.szai.schedule.ui.components.LocalHapticsEnabled
import cn.edu.szai.schedule.ui.screens.ConflictCoursesSheet
import cn.edu.szai.schedule.ui.screens.CountdownEditSheet
import cn.edu.szai.schedule.ui.screens.CourseDetailSheet
import cn.edu.szai.schedule.ui.screens.CourseEditSheet
import cn.edu.szai.schedule.ui.screens.CourseSearchSheet
import cn.edu.szai.schedule.ui.screens.EduWebViewImportScreen
import cn.edu.szai.schedule.ui.screens.ImportHubScreen
import cn.edu.szai.schedule.ui.screens.ImportPreviewSheet
import cn.edu.szai.schedule.ui.screens.ScheduleScreen
import cn.edu.szai.schedule.ui.screens.SettingsScreen
import cn.edu.szai.schedule.ui.screens.SoftwareUpdateSheet
import cn.edu.szai.schedule.ui.screens.WallpaperCustomizeSheet
import cn.edu.szai.schedule.ui.theme.SzaiAppleTheme
import cn.edu.szai.schedule.update.AppUpdateManager
import cn.edu.szai.schedule.viewmodel.MainTab
import cn.edu.szai.schedule.viewmodel.ScheduleViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val vm: ScheduleViewModel = viewModel()
            val uiState by vm.uiState.collectAsState()

            val isDark = when (uiState.settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            SzaiAppleTheme(themeMode = uiState.settings.themeMode) {
                CompositionLocalProvider(
                    LocalHapticsEnabled provides uiState.settings.hapticFeedbackEnabled
                ) {
                    SzaiScheduleRoot(viewModel = vm, isDarkTheme = isDark)
                }
            }
        }
    }
}

@Composable
private fun SzaiScheduleRoot(viewModel: ScheduleViewModel, isDarkTheme: Boolean) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    // Modal states
    var detailCourse by remember { mutableStateOf<Course?>(null) }
    var conflictCourses by remember { mutableStateOf<List<Course>?>(null) }
    var showEditSheet by remember { mutableStateOf(false) }
    var editingCourse by remember { mutableStateOf<Course?>(null) }
    var editDefaultDay by remember { mutableIntStateOf(1) }
    var editDefaultSection by remember { mutableIntStateOf(1) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showWallpaperSheet by remember { mutableStateOf(false) }
    var showCountdownSheet by remember { mutableStateOf(false) }
    var editingCountdown by remember { mutableStateOf<CountdownEvent?>(null) }
    var pendingReminderAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Fullscreen WebView academic portal state
    var activeWebPortal by remember { mutableStateOf<Pair<String, String>?>(null) }

    // SAF Launchers for local file import & ICS/JSON export
    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    .orEmpty()
                viewModel.parseRawTextOrFile(text)
            } catch (e: Exception) {
                viewModel.showToast("读取文件失败：${e.message ?: "未知错误"}")
            }
        }
    }

    val exportIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        if (uri != null) {
            try {
                val content = viewModel.buildIcsExportContent()
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(content.toByteArray(Charsets.UTF_8))
                }
                viewModel.showToast("已导出 ICS 日历文件，可直接用系统日历打开")
            } catch (e: Exception) {
                viewModel.showToast("导出失败：${e.message ?: "未知错误"}")
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val content = viewModel.buildJsonExportContent()
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(content.toByteArray(Charsets.UTF_8))
                }
                viewModel.showToast("已导出 JSON 课表备份文件")
            } catch (e: Exception) {
                viewModel.showToast("导出失败：${e.message ?: "未知错误"}")
            }
        }
    }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val pendingFile = uiState.updateState.needsInstallPermissionForFile
        if (pendingFile != null && AppUpdateManager.canRequestPackageInstalls(context)) {
            viewModel.triggerInstallForDownloadedFile(pendingFile)
        }
    }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.saveWallpaperFromUri(uri)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingReminderAction?.invoke()
        } else {
            viewModel.showToast("未授予通知权限，无法弹出上课提醒")
        }
        pendingReminderAction = null
    }

    val runWithNotificationPermission: (() -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ClassReminderScheduler.hasNotificationPermission(context)
        ) {
            pendingReminderAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    // Auto-dismiss Dynamic Island toast banner
    LaunchedEffect(uiState.toastMessage) {
        if (uiState.toastMessage != null) {
            delay(2600L)
            viewModel.clearToast()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Main Tab Content fills all vertical space cleanly above the solid docked bottom bar
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = uiState.activeTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "mainTab"
                ) { tab ->
                    when (tab) {
                        MainTab.SCHEDULE -> ScheduleScreen(
                            uiState = uiState,
                            onSelectWeek = viewModel::selectWeek,
                            onJumpCurrentWeek = viewModel::jumpToCurrentWeek,
                            onSetViewMode = viewModel::setViewMode,
                            onAddCourse = { day, section ->
                                editingCourse = null
                                editDefaultDay = day
                                editDefaultSection = section
                                showEditSheet = true
                            },
                            onClickCourseSlot = { courses ->
                                if (courses.size > 1) {
                                    conflictCourses = courses
                                } else {
                                    detailCourse = courses.firstOrNull()
                                }
                            },
                            onOpenSearch = { showSearchSheet = true },
                            onExportWeekImage = { viewModel.exportSelectedWeekImage(isDarkTheme) },
                            onAddCountdown = {
                                editingCountdown = null
                                showCountdownSheet = true
                            },
                            onEditCountdown = { ev ->
                                editingCountdown = ev
                                showCountdownSheet = true
                            },
                            onGoImport = { viewModel.selectTab(MainTab.IMPORT) }
                        )

                        MainTab.IMPORT -> ImportHubScreen(
                            customPortalUrl = uiState.settings.customPortalUrl,
                            onOpenWebPortal = { url, title ->
                                activeWebPortal = url to title
                            },
                            onSaveCustomPortalUrl = { url ->
                                viewModel.updateSettings { it.copy(customPortalUrl = url) }
                            },
                            onPickLocalFile = {
                                importFileLauncher.launch(arrayOf("*/*"))
                            },
                            onParsePastedText = { raw ->
                                viewModel.parseRawTextOrFile(raw)
                            },
                            onLoadDemoSchedule = {
                                viewModel.loadSzaiDemoPreview()
                            }
                        )

                        MainTab.SETTINGS -> SettingsScreen(
                            uiState = uiState,
                            onSwitchSchedule = viewModel::switchSchedule,
                            onCreateSchedule = { name -> viewModel.createSchedule(name) },
                            onDeleteSchedule = viewModel::deleteSchedule,
                            onUpdateStartDate = viewModel::updateSemesterStartDate,
                            onUpdateTotalWeeks = viewModel::updateTotalWeeks,
                            onUpdateDailySections = { sec ->
                                viewModel.updateSettings { it.copy(dailySections = sec) }
                            },
                            onUpdatePeriodTimes = viewModel::updatePeriodTimes,
                            onResetPeriodTimes = viewModel::resetPeriodTimes,
                            onSetThemeMode = viewModel::setThemeMode,
                            onToggleShowWeekend = { enabled ->
                                viewModel.updateSettings { it.copy(showWeekend = enabled) }
                            },
                            onToggleShowNonCurrentWeek = { enabled ->
                                viewModel.updateSettings { it.copy(showNonCurrentWeek = enabled) }
                            },
                            onToggleHaptics = { enabled ->
                                viewModel.updateSettings { it.copy(hapticFeedbackEnabled = enabled) }
                            },
                            onOpenWallpaperSheet = { showWallpaperSheet = true },
                            onToggleReminder = { enabled ->
                                if (enabled) {
                                    runWithNotificationPermission { viewModel.setReminderEnabled(true) }
                                } else {
                                    viewModel.setReminderEnabled(false)
                                }
                            },
                            onChangeReminderLead = viewModel::setReminderLeadMinutes,
                            onToggleReminderOnlyFirst = viewModel::setReminderOnlyFirstClass,
                            onSendTestReminder = {
                                runWithNotificationPermission { viewModel.sendTestReminder() }
                            },
                            onExportWeekImage = { viewModel.exportSelectedWeekImage(isDarkTheme) },
                            onExportIcs = {
                                exportIcsLauncher.launch("苏农课表_${uiState.activeSchedule.name}.ics")
                            },
                            onExportJson = {
                                exportJsonLauncher.launch("苏农课表_${uiState.activeSchedule.name}.json")
                            },
                            onClearActiveCourses = viewModel::clearActiveScheduleCourses,
                            onOpenSoftwareUpdate = {
                                viewModel.openUpdateSheet()
                            }
                        )
                    }
                }
            }

            // Solid, opaque edge-to-edge bottom navigation bar
            if (activeWebPortal == null) {
                AppleFloatingTabBar(
                    activeTab = uiState.activeTab,
                    onSelectTab = viewModel::selectTab,
                    hasUpdateBadge = uiState.updateState.availableUpdate != null
                )
            }
        }

        // Fullscreen Safari-style Academic WebView Importer Overlay
        AnimatedVisibility(
            visible = activeWebPortal != null,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut()
        ) {
            val portal = activeWebPortal
            if (portal != null) {
                EduWebViewImportScreen(
                    initialUrl = portal.first,
                    initialTitle = portal.second,
                    onClose = { activeWebPortal = null },
                    onExtractPayload = { payloadJson, onDone ->
                        viewModel.parseWebViewPayload(payloadJson, onDone)
                    }
                )
            }
        }

        // Dynamic Island-inspired Top Toast Banner
        AnimatedVisibility(
            visible = uiState.toastMessage != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 10.dp, start = 20.dp, end = 20.dp)
        ) {
            uiState.toastMessage?.let { msg ->
                AppleToastBanner(message = msg)
            }
        }
    }

    // Course Detail Bottom Sheet
    detailCourse?.let { course ->
        CourseDetailSheet(
            course = course,
            periodTimes = uiState.settings.periodTimes,
            onDismiss = { detailCourse = null },
            onEdit = { c ->
                detailCourse = null
                editingCourse = c
                editDefaultDay = c.dayOfWeek
                editDefaultSection = c.startSection
                showEditSheet = true
            },
            onDelete = { c ->
                detailCourse = null
                viewModel.deleteCourse(c.id)
            }
        )
    }

    // Course Add / Edit Bottom Sheet
    if (showEditSheet) {
        CourseEditSheet(
            initialCourse = editingCourse,
            defaultDay = editDefaultDay,
            defaultSection = editDefaultSection,
            totalWeeks = uiState.activeSchedule.totalWeeks,
            dailySections = uiState.settings.dailySections,
            periodTimes = uiState.settings.periodTimes,
            onDismiss = {
                showEditSheet = false
                editingCourse = null
            },
            onSave = { course ->
                viewModel.saveCourse(course)
                showEditSheet = false
                editingCourse = null
            }
        )
    }

    // Import Preview & Confirmation Bottom Sheet
    uiState.pendingImport?.let { pending ->
        ImportPreviewSheet(
            parseResult = pending,
            onDismiss = viewModel::dismissPendingImport,
            onConfirmImport = { selected, mode, newName ->
                activeWebPortal = null
                viewModel.confirmImport(selected, mode, newName)
            }
        )
    }

    // Overlapping / Conflict Courses Picker Sheet
    conflictCourses?.let { list ->
        ConflictCoursesSheet(
            courses = list,
            onDismiss = { conflictCourses = null },
            onSelectCourse = { chosen ->
                conflictCourses = null
                detailCourse = chosen
            }
        )
    }

    // Course Search Sheet
    if (showSearchSheet) {
        CourseSearchSheet(
            courses = uiState.activeSchedule.courses,
            onDismiss = { showSearchSheet = false },
            onSelectCourse = { chosen ->
                showSearchSheet = false
                detailCourse = chosen
            }
        )
    }

    // Countdown Add / Edit Sheet
    if (showCountdownSheet) {
        CountdownEditSheet(
            initialEvent = editingCountdown,
            onDismiss = {
                showCountdownSheet = false
                editingCountdown = null
            },
            onSave = { ev ->
                viewModel.saveCountdown(ev)
                showCountdownSheet = false
                editingCountdown = null
            },
            onDelete = { id ->
                viewModel.deleteCountdown(id)
                showCountdownSheet = false
                editingCountdown = null
            }
        )
    }

    // Liquid Glass Wallpaper Customization Sheet
    if (showWallpaperSheet) {
        WallpaperCustomizeSheet(
            settings = uiState.settings,
            onDismiss = { showWallpaperSheet = false },
            onPickWallpaper = { wallpaperPickerLauncher.launch(arrayOf("image/*")) },
            onClearWallpaper = { viewModel.clearWallpaper() },
            onUpdateGlassParams = { blur, scrim, cardAlpha ->
                viewModel.updateSettings {
                    it.copy(
                        backgroundBlurDp = blur,
                        backgroundScrimAlpha = scrim,
                        courseCardAlpha = cardAlpha
                    )
                }
            }
        )
    }

    // Apple iOS Software Update Sheet (auto-pops when a newer version is found, or opened in Settings)
    if (uiState.updateState.showUpdateDialog) {
        SoftwareUpdateSheet(
            updateState = uiState.updateState,
            currentFeedUrl = uiState.settings.updateFeedUrl,
            autoCheckEnabled = uiState.settings.autoCheckUpdate,
            onDismiss = viewModel::dismissUpdateSheet,
            onCheckNow = { viewModel.checkForUpdates(silent = false) },
            onSaveFeedUrl = viewModel::updateFeedUrl,
            onToggleAutoCheck = { enabled ->
                viewModel.updateSettings { it.copy(autoCheckUpdate = enabled) }
            },
            onDownloadAndInstall = viewModel::startApkDownloadAndInstall,
            onCancelDownload = viewModel::cancelApkDownload,
            onInstallDownloadedFile = viewModel::triggerInstallForDownloadedFile,
            onOpenInstallPermissionSettings = {
                installPermissionLauncher.launch(AppUpdateManager.createInstallPermissionIntent(context))
            },
            onIgnoreVersion = viewModel::ignoreAvailableVersion
        )
    }
}
