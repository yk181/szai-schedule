package cn.edu.szai.schedule.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.szai.schedule.R
import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.CountdownEvent
import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.PeriodTime
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.model.ScheduleTable
import cn.edu.szai.schedule.parser.WeekParser
import cn.edu.szai.schedule.ui.components.ApplePillButton
import cn.edu.szai.schedule.ui.components.AppleSegmentedControl
import cn.edu.szai.schedule.ui.components.AppleSheetHeader
import cn.edu.szai.schedule.ui.components.AppleSheetShape
import cn.edu.szai.schedule.ui.components.LocalHapticsEnabled
import cn.edu.szai.schedule.ui.theme.AppleTheme
import cn.edu.szai.schedule.viewmodel.ScheduleUiState
import cn.edu.szai.schedule.viewmodel.ScheduleViewMode
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

private val TIME_RAIL_WIDTH = 42.dp
private val SECTION_HEIGHT = 60.dp
private val BREAK_BAND_HEIGHT = 18.dp

private fun sectionTopDp(section: Int): Dp {
    val s = section.coerceAtLeast(1)
    var offset = SECTION_HEIGHT * (s - 1)
    if (s > 4) offset += BREAK_BAND_HEIGHT
    if (s > 8) offset += BREAK_BAND_HEIGHT
    return offset
}

private fun sectionSpanHeightDp(startSection: Int, endSection: Int): Dp {
    val s = startSection.coerceAtLeast(1)
    val e = endSection.coerceAtLeast(s)
    return (sectionTopDp(e) + SECTION_HEIGHT) - sectionTopDp(s)
}

private fun totalGridHeightDp(totalSections: Int): Dp =
    sectionTopDp(totalSections) + SECTION_HEIGHT

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    uiState: ScheduleUiState,
    onSelectWeek: (Int) -> Unit,
    onJumpCurrentWeek: () -> Unit,
    onSetViewMode: (ScheduleViewMode) -> Unit,
    onAddCourse: (defaultDay: Int, defaultSection: Int) -> Unit,
    onClickCourseSlot: (List<Course>) -> Unit,
    onOpenSearch: () -> Unit,
    onExportWeekImage: () -> Unit,
    onAddCountdown: () -> Unit,
    onEditCountdown: (CountdownEvent) -> Unit,
    onGoImport: () -> Unit
) {
    val colors = AppleTheme.colors
    val table = uiState.activeSchedule
    val settings = uiState.settings
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current

    var showWeekPicker by remember { mutableStateOf(false) }

    // Load optional custom Liquid Glass wallpaper bitmap once per path
    val wallpaperBitmap = remember(settings.backgroundImagePath) {
        val path = settings.backgroundImagePath
        if (path.isNotBlank() && File(path).exists()) {
            try {
                BitmapFactory.decodeFile(path)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        } else null
    }
    val hasWallpaper = wallpaperBitmap != null

    val totalWeeks = table.totalWeeks.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = (uiState.selectedWeek - 1).coerceIn(0, totalWeeks - 1),
        pageCount = { totalWeeks }
    )

    // Keep ViewModel and Pager cleanly synchronized
    LaunchedEffect(pagerState.currentPage) {
        val pageWeek = pagerState.currentPage + 1
        if (pageWeek != uiState.selectedWeek) {
            onSelectWeek(pageWeek)
        }
    }
    LaunchedEffect(uiState.selectedWeek, totalWeeks) {
        val targetPage = (uiState.selectedWeek - 1).coerceIn(0, totalWeeks - 1)
        if (pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    val weekMonday = remember(table.semesterStartDate, uiState.selectedWeek) {
        ScheduleDateUtils.dateForWeekAndDay(table.semesterStartDate, uiState.selectedWeek, 1)
    }
    val headerMonthLabel = "${weekMonday.get(Calendar.YEAR)}年${weekMonday.get(Calendar.MONTH) + 1}月"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Optional Liquid Glass Custom Wallpaper Layer
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (settings.backgroundBlurDp > 0.5f) Modifier.blur(settings.backgroundBlurDp.dp)
                        else Modifier
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        (if (colors.isDark) Color.Black else Color.White)
                            .copy(alpha = settings.backgroundScrimAlpha.coerceIn(0f, 0.78f))
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // =====================================================================
            // APPLE NAVIGATION BAR HEADER (REFINED COMPACT PROPORTIONS)
            // =====================================================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (hasWallpaper) colors.glassSurface.copy(alpha = 0.72f) else Color.Transparent)
                    .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showWeekPicker = true }
                        .padding(end = 4.dp, top = 1.dp, bottom = 1.dp)
                ) {
                    Text(
                        text = "第 ${uiState.selectedWeek} 周",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = colors.label,
                        maxLines = 1,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "选择周次",
                        tint = colors.secondaryLabel,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    if (uiState.selectedWeek == uiState.currentWeek) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.systemGreen.copy(alpha = 0.15f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "本周",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.systemGreen
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.systemBlue.copy(alpha = 0.14f))
                                .clickable { onJumpCurrentWeek() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "回本周",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.systemBlue
                            )
                        }
                    }
                }
                Spacer(Modifier.height(1.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_szai_emblem),
                        contentDescription = "校徽",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "$headerMonthLabel · ${table.name}",
                        fontSize = 11.5.sp,
                        color = colors.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            // Segmented Week / Today toggle
            AppleSegmentedControl(
                options = listOf("周", "今日"),
                selectedIndex = if (uiState.viewMode == ScheduleViewMode.WEEK) 0 else 1,
                onSelect = { idx ->
                    onSetViewMode(if (idx == 0) ScheduleViewMode.WEEK else ScheduleViewMode.TODAY)
                },
                modifier = Modifier.width(82.dp),
                height = 29.dp
            )

            Spacer(Modifier.width(5.dp))

            // Quick Search button
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.segmentedTrack)
                    .clickable {
                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenSearch()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "搜索课程",
                    tint = colors.label,
                    modifier = Modifier.size(17.dp)
                )
            }

            Spacer(Modifier.width(5.dp))

            // Add course button (iOS circular pill)
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.systemBlue.copy(alpha = 0.14f))
                    .clickable {
                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAddCourse(uiState.todayDayOfWeek, 1)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "添加课程",
                    tint = colors.systemBlue,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // =====================================================================
        // MAIN BODY (WEEK GRID vs TODAY AGENDA)
        // =====================================================================
        AnimatedContent(
            targetState = uiState.viewMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "scheduleMode"
        ) { mode ->
            when (mode) {
                ScheduleViewMode.WEEK -> {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIndex ->
                        val weekNum = pageIndex + 1
                        WeekGridPage(
                            table = table,
                            settings = settings,
                            week = weekNum,
                            isCurrentWeek = weekNum == uiState.currentWeek,
                            todayDayOfWeek = uiState.todayDayOfWeek,
                            currentMinutesOfDay = uiState.currentMinutesOfDay,
                            hasWallpaper = hasWallpaper,
                            onClickCourseSlot = { list ->
                                if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onClickCourseSlot(list)
                            },
                            onTapEmptySlot = { day, section -> onAddCourse(day, section) }
                        )
                    }
                }
                ScheduleViewMode.TODAY -> {
                    TodayAgendaView(
                        table = table,
                        settings = settings,
                        countdowns = uiState.countdowns,
                        selectedWeek = uiState.selectedWeek,
                        currentWeek = uiState.currentWeek,
                        todayDayOfWeek = uiState.todayDayOfWeek,
                        currentMinutesOfDay = uiState.currentMinutesOfDay,
                        hasWallpaper = hasWallpaper,
                        onClickCourse = { course ->
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClickCourseSlot(listOf(course))
                        },
                        onAddCountdown = onAddCountdown,
                        onEditCountdown = onEditCountdown,
                        onGoImport = onGoImport
                    )
                }
            }
        }
        }
    }

    // =========================================================================
    // WEEK PICKER BOTTOM SHEET
    // =========================================================================
    if (showWeekPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showWeekPicker = false },
            sheetState = sheetState,
            shape = AppleSheetShape,
            containerColor = colors.background,
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp)
            ) {
                AppleSheetHeader(
                    title = "切换教学周",
                    cancelText = "关闭",
                    confirmText = "回到第${uiState.currentWeek}周",
                    onCancel = { showWeekPicker = false },
                    onConfirm = {
                        showWeekPicker = false
                        scope.launch {
                            onJumpCurrentWeek()
                        }
                    }
                )
                Spacer(Modifier.height(14.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(230.dp)
                ) {
                    items((1..totalWeeks).toList()) { w ->
                        val isSelected = w == uiState.selectedWeek
                        val isCur = w == uiState.currentWeek
                        val weekCourseCount = table.courses.count { it.isInWeek(w) }
                        Box(
                            modifier = Modifier
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isSelected -> colors.systemBlue
                                        else -> colors.secondaryBackground
                                    }
                                )
                                .border(
                                    width = if (isCur && !isSelected) 1.2.dp else 0.5.dp,
                                    color = if (isCur && !isSelected) colors.systemRed else colors.separator.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectWeek(w)
                                    showWeekPicker = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "第${w}周",
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected || isCur) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else colors.label,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                Text(
                                    text = if (isCur) "本周" else "${weekCourseCount}节",
                                    fontSize = 9.5.sp,
                                    color = when {
                                        isSelected -> Color.White.copy(alpha = 0.85f)
                                        isCur -> colors.systemRed
                                        else -> colors.secondaryLabel
                                    }
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                ApplePillButton(
                    text = "保存第 ${uiState.selectedWeek} 周高清课表长图到相册",
                    icon = Icons.Rounded.Image,
                    containerColor = colors.systemBlue.copy(alpha = 0.13f),
                    contentColor = colors.systemBlue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    onClick = {
                        showWeekPicker = false
                        onExportWeekImage()
                    }
                )
            }
        }
    }
}

@Composable
private fun WeekGridPage(
    table: ScheduleTable,
    settings: AppSettings,
    week: Int,
    isCurrentWeek: Boolean,
    todayDayOfWeek: Int,
    currentMinutesOfDay: Int,
    hasWallpaper: Boolean,
    onClickCourseSlot: (List<Course>) -> Unit,
    onTapEmptySlot: (day: Int, section: Int) -> Unit
) {
    val colors = AppleTheme.colors
    val dayCount = if (settings.showWeekend) 7 else 5
    val totalSections = settings.dailySections.coerceIn(8, 12)
    val todayCal = remember { Calendar.getInstance() }
    val mondayCal = remember(table.semesterStartDate, week) {
        ScheduleDateUtils.dateForWeekAndDay(table.semesterStartDate, week, 1)
    }
    val monthNumber = mondayCal.get(Calendar.MONTH) + 1

    // Partition courses into current week vs non-current week
    val activeCourses = remember(table.courses, week, dayCount) {
        table.courses.filter { it.dayOfWeek <= dayCount && it.isInWeek(week) }
    }
    val ghostCourses = remember(table.courses, week, dayCount, settings.showNonCurrentWeek) {
        if (!settings.showNonCurrentWeek) emptyList()
        else table.courses.filter { c ->
            c.dayOfWeek <= dayCount && !c.isInWeek(week) && activeCourses.none { act ->
                act.dayOfWeek == c.dayOfWeek &&
                    act.startSection <= c.endSection &&
                    act.endSection >= c.startSection
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // =====================================================================
        // STICKY APPLE CALENDAR WEEKDAY HEADER STRIP
        // =====================================================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (hasWallpaper) colors.glassSurface.copy(alpha = 0.72f) else colors.secondaryBackground)
                .padding(top = 6.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left month label in gutter
            Box(
                modifier = Modifier.width(TIME_RAIL_WIDTH),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${monthNumber}月",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }

            for (day in 1..dayCount) {
                val dateCal = remember(table.semesterStartDate, week, day) {
                    ScheduleDateUtils.dateForWeekAndDay(table.semesterStartDate, week, day)
                }
                val isToday = ScheduleDateUtils.isSameDay(dateCal, todayCal)
                val dayNum = dateCal.get(Calendar.DAY_OF_MONTH)

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = ScheduleDateUtils.dayOfWeekShortLabel(day),
                        fontSize = 10.5.sp,
                        fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isToday) colors.systemRed else colors.secondaryLabel,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isToday) colors.systemRed else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$dayNum",
                            fontSize = 11.5.sp,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                            color = if (isToday) Color.White else colors.label,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)

        // =====================================================================
        // SCROLLABLE TIMETABLE GRID
        // =====================================================================
        val scrollState = rememberScrollState()
        val totalGridHeight = totalGridHeightDp(totalSections)

        Row(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = 14.dp)
        ) {
            // Left Period / Time Rail (with synchronized Noon & Evening break bands)
            Column(
                modifier = Modifier
                    .width(TIME_RAIL_WIDTH)
                    .height(totalGridHeight)
                    .background(
                        if (hasWallpaper) colors.glassSurface.copy(alpha = 0.56f)
                        else colors.secondaryBackground.copy(alpha = 0.72f)
                    )
            ) {
                for (sec in 1..totalSections) {
                    val period = settings.periodTimes.firstOrNull { it.section == sec }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SECTION_HEIGHT),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$sec",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.label,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            if (period != null) {
                                Text(
                                    text = period.startTime,
                                    fontSize = 8.5.sp,
                                    color = colors.secondaryLabel,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                Text(
                                    text = period.endTime,
                                    fontSize = 8.sp,
                                    color = colors.tertiaryLabel,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                        if (sec < totalSections && sec != 4 && sec != 8) {
                            HorizontalDivider(
                                modifier = Modifier.align(Alignment.BottomCenter),
                                thickness = 0.5.dp,
                                color = colors.gridLine
                            )
                        }
                    }
                    // Synchronized Noon / Evening break micro-band in Time Rail
                    if ((sec == 4 || sec == 8) && sec < totalSections) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(BREAK_BAND_HEIGHT)
                                .background(colors.segmentedTrack.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (sec == 4) "午休" else "晚间",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.tertiaryLabel
                            )
                        }
                    }
                }
            }

            // Right Day Columns + Overlaid Apple Course Cards
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .height(totalGridHeight)
                    .background(if (hasWallpaper) Color.Transparent else colors.background)
            ) {
                val colWidth: Dp = maxWidth / dayCount

                // 1. Subtle Grid Lines + Tap-to-add Empty Cells + Break Micro-Bands
                Column(modifier = Modifier.fillMaxSize()) {
                    for (sec in 1..totalSections) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(SECTION_HEIGHT)
                        ) {
                            for (day in 1..dayCount) {
                                val isTodayCol = isCurrentWeek && day == todayDayOfWeek
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .background(
                                            if (isTodayCol) colors.systemBlue.copy(alpha = if (colors.isDark) 0.055f else 0.032f)
                                            else Color.Transparent
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { onTapEmptySlot(day, sec) }
                                ) {
                                    // Whisper-light vertical hairline
                                    if (day < dayCount) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .width(0.5.dp)
                                                .fillMaxHeight()
                                                .background(colors.gridLine.copy(alpha = 0.65f))
                                        )
                                    }
                                    if (sec < totalSections && sec != 4 && sec != 8) {
                                        HorizontalDivider(
                                            modifier = Modifier.align(Alignment.BottomCenter),
                                            thickness = 0.5.dp,
                                            color = colors.gridLine
                                        )
                                    }
                                }
                            }
                        }

                        if ((sec == 4 || sec == 8) && sec < totalSections) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(BREAK_BAND_HEIGHT)
                                    .background(colors.segmentedTrack.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                HorizontalDivider(
                                    modifier = Modifier.align(Alignment.TopCenter),
                                    thickness = 0.5.dp,
                                    color = colors.gridLine
                                )
                                Text(
                                    text = if (sec == 4) "— 午 休 —" else "— 晚 间 课 程 —",
                                    fontSize = 8.5.sp,
                                    letterSpacing = 1.sp,
                                    color = colors.tertiaryLabel
                                )
                                HorizontalDivider(
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                    thickness = 0.5.dp,
                                    color = colors.gridLine
                                )
                            }
                        }
                    }
                }

                // 2. Non-current-week Ghost Course Cards
                ghostCourses.forEach { course ->
                    val startClamped = course.startSection.coerceIn(1, totalSections)
                    val endClamped = course.endSection.coerceIn(startClamped, totalSections)
                    val topOffset = sectionTopDp(startClamped)
                    val cardHeight = sectionSpanHeightDp(startClamped, endClamped)
                    val leftOffset = colWidth * (course.dayOfWeek - 1)

                    AppleCourseCard(
                        course = course,
                        isGhost = true,
                        conflictCount = 0,
                        cardAlpha = settings.courseCardAlpha,
                        modifier = Modifier
                            .offset(x = leftOffset, y = topOffset)
                            .width(colWidth)
                            .height(cardHeight)
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                        onClick = { onClickCourseSlot(listOf(course)) }
                    )
                }

                // 3. Active Current-Week Course Cards (with full overlap switching support)
                val renderedSlots = mutableSetOf<String>()
                activeCourses.forEach { course ->
                    val slotKey = "${course.dayOfWeek}-${course.startSection}"
                    if (slotKey in renderedSlots) return@forEach
                    renderedSlots.add(slotKey)

                    val overlappingList = activeCourses.filter {
                        it.dayOfWeek == course.dayOfWeek &&
                            it.startSection <= course.endSection &&
                            it.endSection >= course.startSection
                    }
                    val overlapping = (overlappingList.size - 1).coerceAtLeast(0)

                    val startClamped = course.startSection.coerceIn(1, totalSections)
                    val endClamped = course.endSection.coerceIn(startClamped, totalSections)
                    val topOffset = sectionTopDp(startClamped)
                    val cardHeight = sectionSpanHeightDp(startClamped, endClamped)
                    val leftOffset = colWidth * (course.dayOfWeek - 1)

                    AppleCourseCard(
                        course = course,
                        isGhost = false,
                        conflictCount = overlapping,
                        cardAlpha = settings.courseCardAlpha,
                        modifier = Modifier
                            .offset(x = leftOffset, y = topOffset)
                            .width(colWidth)
                            .height(cardHeight)
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                        onClick = { onClickCourseSlot(overlappingList) }
                    )
                }

                // 4. Live Apple Calendar Red Current-Time Indicator Line
                if (isCurrentWeek && todayDayOfWeek <= dayCount) {
                    val timeOffsetDp = computeTimeIndicatorOffsetDp(
                        minutesOfDay = currentMinutesOfDay,
                        periods = settings.periodTimes.take(totalSections)
                    )
                    if (timeOffsetDp != null) {
                        val todayX = colWidth * (todayDayOfWeek - 1)
                        Row(
                            modifier = Modifier
                                .offset(x = todayX - 3.dp, y = timeOffsetDp - 3.dp)
                                .width(colWidth + 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.systemRed)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(1.5.dp)
                                    .background(colors.systemRed)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Iconic iOS 26/27 Apple Calendar event block with subtle spring scale-on-press feedback. */
@Composable
private fun AppleCourseCard(
    course: Course,
    isGhost: Boolean,
    conflictCount: Int,
    cardAlpha: Float = 1f,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = AppleTheme.colors
    val palette = colors.coursePalettes[course.colorIndex.mod(colors.coursePalettes.size)]
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "courseScale"
    )

    val clampedAlpha = cardAlpha.coerceIn(0.45f, 1f)
    val bg = if (isGhost) colors.ghostFill else palette.container.copy(alpha = palette.container.alpha * clampedAlpha)
    val barColor = if (isGhost) colors.ghostText.copy(alpha = 0.45f) else palette.accent
    val titleColor = if (isGhost) colors.ghostText else palette.onContainer
    val subColor = if (isGhost) colors.ghostText.copy(alpha = 0.78f) else palette.subText
    val borderColor = if (isGhost) colors.separator.copy(alpha = 0.4f) else palette.border

    Box(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(8.5.dp))
            .background(bg)
            .border(0.6.dp, borderColor, RoundedCornerShape(8.5.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        // Left Apple Calendar Vertical Accent Bar
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .padding(vertical = 4.dp, horizontal = 3.dp)
                .width(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(barColor)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 7.dp, end = 3.dp, top = 3.5.dp, bottom = 3.5.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                if (isGhost) {
                    Text(
                        text = "非本周",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.ghostText,
                        maxLines = 1
                    )
                }
                Text(
                    text = course.name,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    lineHeight = 12.5.sp,
                    maxLines = if (course.spanCount() >= 2) 4 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column {
                if (course.location.isNotBlank()) {
                    Text(
                        text = "@${course.location}",
                        fontSize = 8.8.sp,
                        fontWeight = FontWeight.Medium,
                        color = subColor,
                        lineHeight = 10.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (course.spanCount() >= 2 && course.teacher.isNotBlank() && !isGhost) {
                    Text(
                        text = course.teacher,
                        fontSize = 8.2.sp,
                        color = subColor.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (conflictCount > 0 && !isGhost) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.accent)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "+$conflictCount",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

private fun computeTimeIndicatorOffsetDp(
    minutesOfDay: Int,
    periods: List<PeriodTime>
): Dp? {
    if (periods.isEmpty()) return null
    val firstStart = periods.first().startMinutes()
    val lastEnd = periods.last().endMinutes()
    if (minutesOfDay < firstStart - 20 || minutesOfDay > lastEnd + 20) return null

    for (i in periods.indices) {
        val sec = i + 1
        val p = periods[i]
        val start = p.startMinutes()
        val end = p.endMinutes().coerceAtLeast(start + 1)
        if (minutesOfDay in start..end) {
            val frac = (minutesOfDay - start).toFloat() / (end - start).toFloat()
            return sectionTopDp(sec) + SECTION_HEIGHT * frac
        }
        if (i + 1 < periods.size) {
            val nextStart = periods[i + 1].startMinutes()
            if (minutesOfDay in end until nextStart) {
                val gapFrac = (minutesOfDay - end).toFloat() / (nextStart - end).coerceAtLeast(1).toFloat()
                val gapTop = sectionTopDp(sec) + SECTION_HEIGHT
                val nextTop = sectionTopDp(sec + 1)
                return gapTop + (nextTop - gapTop) * gapFrac
            }
        }
    }
    return if (minutesOfDay < firstStart) 2.dp else totalGridHeightDp(periods.size) - 2.dp
}

// =============================================================================
// TODAY / AGENDA VIEW (APPLE CALENDAR DAY EXPERIENCE)
// =============================================================================

@Composable
private fun TodayAgendaView(
    table: ScheduleTable,
    settings: AppSettings,
    countdowns: List<CountdownEvent>,
    selectedWeek: Int,
    currentWeek: Int,
    todayDayOfWeek: Int,
    currentMinutesOfDay: Int,
    hasWallpaper: Boolean,
    onClickCourse: (Course) -> Unit,
    onAddCountdown: () -> Unit,
    onEditCountdown: (CountdownEvent) -> Unit,
    onGoImport: () -> Unit
) {
    val colors = AppleTheme.colors
    var selectedDay by remember(selectedWeek) { mutableIntStateOf(todayDayOfWeek) }
    val todayCal = remember { Calendar.getInstance() }

    val dayCourses = remember(table.courses, selectedWeek, selectedDay) {
        table.courses
            .filter { it.dayOfWeek == selectedDay && it.isInWeek(selectedWeek) }
            .sortedBy { it.startSection }
    }

    val isViewingToday = selectedWeek == currentWeek && selectedDay == todayDayOfWeek

    val completedCount = remember(dayCourses, isViewingToday, currentMinutesOfDay, settings.periodTimes) {
        if (!isViewingToday) 0
        else dayCourses.count { c ->
            val e = settings.periodTimes.firstOrNull { it.section == c.endSection }?.endMinutes() ?: 0
            currentMinutesOfDay > e
        }
    }

    // Structured iOS 27 Health/Calendar Summary Status (Badge, Headline, Subtitle, Accent, IsPulsing)
    data class TodaySummaryData(
        val badge: String,
        val headline: String,
        val detail: String,
        val accent: Color,
        val isPulsing: Boolean
    )

    val summary = remember(dayCourses, isViewingToday, currentMinutesOfDay, settings.periodTimes, colors) {
        if (!isViewingToday) {
            TodaySummaryData(
                badge = ScheduleDateUtils.dayOfWeekShortLabel(selectedDay),
                headline = if (dayCourses.isEmpty()) "当日无排课" else "共 ${dayCourses.size} 门课程",
                detail = "第 $selectedWeek 周 · ${ScheduleDateUtils.dayOfWeekFullLabel(selectedDay)}",
                accent = colors.systemBlue,
                isPulsing = false
            )
        } else if (dayCourses.isEmpty()) {
            TodaySummaryData(
                badge = "轻松日",
                headline = "今日暂无排课",
                detail = "自由安排自习、社团或休息时间",
                accent = colors.systemGreen,
                isPulsing = false
            )
        } else {
            val ongoing = dayCourses.firstOrNull { c ->
                val s = settings.periodTimes.firstOrNull { it.section == c.startSection }?.startMinutes() ?: 0
                val e = settings.periodTimes.firstOrNull { it.section == c.endSection }?.endMinutes() ?: 0
                currentMinutesOfDay in s..e
            }
            if (ongoing != null) {
                val endMin = settings.periodTimes.firstOrNull { it.section == ongoing.endSection }?.endMinutes() ?: currentMinutesOfDay
                val remain = (endMin - currentMinutesOfDay).coerceAtLeast(1)
                val room = if (ongoing.location.isNotBlank()) " · ${ongoing.location}" else ""
                TodaySummaryData(
                    badge = "上课中",
                    headline = "距下课 $remain 分钟",
                    detail = "${ongoing.name}$room",
                    accent = colors.systemGreen,
                    isPulsing = true
                )
            } else {
                val next = dayCourses.firstOrNull { c ->
                    val s = settings.periodTimes.firstOrNull { it.section == c.startSection }?.startMinutes() ?: 0
                    s > currentMinutesOfDay
                }
                if (next != null) {
                    val startMin = settings.periodTimes.firstOrNull { it.section == next.startSection }?.startMinutes() ?: currentMinutesOfDay
                    val diff = startMin - currentMinutesOfDay
                    val timeHeadline = if (diff >= 60) "${diff / 60} 小时 ${diff % 60} 分钟后" else "$diff 分钟后上课"
                    val room = if (next.location.isNotBlank()) " · ${next.location}" else ""
                    TodaySummaryData(
                        badge = "即将开始",
                        headline = timeHeadline,
                        detail = "${next.name}$room",
                        accent = colors.systemBlue,
                        isPulsing = false
                    )
                } else {
                    TodaySummaryData(
                        badge = "已结课",
                        headline = "今日课程已全部结束",
                        detail = "今天共完成 ${dayCourses.size} 门课程，辛苦啦",
                        accent = colors.secondaryLabel,
                        isPulsing = false
                    )
                }
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "liveDot")
    val liveDotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dotAlpha"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        // 1. iOS 27 Health/Calendar Liquid Glass Elevated Summary Card
        item {
            val rimBrush = if (colors.isDark) {
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f)))
            } else {
                Brush.verticalGradient(listOf(Color.White, colors.separator.copy(alpha = 0.5f)))
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (hasWallpaper) colors.glassSurface else colors.secondaryBackground)
                    .border(0.75.dp, rimBrush, RoundedCornerShape(18.dp))
                    .padding(15.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_szai_emblem),
                            contentDescription = "校徽",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "${settings.schoolName} · 第${selectedWeek}周",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // Status Pill with live breathing dot
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(summary.accent.copy(alpha = 0.13f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    summary.accent.copy(alpha = if (summary.isPulsing) liveDotAlpha else 1f)
                                )
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = summary.badge,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = summary.accent
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = summary.headline,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    color = colors.label,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = summary.detail,
                    fontSize = 13.sp,
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Apple Health-inspired Daily Course Progress Bar
                if (isViewingToday && dayCourses.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    val progress = (completedCount.toFloat() / dayCourses.size.toFloat()).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "今日课程进度",
                            fontSize = 11.sp,
                            color = colors.secondaryLabel
                        )
                        Text(
                            text = "已完成 $completedCount / ${dayCourses.size} 节",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.systemBlue,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(colors.segmentedTrack)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.coerceAtLeast(if (completedCount == 0) 0.04f else progress))
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(listOf(colors.systemBlue, colors.systemGreen))
                                )
                        )
                    }
                }
            }
        }

        // 1.5 iOS 27 Lock-Screen Style Exam & Milestone Countdown Strip
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(countdowns, key = { it.id }) { ev ->
                    val pal = colors.coursePalettes[ev.colorIndex.mod(colors.coursePalettes.size)]
                    val days = ScheduleDateUtils.daysUntil(ev.targetDate)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (hasWallpaper) colors.glassSurface else colors.secondaryBackground)
                            .border(0.6.dp, pal.border, RoundedCornerShape(14.dp))
                            .clickable { onEditCountdown(ev) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = when {
                                    days > 0 -> "$days"
                                    days == 0 -> "今"
                                    else -> "${-days}"
                                },
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = pal.accent,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            Text(
                                text = if (days == 0) "天" else if (days > 0) "天" else "天前",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = pal.accent.copy(alpha = 0.85f),
                                modifier = Modifier.padding(start = 1.dp, bottom = 3.dp)
                            )
                        }
                        Spacer(Modifier.width(9.dp))
                        Column {
                            Text(
                                text = ev.title,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.label,
                                maxLines = 1
                            )
                            Text(
                                text = ev.targetDate.substring(5),
                                fontSize = 10.5.sp,
                                color = colors.secondaryLabel,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier
                            .height(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (hasWallpaper) colors.glassSurface else colors.secondaryBackground)
                            .border(0.5.dp, colors.separator.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onAddCountdown)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "添加倒数日",
                            tint = colors.systemBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "加倒数日",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.systemBlue
                        )
                    }
                }
            }
        }

        // 2. Horizontal 7-Day Selector Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (hasWallpaper) colors.glassSurface else colors.secondaryBackground)
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                for (day in 1..7) {
                    val dateCal = ScheduleDateUtils.dateForWeekAndDay(table.semesterStartDate, selectedWeek, day)
                    val isToday = ScheduleDateUtils.isSameDay(dateCal, todayCal)
                    val isSelected = day == selectedDay
                    val hasClass = table.courses.any { it.dayOfWeek == day && it.isInWeek(selectedWeek) }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) colors.systemBlue.copy(alpha = 0.12f) else Color.Transparent
                            )
                            .clickable { selectedDay = day }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = ScheduleDateUtils.dayOfWeekShortLabel(day).removePrefix("周"),
                            fontSize = 11.sp,
                            color = if (isSelected) colors.systemBlue else colors.secondaryLabel
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isToday -> colors.systemRed
                                        isSelected -> colors.systemBlue
                                        else -> Color.Transparent
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${dateCal.get(Calendar.DAY_OF_MONTH)}",
                                fontSize = 13.sp,
                                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isToday || isSelected) Color.White else colors.label,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .size(4.5.dp)
                                .clip(CircleShape)
                                .background(if (hasClass) colors.systemBlue else Color.Transparent)
                        )
                    }
                }
            }
        }

        // 3. Agenda Timeline Course Cards
        if (dayCourses.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.secondaryBackground)
                        .padding(vertical = 42.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "这一天暂无课程",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.label
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (table.courses.isEmpty()) "你可以从苏州农职院教务系统一键导入全学期课表" else "享受轻松自由的课余时间吧",
                        fontSize = 13.5.sp,
                        color = colors.secondaryLabel,
                        textAlign = TextAlign.Center
                    )
                    if (table.courses.isEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        ApplePillButton(
                            text = "前往教务系统导入",
                            icon = Icons.Rounded.CloudDownload,
                            onClick = onGoImport
                        )
                    }
                }
            }
        } else {
            items(dayCourses, key = { it.id }) { course ->
                val palette = colors.coursePalettes[course.colorIndex.mod(colors.coursePalettes.size)]
                val startP = settings.periodTimes.firstOrNull { it.section == course.startSection }
                val endP = settings.periodTimes.firstOrNull { it.section == course.endSection }
                val timeText = if (startP != null && endP != null) {
                    "${startP.startTime} - ${endP.endTime}"
                } else {
                    "第 ${course.startSection}-${course.endSection} 节"
                }

                val statusBadge: Pair<String, Color>? = if (isViewingToday && startP != null && endP != null) {
                    when {
                        currentMinutesOfDay in startP.startMinutes()..endP.endMinutes() -> "上课中" to colors.systemGreen
                        currentMinutesOfDay > endP.endMinutes() -> "已结束" to colors.secondaryLabel
                        else -> null
                    }
                } else null

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.secondaryBackground)
                        .border(0.5.dp, colors.separator.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                        .clickable { onClickCourse(course) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Accent Color Vertical Pill
                    Box(
                        modifier = Modifier
                            .width(4.5.dp)
                            .height(58.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette.accent)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = course.name,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (statusBadge != null) {
                                Spacer(Modifier.width(7.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(statusBadge.second.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                ) {
                                    Text(
                                        text = statusBadge.first,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = statusBadge.second
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.AccessTime,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "$timeText（第${course.startSection}-${course.endSection}节）",
                                    fontSize = 12.sp,
                                    color = colors.secondaryLabel,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (course.location.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = colors.secondaryLabel,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = course.location,
                                        fontSize = 11.5.sp,
                                        color = colors.secondaryLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (course.teacher.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = colors.secondaryLabel,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = course.teacher,
                                        fontSize = 11.5.sp,
                                        color = colors.secondaryLabel
                                    )
                                }
                            }
                            Text(
                                text = WeekParser.formatWeeks(course.weeks),
                                fontSize = 11.sp,
                                color = colors.tertiaryLabel
                            )
                        }
                    }
                }
            }
        }
    }
}
