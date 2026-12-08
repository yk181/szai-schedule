package cn.edu.szai.schedule.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.School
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.szai.schedule.R
import cn.edu.szai.schedule.model.DefaultSzaiData
import cn.edu.szai.schedule.model.PortalPreset
import cn.edu.szai.schedule.ui.components.AppleInsetGroupedSection
import cn.edu.szai.schedule.ui.components.ApplePillButton
import cn.edu.szai.schedule.ui.components.AppleSettingsRow
import cn.edu.szai.schedule.ui.components.AppleSheetHeader
import cn.edu.szai.schedule.ui.theme.AppleTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportHubScreen(
    customPortalUrl: String,
    onOpenWebPortal: (url: String, title: String) -> Unit,
    onSaveCustomPortalUrl: (String) -> Unit,
    onPickLocalFile: () -> Unit,
    onParsePastedText: (String) -> Unit,
    onLoadDemoSchedule: () -> Unit
) {
    val colors = AppleTheme.colors
    var showCustomUrlSheet by remember { mutableStateOf(false) }
    var showPasteSheet by remember { mutableStateOf(false) }
    var customUrlInput by remember(customPortalUrl) {
        mutableStateOf(customPortalUrl.ifBlank { "https://ehall.szai.edu.cn" })
    }
    var pasteInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Large iOS Navigation Title
        item {
            Column {
                Text(
                    text = "教务导入",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.7).sp,
                    color = colors.label
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "苏州农业职业技术学院 · 教务课表一键同步",
                    fontSize = 13.5.sp,
                    color = colors.secondaryLabel
                )
            }
        }

        // Apple-style Hero Card with 3-step visual flow
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = if (colors.isDark) {
                                listOf(Color(0xFF1A2A44), Color(0xFF172C26))
                            } else {
                                listOf(Color(0xFF007AFF), Color(0xFF28B463))
                            }
                        )
                    )
                    .padding(18.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.White)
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
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "智能双引擎教务抓取",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "适配金智融合门户 (Ehall) · 正方 · 强智 · 树维",
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    StepLine("1", "点击下方「融合服务门户」或「教务系统」入口")
                    Spacer(Modifier.height(6.dp))
                    StepLine("2", "在内置浏览器中输入学号密码登录，打开「我的课表」")
                    Spacer(Modifier.height(6.dp))
                    StepLine("3", "自动捕获或点击底部「抓取当前页课表」一键导入")

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color.White)
                            .clickable {
                                val first = DefaultSzaiData.szaiPortals.first()
                                onOpenWebPortal(first.url, first.title)
                            }
                            .padding(vertical = 12.dp, horizontal = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = Color(0xFF007AFF),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "立即打开苏农融合门户导入",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF007AFF)
                        )
                    }
                }
            }
        }

        // Official SZAI Portals Section
        item {
            AppleInsetGroupedSection(
                header = "苏州农业职业技术学院 · 官方入口",
                footer = "提示：若在校外无法直接访问教务内网，请优先尝试「校外 WebVPN 入口」或连接校园网 Wi-Fi 后导入。"
            ) {
                DefaultSzaiData.szaiPortals.forEachIndexed { idx, preset ->
                    PortalPresetRow(
                        preset = preset,
                        showDivider = true,
                        onClick = { onOpenWebPortal(preset.url, preset.title) }
                    )
                }
                AppleSettingsRow(
                    title = "自定义教务网址",
                    subtitle = if (customPortalUrl.isNotBlank()) customPortalUrl else "手动输入学校特定教务链接或端口号",
                    icon = Icons.Rounded.Link,
                    iconBgColor = colors.systemTeal,
                    showDivider = false,
                    onClick = { showCustomUrlSheet = true }
                )
            }
        }

        // More Import Methods Section
        item {
            AppleInsetGroupedSection(
                header = "更多导入方式",
                footer = "安全说明：所有登录操作均在学校官方网页内本地完成，本软件绝不记录、存储或上传您的教务账号与密码。"
            ) {
                AppleSettingsRow(
                    title = "从本地文件导入",
                    subtitle = "支持 HTML 课表网页、JSON 备份、CSV 表格与 ICS 日历",
                    icon = Icons.Rounded.FolderOpen,
                    iconBgColor = colors.systemOrange,
                    showDivider = true,
                    onClick = onPickLocalFile
                )
                AppleSettingsRow(
                    title = "粘贴课表源码 / 文本导入",
                    subtitle = "粘贴电脑端保存的教务 HTML、JSON 接口或 CSV 文本",
                    icon = Icons.Rounded.Code,
                    iconBgColor = colors.systemIndigo,
                    showDivider = true,
                    onClick = { showPasteSheet = true }
                )
                AppleSettingsRow(
                    title = "加载苏州农职院示例课表",
                    subtitle = "一键预览西园校区典型课程，体验完整苹果风界面",
                    icon = Icons.Rounded.AutoAwesome,
                    iconBgColor = colors.systemGreen,
                    showDivider = false,
                    onClick = onLoadDemoSchedule
                )
            }
        }

        // Privacy Pill Footer
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.tertiaryLabel,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "纯本地离线存储 · 隐私零上传",
                    fontSize = 12.sp,
                    color = colors.tertiaryLabel
                )
            }
        }
    }

    // Custom Portal URL Sheet
    if (showCustomUrlSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCustomUrlSheet = false },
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
                    title = "打开自定义教务网址",
                    confirmText = "前往",
                    confirmEnabled = customUrlInput.isNotBlank(),
                    onCancel = { showCustomUrlSheet = false },
                    onConfirm = {
                        val normalized = normalizeUrl(customUrlInput)
                        onSaveCustomPortalUrl(normalized)
                        showCustomUrlSheet = false
                        onOpenWebPortal(normalized, "自定义教务入口")
                    }
                )
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "请输入苏州农职院教务系统或融合门户网址（支持 http:// 或 https://）：",
                        fontSize = 13.sp,
                        color = colors.secondaryLabel
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customUrlInput,
                        onValueChange = { customUrlInput = it },
                        singleLine = true,
                        placeholder = { Text("例如：https://ehall.szai.edu.cn") },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.secondaryBackground,
                            unfocusedContainerColor = colors.secondaryBackground,
                            focusedBorderColor = colors.systemBlue,
                            unfocusedBorderColor = colors.separator
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    ApplePillButton(
                        text = "在内置浏览器中打开",
                        icon = Icons.Rounded.Language,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val normalized = normalizeUrl(customUrlInput)
                            onSaveCustomPortalUrl(normalized)
                            showCustomUrlSheet = false
                            onOpenWebPortal(normalized, "自定义教务入口")
                        }
                    )
                }
            }
        }
    }

    // Paste HTML/JSON/CSV Sheet
    if (showPasteSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPasteSheet = false },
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
                    title = "粘贴课表源码或文本",
                    confirmText = "解析",
                    confirmEnabled = pasteInput.isNotBlank(),
                    onCancel = { showPasteSheet = false },
                    onConfirm = {
                        val content = pasteInput
                        showPasteSheet = false
                        onParsePastedText(content)
                    }
                )
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "支持粘贴金智 Ehall JSON、正方教务 JSON、教务网页 HTML 源码、或 CSV 表格文本（格式：课程名,星期,开始节,结束节,教师,地点,周次）。",
                        fontSize = 12.5.sp,
                        color = colors.secondaryLabel,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pasteInput,
                        onValueChange = { pasteInput = it },
                        minLines = 6,
                        maxLines = 10,
                        placeholder = { Text("在此粘贴课表 JSON / HTML / CSV 内容...") },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.secondaryBackground,
                            unfocusedContainerColor = colors.secondaryBackground,
                            focusedBorderColor = colors.systemBlue,
                            unfocusedBorderColor = colors.separator
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    ApplePillButton(
                        text = "开始智能解析",
                        modifier = Modifier.fillMaxWidth(),
                        enabled = pasteInput.isNotBlank(),
                        onClick = {
                            val content = pasteInput
                            showPasteSheet = false
                            onParsePastedText(content)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StepLine(num: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(19.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.24f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = num,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            fontSize = 13.sp,
            color = Color.White.copy(alpha = 0.94f),
            lineHeight = 18.sp
        )
    }
}

@Composable
private fun PortalPresetRow(
    preset: PortalPreset,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val colors = AppleTheme.colors
    val accent = Color(preset.accentHex)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = preset.title,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = preset.badge,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = preset.subtitle,
                    fontSize = 12.sp,
                    color = colors.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.tertiaryLabel,
                modifier = Modifier.size(20.dp)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 58.dp),
                thickness = 0.5.dp,
                color = colors.separator
            )
        }
    }
}

private fun normalizeUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return "https://ehall.szai.edu.cn"
    return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed
    } else {
        "https://$trimmed"
    }
}
