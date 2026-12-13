package cn.edu.szai.schedule.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.ImportTerm
import cn.edu.szai.schedule.model.ScheduleTable
import cn.edu.szai.schedule.model.importTerm
import cn.edu.szai.schedule.model.ImportMode
import cn.edu.szai.schedule.model.ParseResult
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.parser.WeekParser
import cn.edu.szai.schedule.ui.components.AppleGroupedTextFieldRow
import cn.edu.szai.schedule.ui.components.AppleInsetGroupedSection
import cn.edu.szai.schedule.ui.components.ApplePillButton
import cn.edu.szai.schedule.ui.components.AppleSegmentedControl
import cn.edu.szai.schedule.ui.components.AppleSheetHeader
import cn.edu.szai.schedule.ui.components.AppleSheetShape
import cn.edu.szai.schedule.ui.theme.AppleTheme
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPreviewSheet(
    parseResult: ParseResult,
    activeSchedule: ScheduleTable,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onConfirmImport: (selectedCourses: List<Course>, mode: ImportMode, newScheduleName: String, term: ImportTerm) -> Unit
) {
    val colors = AppleTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedIds by remember(parseResult) {
        mutableStateOf(parseResult.courses.map { it.id }.toSet())
    }
    var importMode by remember(parseResult) { mutableStateOf(ImportMode.REPLACE_CURRENT) }
    var newScheduleName by remember(parseResult) {
        mutableStateOf(parseResult.detectedTermName ?: "苏州农职院 · 教务课表")
    }

    val chosenCourses = remember(parseResult.courses, selectedIds) {
        parseResult.courses.filter { it.id in selectedIds }
    }

    val proposed = remember(activeSchedule, parseResult, importMode, chosenCourses) {
        parseResult.importTerm(activeSchedule, importMode, chosenCourses)
    }
    val merge = importMode == ImportMode.MERGE_CURRENT
    var start by remember(parseResult, merge) { mutableStateOf(proposed.startMonday) }
    val term = proposed.copy(startMonday = start)
    val week = remember(term) { ScheduleDateUtils.teachingWeek(start, term.totalWeeks) }
    val confirm = { onConfirmImport(chosenCourses, importMode, newScheduleName, term) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = AppleSheetShape,
        containerColor = colors.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 26.dp)
        ) {
            AppleSheetHeader(
                title = "确认导入 (${chosenCourses.size}/${parseResult.courses.size})",
                cancelText = "取消",
                confirmText = "导入",
                confirmEnabled = chosenCourses.isNotEmpty(),
                onCancel = onDismiss,
                onConfirm = confirm
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Source pill & Select All toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.systemGreen.copy(alpha = 0.14f))
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = parseResult.sourceType,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.systemGreen
                                )
                            }
                            Text(
                                text = if (selectedIds.size == parseResult.courses.size) "取消全选" else "全选",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.systemBlue,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        selectedIds = if (selectedIds.size == parseResult.courses.size) {
                                            emptySet()
                                        } else {
                                            parseResult.courses.map { it.id }.toSet()
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }

                        // Import Mode Segmented Control
                        AppleSegmentedControl(
                            options = listOf("覆盖当前课表", "追加合并", "新建课表"),
                            selectedIndex = when (importMode) {
                                ImportMode.REPLACE_CURRENT -> 0
                                ImportMode.MERGE_CURRENT -> 1
                                ImportMode.CREATE_NEW -> 2
                            },
                            onSelect = { idx ->
                                importMode = when (idx) {
                                    0 -> ImportMode.REPLACE_CURRENT
                                    1 -> ImportMode.MERGE_CURRENT
                                    else -> ImportMode.CREATE_NEW
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            height = 34.dp
                        )

                        if (importMode == ImportMode.CREATE_NEW) {
                            AppleInsetGroupedSection {
                                AppleGroupedTextFieldRow(
                                    value = newScheduleName,
                                    onValueChange = { newScheduleName = it },
                                    label = "课表名称",
                                    placeholder = "如：苏州农职院 · 新学期",
                                    showDivider = false
                                )
                            }
                        }
                        ImportWeekSummary(
                            term = term,
                            result = parseResult,
                            selected = chosenCourses,
                            settings = settings,
                            merge = merge,
                            onChange = { start = it }
                        )
                    }
                }
                items(parseResult.courses, key = { it.id }) { course ->
                    val checked = course.id in selectedIds
                    val palette = colors.coursePalettes[course.colorIndex.mod(colors.coursePalettes.size)]

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.secondaryBackground)
                            .border(
                                width = if (checked) 0.8.dp else 0.5.dp,
                                color = if (checked) palette.accent.copy(alpha = 0.4f) else colors.separator.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                selectedIds = if (checked) selectedIds - course.id else selectedIds + course.id
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Apple circular checkbox
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (checked) colors.systemBlue else Color.Transparent)
                                .border(
                                    width = if (checked) 0.dp else 1.5.dp,
                                    color = if (checked) Color.Transparent else colors.tertiaryLabel,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (checked) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(10.dp))

                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent)
                        )

                        Spacer(Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = course.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            val meta = buildList {
                                if (week.inTerm && course.isInWeek(week.number)) add("本周")
                                add("${ScheduleDateUtils.dayOfWeekShortLabel(course.dayOfWeek)} 第${course.startSection}-${course.endSection}节")
                                add(WeekParser.formatWeeks(course.weeks))
                                if (course.location.isNotBlank()) add(course.location)
                                if (course.teacher.isNotBlank()) add(course.teacher)
                            }.joinToString(" · ")
                            Text(
                                text = meta,
                                fontSize = 12.sp,
                                color = colors.secondaryLabel,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            ApplePillButton(
                text = "确认导入 ${chosenCourses.size} 条排课",
                enabled = chosenCourses.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                onClick = confirm
            )
        }
    }
}

@Composable
private fun ImportWeekSummary(
    term: ImportTerm,
    result: ParseResult,
    selected: List<Course>,
    settings: AppSettings,
    merge: Boolean,
    onChange: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = AppleTheme.colors
    val week = remember(term) { ScheduleDateUtils.teachingWeek(term.startMonday, term.totalWeeks) }
    val thisWeek = selected.filter { week.inTerm && it.isInWeek(week.number) }
    val hidden = thisWeek.count { (!settings.showWeekend && it.dayOfWeek > 5) || it.startSection > settings.dailySections }
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(colors.secondaryBackground).padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "首周周一  ${term.startMonday}",
                fontSize = 14.sp, color = colors.systemBlue, fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable {
                    val date = ScheduleDateUtils.parseDate(term.startMonday) ?: return@clickable
                    DatePickerDialog(context, { _, year, month, day ->
                        date.set(year, month, day)
                        onChange(ScheduleDateUtils.formatDate(ScheduleDateUtils.toMonday(date)))
                    }, date[Calendar.YEAR], date[Calendar.MONTH], date[Calendar.DAY_OF_MONTH]).show()
                }.padding(vertical = 8.dp)
            )
            Text(
                text = if (week.inTerm) "本周第 ${week.number} 周  ›" else "校准本周  ›",
                fontSize = 14.sp, color = colors.systemBlue, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    showWeekNumberDialog(
                        context, "今天是学校第几周？", week.page, term.totalWeeks, { "第${it}周" }
                    ) { onChange(ScheduleDateUtils.startForCurrentWeek(it)) }
                }.padding(vertical = 8.dp)
            )
        }
        val summary = when {
            !week.inTerm -> "${week.label}，请核对第一周日期"
            hidden > 0 -> "已选本周 ${thisWeek.size} 次课，其中 ${hidden} 次受周末或节数设置隐藏"
            else -> "共 ${term.totalWeeks} 周，已选本周 ${thisWeek.size} 次课"
        }
        val hint = when {
            merge -> "合并时校准周次会同时调整原有课程的日期"
            result.detectedCurrentWeek != null -> "教务显示当前为第 ${result.detectedCurrentWeek} 周"
            result.detectedStartDate == null -> "未识别到开学日期，点上方日期或周次校准"
            else -> "已读取开学日期，点上方可调整"
        }
        Text(summary, fontSize = 13.sp, color = if (week.inTerm && hidden == 0) colors.label else colors.systemOrange)
        Text(hint, fontSize = 12.sp, color = colors.secondaryLabel)
    }
}
