package cn.edu.szai.schedule.ui.screens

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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.ImportMode
import cn.edu.szai.schedule.model.ParseResult
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.parser.WeekParser
import cn.edu.szai.schedule.ui.components.ApplePillButton
import cn.edu.szai.schedule.ui.components.AppleSegmentedControl
import cn.edu.szai.schedule.ui.components.AppleSheetHeader
import cn.edu.szai.schedule.ui.theme.AppleTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPreviewSheet(
    parseResult: ParseResult,
    onDismiss: () -> Unit,
    onConfirmImport: (selectedCourses: List<Course>, mode: ImportMode, newScheduleName: String) -> Unit
) {
    val colors = AppleTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedIds by remember(parseResult) {
        mutableStateOf(parseResult.courses.map { it.id }.toSet())
    }
    var importMode by remember { mutableStateOf(ImportMode.REPLACE_CURRENT) }
    var newScheduleName by remember(parseResult) {
        mutableStateOf(parseResult.detectedTermName ?: "苏州农职院 · 教务课表")
    }

    val chosenCourses = remember(parseResult.courses, selectedIds) {
        parseResult.courses.filter { it.id in selectedIds }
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
                .padding(bottom = 26.dp)
        ) {
            AppleSheetHeader(
                title = "确认导入 (${chosenCourses.size}/${parseResult.courses.size})",
                cancelText = "取消",
                confirmText = "导入",
                confirmEnabled = chosenCourses.isNotEmpty(),
                onCancel = onDismiss,
                onConfirm = { onConfirmImport(chosenCourses, importMode, newScheduleName) }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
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
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.systemGreen.copy(alpha = 0.14f))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "来源：${parseResult.sourceType}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.systemGreen
                        )
                    }
                    Text(
                        text = if (selectedIds.size == parseResult.courses.size) "取消全选" else "全选全部",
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
                    OutlinedTextField(
                        value = newScheduleName,
                        onValueChange = { newScheduleName = it },
                        singleLine = true,
                        label = { Text("新课表名称") },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.secondaryBackground,
                            unfocusedContainerColor = colors.secondaryBackground,
                            focusedBorderColor = colors.systemBlue,
                            unfocusedBorderColor = colors.separator
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Parsed courses checklist
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                text = "确认导入 ${chosenCourses.size} 门课程",
                enabled = chosenCourses.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                onClick = { onConfirmImport(chosenCourses, importMode, newScheduleName) }
            )
        }
    }
}
