package cn.edu.szai.schedule.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.szai.schedule.BuildConfig
import cn.edu.szai.schedule.R
import cn.edu.szai.schedule.model.DefaultSzaiData
import cn.edu.szai.schedule.model.PeriodTime
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.model.ScheduleTable
import cn.edu.szai.schedule.model.ThemeMode
import cn.edu.szai.schedule.ui.components.AppleInsetGroupedSection
import cn.edu.szai.schedule.ui.components.ApplePillButton
import cn.edu.szai.schedule.ui.components.AppleSegmentedControl
import cn.edu.szai.schedule.ui.components.AppleSettingsRow
import cn.edu.szai.schedule.ui.components.AppleSheetHeader
import cn.edu.szai.schedule.ui.components.AppleSwitch
import cn.edu.szai.schedule.ui.theme.AppleTheme
import cn.edu.szai.schedule.viewmodel.ScheduleUiState
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: ScheduleUiState,
    onSwitchSchedule: (String) -> Unit,
    onCreateSchedule: (String) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onUpdateStartDate: (String) -> Unit,
    onUpdateTotalWeeks: (Int) -> Unit,
    onUpdateDailySections: (Int) -> Unit,
    onUpdatePeriodTimes: (List<PeriodTime>) -> Unit,
    onResetPeriodTimes: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onToggleShowWeekend: (Boolean) -> Unit,
    onToggleShowNonCurrentWeek: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onOpenWallpaperSheet: () -> Unit,
    onToggleReminder: (Boolean) -> Unit,
    onChangeReminderLead: (Int) -> Unit,
    onToggleReminderOnlyFirst: (Boolean) -> Unit,
    onSendTestReminder: () -> Unit,
    onExportWeekImage: () -> Unit,
    onExportIcs: () -> Unit,
    onExportJson: () -> Unit,
    onClearActiveCourses: () -> Unit,
    onOpenSoftwareUpdate: () -> Unit
) {
    val colors = AppleTheme.colors
    val context = LocalContext.current
    val table = uiState.activeSchedule
    val settings = uiState.settings

    var showScheduleManager by remember { mutableStateOf(false) }
    var showPeriodEditor by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Large iOS Settings Title
        item {
            Text(
                text = "设置",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.7).sp,
                color = colors.label
            )
        }

        // Apple ID-inspired School Profile Card with Official SZAI Emblem
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.secondaryBackground)
                    .border(0.5.dp, colors.separator.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .clickable { showScheduleManager = true }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(0.5.dp, colors.separator.copy(alpha = 0.35f), CircleShape)
                        .padding(1.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_szai_emblem),
                        contentDescription = "苏州农业职业技术学院校徽",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = settings.schoolName,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${table.name} · 共 ${table.courses.size} 门课",
                        fontSize = 13.sp,
                        color = colors.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Schedule & Semester Settings
        item {
            AppleInsetGroupedSection(header = "课表与学期") {
                AppleSettingsRow(
                    title = "多课表管理",
                    valueText = "${uiState.schedules.size} 个课表",
                    icon = Icons.Rounded.Layers,
                    iconBgColor = colors.systemBlue,
                    showDivider = true,
                    onClick = { showScheduleManager = true }
                )
                AppleSettingsRow(
                    title = "第一周开学日期",
                    subtitle = "自动对齐该周周一并计算当前第 ${uiState.currentWeek} 周",
                    valueText = table.semesterStartDate,
                    icon = Icons.Rounded.DateRange,
                    iconBgColor = colors.systemRed,
                    showDivider = true,
                    onClick = {
                        val cal = ScheduleDateUtils.parseDate(table.semesterStartDate) ?: Calendar.getInstance()
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                val picked = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                                onUpdateStartDate(picked)
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    }
                )
                AppleSettingsRow(
                    title = "学期总周数",
                    valueText = "${table.totalWeeks} 周",
                    icon = Icons.Rounded.CalendarMonth,
                    iconBgColor = colors.systemOrange,
                    showDivider = true,
                    onClick = {
                        val options = listOf(16, 18, 20, 22, 24)
                        val next = options.firstOrNull { it > table.totalWeeks } ?: options.first()
                        onUpdateTotalWeeks(next)
                    }
                )
                AppleSettingsRow(
                    title = "作息时间表自定义",
                    subtitle = "点击可逐节微调苏州农职院上下课铃声时间",
                    valueText = "第1节 ${settings.periodTimes.firstOrNull()?.startTime ?: "08:10"}",
                    icon = Icons.Rounded.AccessTime,
                    iconBgColor = colors.systemGreen,
                    showDivider = false,
                    onClick = { showPeriodEditor = true }
                )
            }
        }

        // Class Reminder Section
        item {
            AppleInsetGroupedSection(
                header = "上课前定时提醒",
                footer = "纯本地离线闹钟调度，课前准时弹出通知显示课程名与教室位置，支持重启手机后自动恢复。"
            ) {
                AppleSettingsRow(
                    title = "开启上课前提醒",
                    subtitle = if (settings.reminderEnabled) "已开启 · 课前 ${settings.reminderLeadMinutes} 分钟提醒" else "关闭状态",
                    icon = Icons.Rounded.NotificationsActive,
                    iconBgColor = colors.systemRed,
                    showChevron = false,
                    showDivider = true,
                    trailing = {
                        AppleSwitch(
                            checked = settings.reminderEnabled,
                            onCheckedChange = onToggleReminder
                        )
                    }
                )
                AppleSettingsRow(
                    title = "提前提醒时间",
                    valueText = "课前 ${settings.reminderLeadMinutes} 分钟",
                    icon = Icons.Rounded.Timer,
                    iconBgColor = colors.systemOrange,
                    showDivider = true,
                    onClick = {
                        val opts = listOf(5, 10, 15, 20, 30)
                        val next = opts.firstOrNull { it > settings.reminderLeadMinutes } ?: opts.first()
                        onChangeReminderLead(next)
                    }
                )
                AppleSettingsRow(
                    title = "仅提醒每天第一节（早八模式）",
                    subtitle = "避免白天多节课频繁弹窗，只提醒当日首节课",
                    icon = Icons.Rounded.WbSunny,
                    iconBgColor = colors.systemGreen,
                    showChevron = false,
                    showDivider = true,
                    trailing = {
                        AppleSwitch(
                            checked = settings.reminderOnlyFirstClass,
                            onCheckedChange = onToggleReminderOnlyFirst
                        )
                    }
                )
                AppleSettingsRow(
                    title = "发送测试提醒通知",
                    subtitle = "立即验证手机通知栏与震动是否正常",
                    icon = Icons.Rounded.Alarm,
                    iconBgColor = colors.systemBlue,
                    showDivider = false,
                    onClick = onSendTestReminder
                )
            }
        }

        // Appearance & Grid Display
        item {
            AppleInsetGroupedSection(header = "外观与课表显示") {
                // Theme Segmented Row
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(29.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(colors.systemIndigo),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DarkMode,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "外观主题",
                            fontSize = 16.sp,
                            color = colors.label,
                            modifier = Modifier.weight(1f)
                        )
                        AppleSegmentedControl(
                            options = listOf("自动", "浅色", "深色"),
                            selectedIndex = when (settings.themeMode) {
                                ThemeMode.SYSTEM -> 0
                                ThemeMode.LIGHT -> 1
                                ThemeMode.DARK -> 2
                            },
                            onSelect = { idx ->
                                onSetThemeMode(
                                    when (idx) {
                                        0 -> ThemeMode.SYSTEM
                                        1 -> ThemeMode.LIGHT
                                        else -> ThemeMode.DARK
                                    }
                                )
                            },
                            modifier = Modifier.width(148.dp),
                            height = 30.dp
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 55.dp),
                        thickness = 0.5.dp,
                        color = colors.separator
                    )
                }

                AppleSettingsRow(
                    title = "自定义毛玻璃课表背景",
                    subtitle = if (settings.backgroundImagePath.isNotBlank()) "已启用相册壁纸 · 模糊 ${settings.backgroundBlurDp.toInt()}dp" else "从相册选图并调节 Liquid Glass 模糊与卡片透明",
                    valueText = if (settings.backgroundImagePath.isNotBlank()) "已开启" else "纯色",
                    icon = Icons.Rounded.PhotoLibrary,
                    iconBgColor = colors.systemBlue,
                    showDivider = true,
                    onClick = onOpenWallpaperSheet
                )
                AppleSettingsRow(
                    title = "iOS 细腻震动触感反馈",
                    icon = Icons.Rounded.Vibration,
                    iconBgColor = colors.systemOrange,
                    showChevron = false,
                    showDivider = true,
                    trailing = {
                        AppleSwitch(
                            checked = settings.hapticFeedbackEnabled,
                            onCheckedChange = onToggleHaptics
                        )
                    }
                )
                AppleSettingsRow(
                    title = "显示周六与周日",
                    icon = Icons.Rounded.Weekend,
                    iconBgColor = colors.systemTeal,
                    showChevron = false,
                    showDivider = true,
                    trailing = {
                        AppleSwitch(
                            checked = settings.showWeekend,
                            onCheckedChange = onToggleShowWeekend
                        )
                    }
                )
                AppleSettingsRow(
                    title = "淡显非本周课程",
                    subtitle = "在网格中以浅灰标注非当前周排课",
                    icon = Icons.Rounded.Visibility,
                    iconBgColor = colors.systemPurple,
                    showChevron = false,
                    showDivider = true,
                    trailing = {
                        AppleSwitch(
                            checked = settings.showNonCurrentWeek,
                            onCheckedChange = onToggleShowNonCurrentWeek
                        )
                    }
                )
                AppleSettingsRow(
                    title = "每日课表节数",
                    valueText = "${settings.dailySections} 节",
                    icon = Icons.Rounded.GridView,
                    iconBgColor = colors.systemPink,
                    showDivider = false,
                    onClick = {
                        val next = if (settings.dailySections >= 12) 10 else 12
                        onUpdateDailySections(next)
                    }
                )
            }
        }

        // Export & Backup
        item {
            AppleInsetGroupedSection(
                header = "导出与数据备份",
                footer = "支持保存高清课表图片到相册设为锁屏壁纸，或导出标准 .ics 日历文件导入系统/苹果日历。"
            ) {
                AppleSettingsRow(
                    title = "保存本周高清课表长图",
                    subtitle = "直接保存 1080P 苹果风课表图片至手机相册",
                    icon = Icons.Rounded.Image,
                    iconBgColor = colors.systemPurple,
                    showDivider = true,
                    onClick = onExportWeekImage
                )
                AppleSettingsRow(
                    title = "导出为 ICS 系统日历",
                    subtitle = "兼容苹果日历 / 安卓日历 / Outlook",
                    icon = Icons.Rounded.Event,
                    iconBgColor = colors.systemBlue,
                    showDivider = true,
                    onClick = onExportIcs
                )
                AppleSettingsRow(
                    title = "导出 JSON 课表备份",
                    subtitle = "便于换机迁移或分享给同班同学导入",
                    icon = Icons.Rounded.FileDownload,
                    iconBgColor = colors.systemGreen,
                    showDivider = true,
                    onClick = onExportJson
                )
                AppleSettingsRow(
                    title = "清空当前课表课程",
                    titleColor = colors.systemRed,
                    icon = Icons.Rounded.DeleteOutline,
                    iconBgColor = colors.systemRed,
                    showChevron = false,
                    showDivider = false,
                    onClick = { showClearConfirm = true }
                )
            }
        }

        // About & Software Update Section (Apple iOS Settings style)
        item {
            val availableUpdate = uiState.updateState.availableUpdate
            AppleInsetGroupedSection(
                header = "软件更新与关于",
                footer = "长按桌面空白处可添加「苏农今日课表」或「苏农下节课提醒」两款桌面小组件，均已支持系统深浅色自动切换。"
            ) {
                AppleSettingsRow(
                    title = "软件更新",
                    subtitle = if (availableUpdate != null) {
                        "发现新版本 v${availableUpdate.versionName}，轻点同步升级"
                    } else {
                        "检查并同步电脑/云端发布的新版本"
                    },
                    icon = Icons.Rounded.SystemUpdate,
                    iconBgColor = colors.systemBlue,
                    showDivider = true,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (availableUpdate != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.systemRed)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "1",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            } else {
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    fontSize = 14.sp,
                                    color = colors.secondaryLabel
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                    },
                    onClick = onOpenSoftwareUpdate
                )
                AppleSettingsRow(
                    title = "版本信息",
                    valueText = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    icon = Icons.Rounded.Info,
                    iconBgColor = colors.secondaryLabel,
                    showChevron = false,
                    showDivider = false
                )
            }
        }
    }

    // Multi-Schedule Manager Sheet
    if (showScheduleManager) {
        ScheduleManagerSheet(
            schedules = uiState.schedules,
            activeId = uiState.activeScheduleId,
            onDismiss = { showScheduleManager = false },
            onSelect = {
                onSwitchSchedule(it)
                showScheduleManager = false
            },
            onCreate = onCreateSchedule,
            onDelete = onDeleteSchedule
        )
    }

    // Period Time Customizer Sheet
    if (showPeriodEditor) {
        PeriodTimeEditorSheet(
            initialPeriods = settings.periodTimes,
            onDismiss = { showPeriodEditor = false },
            onSave = {
                onUpdatePeriodTimes(it)
                showPeriodEditor = false
            },
            onReset = {
                onResetPeriodTimes()
                showPeriodEditor = false
            }
        )
    }

    // Clear Confirmation Dialog
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.secondaryBackground,
            title = { Text("清空当前课表？", fontWeight = FontWeight.Bold, color = colors.label) },
            text = {
                Text(
                    "将移除「${table.name}」中的所有 ${table.courses.size} 门课程，此操作不可撤销。",
                    color = colors.secondaryLabel
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearActiveCourses()
                }) {
                    Text("清空", color = colors.systemRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("取消", color = colors.systemBlue)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleManagerSheet(
    schedules: List<ScheduleTable>,
    activeId: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val colors = AppleTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var newName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp)
        ) {
            AppleSheetHeader(
                title = "多课表管理",
                cancelText = "完成",
                onCancel = onDismiss
            )
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AppleInsetGroupedSection(header = "已保存课表") {
                    schedules.forEachIndexed { idx, item ->
                        val isActive = item.id == activeId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(item.id) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    fontSize = 15.5.sp,
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                    color = colors.label
                                )
                                Text(
                                    text = "共 ${item.courses.size} 门课 · 起始日 ${item.semesterStartDate}",
                                    fontSize = 12.sp,
                                    color = colors.secondaryLabel
                                )
                            }
                            if (isActive) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "当前",
                                    tint = colors.systemBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else if (schedules.size > 1) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "删除",
                                    tint = colors.systemRed,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable { onDelete(item.id) }
                                )
                            }
                        }
                        if (idx < schedules.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 14.dp),
                                thickness = 0.5.dp,
                                color = colors.separator
                            )
                        }
                    }
                }

                // Create New Schedule Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        placeholder = { Text("输入新学期课表名称...") },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.secondaryBackground,
                            unfocusedContainerColor = colors.secondaryBackground,
                            focusedBorderColor = colors.systemBlue,
                            unfocusedBorderColor = colors.separator
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    ApplePillButton(
                        text = "新建",
                        icon = Icons.Rounded.Add,
                        enabled = newName.trim().isNotBlank(),
                        onClick = {
                            onCreate(newName.trim())
                            newName = ""
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodTimeEditorSheet(
    initialPeriods: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (List<PeriodTime>) -> Unit,
    onReset: () -> Unit
) {
    val colors = AppleTheme.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val editable = remember(initialPeriods) { mutableStateListOf<PeriodTime>().apply { addAll(initialPeriods) } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 26.dp)
        ) {
            AppleSheetHeader(
                title = "作息时间表",
                cancelText = "取消",
                confirmText = "保存",
                onCancel = onDismiss,
                onConfirm = { onSave(editable.toList()) }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "快捷作息模板或轻点单节微调：",
                    fontSize = 12.5.sp,
                    color = colors.secondaryLabel
                )
                Text(
                    text = "恢复默认",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.systemBlue,
                    modifier = Modifier.clickable(onClick = onReset)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PeriodPresetPill("标准 08:10") {
                    editable.clear()
                    editable.addAll(DefaultSzaiData.defaultPeriodTimes())
                }
                PeriodPresetPill("早八 08:00") {
                    editable.clear()
                    editable.addAll(DefaultSzaiData.earlyEightPeriodTimes())
                }
                PeriodPresetPill("冬令 08:20") {
                    editable.clear()
                    editable.addAll(DefaultSzaiData.winterPeriodTimes())
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(editable) { idx, p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.secondaryBackground)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "第 ${p.section} 节",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.label,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.width(68.dp)
                        )

                        Spacer(Modifier.weight(1f))

                        TimePill(p.startTime) {
                            val parts = p.startTime.split(":")
                            TimePickerDialog(
                                context,
                                { _, h, m ->
                                    editable[idx] = p.copy(startTime = String.format(Locale.US, "%02d:%02d", h, m))
                                },
                                parts.getOrNull(0)?.toIntOrNull() ?: 8,
                                parts.getOrNull(1)?.toIntOrNull() ?: 10,
                                true
                            ).show()
                        }

                        Text(
                            text = "  —  ",
                            fontSize = 13.sp,
                            color = colors.tertiaryLabel
                        )

                        TimePill(p.endTime) {
                            val parts = p.endTime.split(":")
                            TimePickerDialog(
                                context,
                                { _, h, m ->
                                    editable[idx] = p.copy(endTime = String.format(Locale.US, "%02d:%02d", h, m))
                                },
                                parts.getOrNull(0)?.toIntOrNull() ?: 8,
                                parts.getOrNull(1)?.toIntOrNull() ?: 55,
                                true
                            ).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodPresetPill(label: String, onClick: () -> Unit) {
    val colors = AppleTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.systemBlue.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.systemBlue
        )
    }
}

@Composable
private fun TimePill(time: String, onClick: () -> Unit) {
    val colors = AppleTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(colors.systemBlue.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = time,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.systemBlue,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}
