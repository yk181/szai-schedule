package cn.edu.szai.schedule.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.PeriodTime
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.parser.WeekParser
import cn.edu.szai.schedule.ui.components.AppleInsetGroupedSection
import cn.edu.szai.schedule.ui.components.ApplePillButton
import cn.edu.szai.schedule.ui.components.AppleSheetHeader
import cn.edu.szai.schedule.ui.theme.AppleTheme
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailSheet(
    course: Course,
    periodTimes: List<PeriodTime>,
    onDismiss: () -> Unit,
    onEdit: (Course) -> Unit,
    onDelete: (Course) -> Unit
) {
    val colors = AppleTheme.colors
    val palette = colors.coursePalettes[course.colorIndex.mod(colors.coursePalettes.size)]
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val startP = periodTimes.firstOrNull { it.section == course.startSection }
    val endP = periodTimes.firstOrNull { it.section == course.endSection }
    val clockStr = if (startP != null && endP != null) " (${startP.startTime} - ${endP.endTime})" else ""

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
                title = "课程详情",
                cancelText = "关闭",
                confirmText = "编辑",
                onCancel = onDismiss,
                onConfirm = { onEdit(course) }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero Course Banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.container)
                        .border(0.75.dp, palette.border, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(44.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette.accent)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = course.name,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.onContainer
                        )
                        if (course.credit.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "学分 ${course.credit}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.subText
                            )
                        }
                    }
                }

                // Detail Grouped Card
                AppleInsetGroupedSection {
                    DetailInfoRow(
                        icon = Icons.Rounded.AccessTime,
                        iconColor = colors.systemBlue,
                        label = "时间",
                        value = "${ScheduleDateUtils.dayOfWeekFullLabel(course.dayOfWeek)} · 第${course.startSection}-${course.endSection}节$clockStr",
                        showDivider = true
                    )
                    DetailInfoRow(
                        icon = Icons.Rounded.LocationOn,
                        iconColor = colors.systemGreen,
                        label = "地点",
                        value = course.location.ifBlank { "未填写教室" },
                        showDivider = true
                    )
                    DetailInfoRow(
                        icon = Icons.Rounded.Person,
                        iconColor = colors.systemOrange,
                        label = "教师",
                        value = course.teacher.ifBlank { "未填写教师" },
                        showDivider = true
                    )
                    DetailInfoRow(
                        icon = Icons.Rounded.CalendarToday,
                        iconColor = colors.systemPurple,
                        label = "周次",
                        value = WeekParser.formatWeeks(course.weeks),
                        showDivider = course.note.isNotBlank()
                    )
                    if (course.note.isNotBlank()) {
                        DetailInfoRow(
                            icon = Icons.Rounded.Notes,
                            iconColor = colors.systemTeal,
                            label = "备注",
                            value = course.note,
                            showDivider = false
                        )
                    }
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ApplePillButton(
                        text = "编辑课程",
                        icon = Icons.Rounded.Edit,
                        containerColor = colors.systemBlue.copy(alpha = 0.13f),
                        contentColor = colors.systemBlue,
                        modifier = Modifier.weight(1f),
                        onClick = { onEdit(course) }
                    )
                    ApplePillButton(
                        text = "删除",
                        icon = Icons.Rounded.DeleteOutline,
                        containerColor = colors.systemRed.copy(alpha = 0.13f),
                        contentColor = colors.systemRed,
                        modifier = Modifier.weight(0.75f),
                        onClick = { onDelete(course) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailInfoRow(
    icon: ImageVector,
    iconColor: Color,
    label: String,
    value: String,
    showDivider: Boolean
) {
    val colors = AppleTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.5.dp))
                    .background(iconColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(Modifier.width(11.dp))
            Text(
                text = label,
                fontSize = 13.5.sp,
                color = colors.secondaryLabel,
                modifier = Modifier.width(38.dp)
            )
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = colors.label,
                modifier = Modifier.weight(1f)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 50.dp),
                thickness = 0.5.dp,
                color = colors.separator
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CourseEditSheet(
    initialCourse: Course?,
    defaultDay: Int,
    defaultSection: Int,
    totalWeeks: Int,
    dailySections: Int,
    periodTimes: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (Course) -> Unit
) {
    val colors = AppleTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = initialCourse != null

    var name by remember { mutableStateOf(initialCourse?.name.orEmpty()) }
    var location by remember { mutableStateOf(initialCourse?.location.orEmpty()) }
    var teacher by remember { mutableStateOf(initialCourse?.teacher.orEmpty()) }
    var note by remember { mutableStateOf(initialCourse?.note.orEmpty()) }
    var dayOfWeek by remember { mutableIntStateOf(initialCourse?.dayOfWeek ?: defaultDay.coerceIn(1, 7)) }
    var startSection by remember { mutableIntStateOf(initialCourse?.startSection ?: defaultSection.coerceIn(1, dailySections)) }
    var endSection by remember {
        mutableIntStateOf(
            initialCourse?.endSection ?: (defaultSection + 1).coerceAtMost(dailySections)
        )
    }
    var selectedWeeks by remember {
        mutableStateOf(initialCourse?.weeks?.toSet() ?: (1..16).toSet())
    }
    var colorIndex by remember { mutableIntStateOf(initialCourse?.colorIndex ?: 0) }

    val canSave = name.trim().isNotBlank() && selectedWeeks.isNotEmpty()

    val doSave: () -> Unit = {
        if (canSave) {
            val saved = Course(
                id = initialCourse?.id ?: UUID.randomUUID().toString(),
                name = name.trim(),
                teacher = teacher.trim(),
                location = location.trim(),
                dayOfWeek = dayOfWeek,
                startSection = startSection,
                endSection = endSection.coerceAtLeast(startSection),
                weeks = selectedWeeks.sorted(),
                colorIndex = colorIndex,
                note = note.trim(),
                credit = initialCourse?.credit.orEmpty()
            )
            onSave(saved)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            AppleSheetHeader(
                title = if (isEditing) "编辑课程" else "添加课程",
                cancelText = "取消",
                confirmText = "保存",
                confirmEnabled = canSave,
                onCancel = onDismiss,
                onConfirm = doSave
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Basic Info Fields
                AppleInsetGroupedSection(header = "基本信息") {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppleTextInput(
                            value = name,
                            onValueChange = { name = it },
                            label = "课程名称 *",
                            placeholder = "如：现代园艺设施与环境调控"
                        )
                        AppleTextInput(
                            value = location,
                            onValueChange = { location = it },
                            label = "上课地点",
                            placeholder = "如：西园教学楼 A302"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppleTextInput(
                                value = teacher,
                                onValueChange = { teacher = it },
                                label = "任课教师",
                                placeholder = "教师姓名",
                                modifier = Modifier.weight(1f)
                            )
                            AppleTextInput(
                                value = note,
                                onValueChange = { note = it },
                                label = "备注",
                                placeholder = "可选",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 2. Weekday & Sections
                AppleInsetGroupedSection(header = "上课时间") {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Weekday selector strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            for (d in 1..7) {
                                val selected = d == dayOfWeek
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) colors.systemBlue else colors.background)
                                        .clickable { dayOfWeek = d },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = ScheduleDateUtils.dayOfWeekShortLabel(d).removePrefix("周"),
                                        fontSize = 13.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else colors.label
                                    )
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)

                        // Start & End Section Steppers
                        val startP = periodTimes.firstOrNull { it.section == startSection }
                        val endP = periodTimes.firstOrNull { it.section == endSection }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionStepper(
                                label = "开始节次",
                                value = startSection,
                                timeHint = startP?.startTime.orEmpty(),
                                onDecrement = {
                                    if (startSection > 1) startSection--
                                },
                                onIncrement = {
                                    if (startSection < dailySections) {
                                        startSection++
                                        if (endSection < startSection) endSection = startSection
                                    }
                                }
                            )
                            SectionStepper(
                                label = "结束节次",
                                value = endSection,
                                timeHint = endP?.endTime.orEmpty(),
                                onDecrement = {
                                    if (endSection > startSection) endSection--
                                },
                                onIncrement = {
                                    if (endSection < dailySections) endSection++
                                }
                            )
                        }
                    }
                }

                // 3. Interactive Week Grid Picker
                AppleInsetGroupedSection(
                    header = "教学周次 · ${WeekParser.formatWeeks(selectedWeeks.sorted())}"
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Quick Preset Pills
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickWeekChip("1-16周") { selectedWeeks = (1..minOf(16, totalWeeks)).toSet() }
                            QuickWeekChip("单周") { selectedWeeks = (1..minOf(16, totalWeeks) step 2).toSet() }
                            QuickWeekChip("双周") { selectedWeeks = (2..minOf(16, totalWeeks) step 2).toSet() }
                            QuickWeekChip("全选") { selectedWeeks = (1..totalWeeks).toSet() }
                            QuickWeekChip("清空") { selectedWeeks = emptySet() }
                        }

                        // 5-column visual week button grid
                        val maxGridWeek = totalWeeks.coerceIn(16, 25)
                        val rows = (1..maxGridWeek).chunked(5)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { rowWeeks ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowWeeks.forEach { w ->
                                        val active = w in selectedWeeks
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (active) colors.systemBlue else colors.background)
                                                .clickable {
                                                    selectedWeeks = if (active) selectedWeeks - w else selectedWeeks + w
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "$w",
                                                fontSize = 13.sp,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                color = if (active) Color.White else colors.label,
                                                style = TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                    repeat(5 - rowWeeks.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Apple Palette Color Swatches
                AppleInsetGroupedSection(header = "卡片色卡") {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        colors.coursePalettes.forEachIndexed { idx, palette ->
                            val selected = idx == colorIndex
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                                    .border(
                                        width = if (selected) 2.5.dp else 0.dp,
                                        color = if (selected) colors.label else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { colorIndex = idx },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                ApplePillButton(
                    text = if (isEditing) "保存修改" else "添加到课表",
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = doSave
                )
            }
        }
    }
}

@Composable
private fun AppleTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val colors = AppleTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label, fontSize = 13.sp) },
        placeholder = { Text(placeholder, fontSize = 14.sp, color = colors.tertiaryLabel) },
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.background.copy(alpha = 0.5f),
            unfocusedContainerColor = colors.background.copy(alpha = 0.45f),
            focusedBorderColor = colors.systemBlue,
            unfocusedBorderColor = Color.Transparent
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun SectionStepper(
    label: String,
    value: Int,
    timeHint: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val colors = AppleTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$label ${if (timeHint.isNotBlank()) "($timeHint)" else ""}",
            fontSize = 12.sp,
            color = colors.secondaryLabel
        )
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(colors.background)
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.secondaryBackground)
                    .clickable(onClick = onDecrement),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = null, tint = colors.systemBlue, modifier = Modifier.size(16.dp))
            }
            Text(
                text = "第 $value 节",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.label,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.secondaryBackground)
                    .clickable(onClick = onIncrement),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.systemBlue, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun QuickWeekChip(text: String, onClick: () -> Unit) {
    val colors = AppleTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.systemBlue.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.systemBlue
        )
    }
}
