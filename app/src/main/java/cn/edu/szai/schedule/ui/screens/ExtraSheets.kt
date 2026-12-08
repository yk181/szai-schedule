package cn.edu.szai.schedule.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.CountdownEvent
import cn.edu.szai.schedule.model.Course
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.parser.WeekParser
import cn.edu.szai.schedule.ui.components.AppleInsetGroupedSection
import cn.edu.szai.schedule.ui.components.ApplePillButton
import cn.edu.szai.schedule.ui.components.AppleSettingsRow
import cn.edu.szai.schedule.ui.components.AppleSheetHeader
import cn.edu.szai.schedule.ui.theme.AppleTheme
import java.util.Calendar
import java.util.Locale
import java.util.UUID

/** Sheet displayed when multiple courses overlap in the same timetable slot. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConflictCoursesSheet(
    courses: List<Course>,
    onDismiss: () -> Unit,
    onSelectCourse: (Course) -> Unit
) {
    val colors = AppleTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                title = "该时段共有 ${courses.size} 门课程",
                cancelText = "关闭",
                onCancel = onDismiss
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(courses, key = { it.id }) { course ->
                    val palette = colors.coursePalettes[course.colorIndex.mod(colors.coursePalettes.size)]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(colors.secondaryBackground)
                            .border(0.6.dp, palette.border, RoundedCornerShape(15.dp))
                            .clickable { onSelectCourse(course) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(42.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = course.name,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            val meta = buildList {
                                add("第${course.startSection}-${course.endSection}节")
                                add(WeekParser.formatWeeks(course.weeks))
                                if (course.location.isNotBlank()) add(course.location)
                                if (course.teacher.isNotBlank()) add(course.teacher)
                            }.joinToString(" · ")
                            Text(
                                text = meta,
                                fontSize = 12.5.sp,
                                color = colors.secondaryLabel,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.tertiaryLabel,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Apple-style exam & milestone countdown add/edit modal sheet. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CountdownEditSheet(
    initialEvent: CountdownEvent?,
    onDismiss: () -> Unit,
    onSave: (CountdownEvent) -> Unit,
    onDelete: (String) -> Unit
) {
    val colors = AppleTheme.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = initialEvent != null

    val defaultDate = remember {
        val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 15) }
        ScheduleDateUtils.formatDate(c)
    }
    var title by remember { mutableStateOf(initialEvent?.title.orEmpty()) }
    var targetDate by remember { mutableStateOf(initialEvent?.targetDate ?: defaultDate) }
    var location by remember { mutableStateOf(initialEvent?.location.orEmpty()) }
    var note by remember { mutableStateOf(initialEvent?.note.orEmpty()) }
    var colorIndex by remember { mutableIntStateOf(initialEvent?.colorIndex ?: 0) }
    val canSave = title.trim().isNotBlank()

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
                title = if (isEditing) "编辑倒数日" else "添加考试 / 倒数日",
                cancelText = "取消",
                confirmText = "保存",
                confirmEnabled = canSave,
                onCancel = onDismiss,
                onConfirm = {
                    if (canSave) {
                        onSave(
                            CountdownEvent(
                                id = initialEvent?.id ?: UUID.randomUUID().toString(),
                                title = title.trim(),
                                targetDate = targetDate,
                                location = location.trim(),
                                note = note.trim(),
                                colorIndex = colorIndex
                            )
                        )
                    }
                }
            )
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AppleInsetGroupedSection {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            singleLine = true,
                            label = { Text("名称 *") },
                            placeholder = { Text("如：期末考试 / 英语四级 / 技能鉴定") },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.background.copy(alpha = 0.5f),
                                unfocusedContainerColor = colors.background.copy(alpha = 0.45f),
                                focusedBorderColor = colors.systemBlue,
                                unfocusedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = location,
                            onValueChange = { location = it },
                            singleLine = true,
                            label = { Text("地点 / 考场号") },
                            placeholder = { Text("可选，如：西园A302 · 18号座") },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.background.copy(alpha = 0.5f),
                                unfocusedContainerColor = colors.background.copy(alpha = 0.45f),
                                focusedBorderColor = colors.systemBlue,
                                unfocusedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            singleLine = true,
                            label = { Text("备忘") },
                            placeholder = { Text("可选，如：带校园卡和准考证") },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.background.copy(alpha = 0.5f),
                                unfocusedContainerColor = colors.background.copy(alpha = 0.45f),
                                focusedBorderColor = colors.systemBlue,
                                unfocusedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                AppleInsetGroupedSection {
                    val days = ScheduleDateUtils.daysUntil(targetDate)
                    val daysHint = when {
                        days > 0 -> "还剩 $days 天"
                        days == 0 -> "就是今天"
                        else -> "已过去 ${-days} 天"
                    }
                    AppleSettingsRow(
                        title = "目标日期",
                        subtitle = daysHint,
                        valueText = targetDate,
                        icon = Icons.Rounded.DateRange,
                        iconBgColor = colors.systemRed,
                        showDivider = false,
                        onClick = {
                            val cal = ScheduleDateUtils.parseDate(targetDate) ?: Calendar.getInstance()
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    targetDate = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        }
                    )
                }

                AppleInsetGroupedSection(header = "色卡") {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        colors.coursePalettes.forEachIndexed { idx, pal ->
                            val selected = idx == colorIndex
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(pal.accent)
                                    .clickable { colorIndex = idx },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isEditing && initialEvent != null) {
                        ApplePillButton(
                            text = "删除",
                            icon = Icons.Rounded.DeleteOutline,
                            containerColor = colors.systemRed.copy(alpha = 0.14f),
                            contentColor = colors.systemRed,
                            modifier = Modifier.weight(0.65f),
                            onClick = { onDelete(initialEvent.id) }
                        )
                    }
                    ApplePillButton(
                        text = if (isEditing) "保存修改" else "添加倒数日",
                        enabled = canSave,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onSave(
                                CountdownEvent(
                                    id = initialEvent?.id ?: UUID.randomUUID().toString(),
                                    title = title.trim(),
                                    targetDate = targetDate,
                                    location = location.trim(),
                                    note = note.trim(),
                                    colorIndex = colorIndex
                                )
                            )
                        }
                    )
                }
            }
        }
    }
}

/** Fast Apple-style course search sheet across the active timetable. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseSearchSheet(
    courses: List<Course>,
    onDismiss: () -> Unit,
    onSelectCourse: (Course) -> Unit
) {
    val colors = AppleTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val filtered = remember(courses, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) courses.sortedWith(compareBy({ it.dayOfWeek }, { it.startSection }))
        else courses.filter { c ->
            c.name.lowercase().contains(q) ||
                c.teacher.lowercase().contains(q) ||
                c.location.lowercase().contains(q) ||
                ScheduleDateUtils.dayOfWeekFullLabel(c.dayOfWeek).contains(q)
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
                .padding(bottom = 26.dp)
        ) {
            AppleSheetHeader(
                title = "搜索课程 (${filtered.size})",
                cancelText = "关闭",
                onCancel = onDismiss
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.secondaryLabel) },
                placeholder = { Text("输入课程名、教师或教室关键词...") },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.secondaryBackground,
                    unfocusedContainerColor = colors.secondaryBackground,
                    focusedBorderColor = colors.systemBlue,
                    unfocusedBorderColor = colors.separator
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            text = "没有找到匹配的课程",
                            fontSize = 14.sp,
                            color = colors.secondaryLabel,
                            modifier = Modifier.padding(vertical = 28.dp, horizontal = 12.dp)
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { course ->
                        val palette = colors.coursePalettes[course.colorIndex.mod(colors.coursePalettes.size)]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.secondaryBackground)
                                .clickable { onSelectCourse(course) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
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
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = colors.tertiaryLabel, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Liquid Glass custom wallpaper, blur, scrim & card opacity configurator. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperCustomizeSheet(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onUpdateGlassParams: (blurDp: Float, scrimAlpha: Float, cardAlpha: Float) -> Unit
) {
    val colors = AppleTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var blurDp by remember(settings.backgroundBlurDp) { mutableFloatStateOf(settings.backgroundBlurDp) }
    var scrimAlpha by remember(settings.backgroundScrimAlpha) { mutableFloatStateOf(settings.backgroundScrimAlpha) }
    var cardAlpha by remember(settings.courseCardAlpha) { mutableFloatStateOf(settings.courseCardAlpha) }
    val hasBg = settings.backgroundImagePath.isNotBlank()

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
                title = "课表背景与毛玻璃质感",
                cancelText = "完成",
                onCancel = onDismiss
            )
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ApplePillButton(
                        text = if (hasBg) "更换相册背景" else "从相册选择背景",
                        icon = Icons.Rounded.PhotoLibrary,
                        modifier = Modifier.weight(1f),
                        onClick = onPickWallpaper
                    )
                    if (hasBg) {
                        ApplePillButton(
                            text = "恢复纯色",
                            containerColor = colors.systemRed.copy(alpha = 0.13f),
                            contentColor = colors.systemRed,
                            modifier = Modifier.weight(0.6f),
                            onClick = onClearWallpaper
                        )
                    }
                }

                AppleInsetGroupedSection(
                    header = "Liquid Glass 视觉参数",
                    footer = "选好校园风景或个人壁纸后，适度调高毛玻璃模糊度与卡片不透明度可兼顾颜值与文字清晰度。"
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GlassSliderRow(
                            label = "背景高斯模糊",
                            valueText = "${blurDp.toInt()} dp",
                            value = blurDp,
                            range = 0f..24f,
                            onValueChange = {
                                blurDp = it
                                onUpdateGlassParams(blurDp, scrimAlpha, cardAlpha)
                            }
                        )
                        GlassSliderRow(
                            label = "背景柔光遮罩",
                            valueText = "${(scrimAlpha * 100).toInt()}%",
                            value = scrimAlpha,
                            range = 0f..0.75f,
                            onValueChange = {
                                scrimAlpha = it
                                onUpdateGlassParams(blurDp, scrimAlpha, cardAlpha)
                            }
                        )
                        GlassSliderRow(
                            label = "课程卡片不透明度",
                            valueText = "${(cardAlpha * 100).toInt()}%",
                            value = cardAlpha,
                            range = 0.50f..1.0f,
                            onValueChange = {
                                cardAlpha = it
                                onUpdateGlassParams(blurDp, scrimAlpha, cardAlpha)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val colors = AppleTheme.colors
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, fontSize = 14.5.sp, color = colors.label)
            Text(
                text = valueText,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.systemBlue,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = colors.systemBlue,
                activeTrackColor = colors.systemBlue,
                inactiveTrackColor = colors.segmentedTrack
            )
        )
    }
}
