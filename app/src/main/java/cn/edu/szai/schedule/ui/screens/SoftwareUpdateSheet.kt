package cn.edu.szai.schedule.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.szai.schedule.BuildConfig
import cn.edu.szai.schedule.R
import cn.edu.szai.schedule.ui.components.AppleInsetGroupedSection
import cn.edu.szai.schedule.ui.components.ApplePillButton
import cn.edu.szai.schedule.ui.components.AppleSheetHeader
import cn.edu.szai.schedule.ui.components.AppleSwitch
import cn.edu.szai.schedule.ui.theme.AppleTheme
import cn.edu.szai.schedule.viewmodel.UpdateDownloadState
import cn.edu.szai.schedule.viewmodel.UpdateUiState
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SoftwareUpdateSheet(
    updateState: UpdateUiState,
    currentFeedUrl: String,
    autoCheckEnabled: Boolean,
    onDismiss: () -> Unit,
    onCheckNow: () -> Unit,
    onSaveFeedUrl: (String) -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onDownloadAndInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallDownloadedFile: (File) -> Unit,
    onOpenInstallPermissionSettings: () -> Unit,
    onIgnoreVersion: () -> Unit
) {
    val colors = AppleTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var feedInput by remember(currentFeedUrl) { mutableStateOf(currentFeedUrl) }
    val available = updateState.availableUpdate

    ModalBottomSheet(
        onDismissRequest = {
            if (available?.forceUpdate != true) onDismiss()
        },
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
                title = "软件更新",
                cancelText = if (available?.forceUpdate == true) "" else "关闭",
                confirmText = if (updateState.isChecking) "检测中..." else "检查更新",
                confirmEnabled = !updateState.isChecking,
                onCancel = { if (available?.forceUpdate != true) onDismiss() },
                onConfirm = {
                    if (feedInput.trim() != currentFeedUrl.trim()) {
                        onSaveFeedUrl(feedInput.trim())
                    }
                    onCheckNow()
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // =============================================================
                // 1. APPLE SOFTWARE UPDATE HERO CARD
                // =============================================================
                AppleInsetGroupedSection {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .border(0.5.dp, colors.separator.copy(alpha = 0.35f), CircleShape)
                                    .padding(1.5.dp),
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
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (available != null) available.title else "苏农课表",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.label
                                )
                                Spacer(Modifier.height(3.dp))
                                if (available != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "v${BuildConfig.VERSION_NAME} → v${available.versionName}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.systemBlue,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                        if (available.fileSizeBytes > 0) {
                                            Text(
                                                text = "· ${formatSizeMb(available.fileSizeBytes)}",
                                                fontSize = 12.sp,
                                                color = colors.secondaryLabel,
                                                style = TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "当前版本 v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                        fontSize = 13.sp,
                                        color = colors.secondaryLabel,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }

                        if (available != null) {
                            HorizontalDivider(thickness = 0.5.dp, color = colors.separator)

                            // Release metadata tags
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MetaPill(available.sourceLabel, colors.systemGreen)
                                if (available.publishedAt.isNotBlank()) {
                                    MetaPill("发布于 ${available.publishedAt}", colors.secondaryLabel)
                                }
                                if (available.forceUpdate) {
                                    MetaPill("重要更新", colors.systemRed)
                                }
                            }

                            // Release Notes
                            Text(
                                text = available.releaseNotes,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = colors.label
                            )

                            // Permission prompt banner (Android 8+ Unknown App Sources)
                            val permFile = updateState.needsInstallPermissionForFile
                            if (permFile != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.systemOrange.copy(alpha = 0.12f))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Security,
                                            contentDescription = null,
                                            tint = colors.systemOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "首次应用内升级需允许「安装未知应用」权限",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.systemOrange
                                        )
                                    }
                                    ApplePillButton(
                                        text = "前往系统授权并继续安装",
                                        containerColor = colors.systemOrange,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = onOpenInstallPermissionSettings
                                    )
                                }
                            }

                            // Download / Install State Controls
                            when (val ds = updateState.downloadState) {
                                is UpdateDownloadState.Idle -> {
                                    ApplePillButton(
                                        text = "下载并安装 v${available.versionName}",
                                        icon = Icons.Rounded.Download,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = onDownloadAndInstall
                                    )
                                    if (!available.forceUpdate) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceEvenly
                                        ) {
                                            Text(
                                                text = "稍后提醒",
                                                fontSize = 13.5.sp,
                                                color = colors.secondaryLabel,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable(onClick = onDismiss)
                                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                            )
                                            Text(
                                                text = "忽略此版本",
                                                fontSize = 13.5.sp,
                                                color = colors.secondaryLabel,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable(onClick = onIgnoreVersion)
                                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }

                                is UpdateDownloadState.Downloading -> {
                                    val pct = (ds.progress * 100).toInt()
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "正在下载安装包...",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.systemBlue
                                            )
                                            Text(
                                                text = if (ds.totalBytes > 0) {
                                                    "${formatSizeMb(ds.downloadedBytes)} / ${formatSizeMb(ds.totalBytes)} ($pct%)"
                                                } else {
                                                    formatSizeMb(ds.downloadedBytes)
                                                },
                                                fontSize = 12.5.sp,
                                                color = colors.secondaryLabel,
                                                style = TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { ds.progress },
                                            color = colors.systemBlue,
                                            trackColor = colors.segmentedTrack,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                        )
                                        ApplePillButton(
                                            text = "取消下载",
                                            containerColor = colors.segmentedTrack,
                                            contentColor = colors.label,
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = onCancelDownload
                                        )
                                    }
                                }

                                is UpdateDownloadState.ReadyToInstall -> {
                                    ApplePillButton(
                                        text = "已下载完成 · 立即安装升级",
                                        icon = Icons.Rounded.InstallMobile,
                                        containerColor = colors.systemGreen,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { onInstallDownloadedFile(ds.apkFile) }
                                    )
                                }

                                is UpdateDownloadState.Failed -> {
                                    Text(
                                        text = ds.message,
                                        fontSize = 13.sp,
                                        color = colors.systemRed
                                    )
                                    ApplePillButton(
                                        text = "重试下载",
                                        icon = Icons.Rounded.Refresh,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = onDownloadAndInstall
                                    )
                                }
                            }
                        } else {
                            // Up-to-date or Checking state
                            HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (updateState.isChecking) {
                                    CircularProgressIndicator(
                                        color = colors.systemBlue,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "正在连接更新源检测最新版本...",
                                        fontSize = 14.sp,
                                        color = colors.secondaryLabel
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = colors.systemGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = updateState.statusText.ifBlank { "点击下方按钮检测是否有新版本发布" },
                                        fontSize = 13.5.sp,
                                        color = colors.secondaryLabel,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                            ApplePillButton(
                                text = if (updateState.isChecking) "正在检测..." else "立即检查更新",
                                icon = Icons.Rounded.Refresh,
                                enabled = !updateState.isChecking,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    if (feedInput.trim() != currentFeedUrl.trim()) {
                                        onSaveFeedUrl(feedInput.trim())
                                    }
                                    onCheckNow()
                                }
                            )
                        }
                    }
                }

                // =============================================================
                // 2. UPDATE SOURCE & AUTO-SYNC SETTINGS
                // =============================================================
                AppleInsetGroupedSection(
                    header = "版本同步源配置",
                    footer = "支持三种发布源：① 电脑局域网热更新（运行工程里的 publish-update.ps1，手机同 Wi-Fi 秒更新）；② 任意云端 update.json 地址；③ GitHub / Gitee Releases 仓库（直接填 github:用户名/仓库名 或 gitee:用户名/仓库名）。"
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "启动时自动检测更新",
                                    fontSize = 15.5.sp,
                                    color = colors.label
                                )
                                Text(
                                    text = "打开 App 时自动提示可升级的新版本",
                                    fontSize = 12.sp,
                                    color = colors.secondaryLabel
                                )
                            }
                            AppleSwitch(
                                checked = autoCheckEnabled,
                                onCheckedChange = onToggleAutoCheck
                            )
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)

                        Text(
                            text = "更新源地址",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.secondaryLabel
                        )
                        OutlinedTextField(
                            value = feedInput,
                            onValueChange = { feedInput = it },
                            singleLine = true,
                            placeholder = { Text("http://192.168.1.157:8765/update.json 或 github:用户/仓库") },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colors.background.copy(alpha = 0.5f),
                                unfocusedContainerColor = colors.background.copy(alpha = 0.45f),
                                focusedBorderColor = colors.systemBlue,
                                unfocusedBorderColor = colors.separator
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Quick Preset Fill Chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SourceChip("GitHub 云端源（推荐）") {
                                feedInput = "github:yk181/szai-schedule"
                            }
                            SourceChip("Gitee 仓库模板") {
                                feedInput = "gitee:yk181/szai-schedule"
                            }
                            SourceChip("电脑局域网调试") {
                                feedInput = "http://192.168.1.157:8765/update.json"
                            }
                        }

                        ApplePillButton(
                            text = "保存更新源并立即检测",
                            containerColor = colors.systemBlue.copy(alpha = 0.13f),
                            contentColor = colors.systemBlue,
                            enabled = !updateState.isChecking && feedInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onSaveFeedUrl(feedInput.trim())
                                onCheckNow()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaPill(text: String, tint: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint
        )
    }
}

@Composable
private fun SourceChip(label: String, onClick: () -> Unit) {
    val colors = AppleTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(colors.segmentedTrack)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = colors.label
        )
    }
}

private fun formatSizeMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
