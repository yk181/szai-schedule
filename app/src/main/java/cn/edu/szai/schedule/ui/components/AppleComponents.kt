package cn.edu.szai.schedule.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.edu.szai.schedule.ui.theme.AppleTheme
import cn.edu.szai.schedule.viewmodel.MainTab

val LocalHapticsEnabled = staticCompositionLocalOf { true }

/** Authentic iOS Segmented Control with spring-animated sliding capsule thumb & subtle haptic tick. */
@Composable
fun AppleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 32.dp
) {
    val colors = AppleTheme.colors
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    BoxWithConstraints(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.segmentedTrack)
            .padding(2.dp)
    ) {
        val segmentWidth = maxWidth / options.size.coerceAtLeast(1)
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "segmentThumb"
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = if (colors.isDark) 1.dp else 2.dp,
                    shape = RoundedCornerShape(7.dp),
                    ambientColor = Color.Black.copy(alpha = 0.12f),
                    spotColor = Color.Black.copy(alpha = 0.12f)
                )
                .clip(RoundedCornerShape(7.dp))
                .background(colors.segmentedThumb)
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (idx != selectedIndex && hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelect(idx)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) colors.label else colors.secondaryLabel,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Authentic iOS-style floating frosted bottom capsule navigation bar. */
@Composable
fun AppleFloatingTabBar(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    hasUpdateBadge: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AppleTheme.colors
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val items = listOf(
        Triple(MainTab.SCHEDULE, "课表", Icons.Rounded.CalendarMonth),
        Triple(MainTab.IMPORT, "教务导入", Icons.Rounded.CloudDownload),
        Triple(MainTab.SETTINGS, "设置", Icons.Rounded.Settings)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.glassSurface,
            shadowElevation = if (colors.isDark) 8.dp else 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.75.dp, colors.glassBorder, RoundedCornerShape(28.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { (tab, title, icon) ->
                    val selected = tab == activeTab
                    val tint by animateColorAsState(
                        targetValue = if (selected) colors.systemBlue else colors.secondaryLabel,
                        label = "tabTint"
                    )
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) colors.systemBlue.copy(alpha = if (colors.isDark) 0.18f else 0.11f) else Color.Transparent,
                        label = "tabPill"
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.0f else 0.96f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "tabScale"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .scale(scale)
                            .clip(RoundedCornerShape(22.dp))
                            .background(pillBg)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (tab != activeTab && hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelectTab(tab)
                            }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = tint,
                                modifier = Modifier.size(22.dp)
                            )
                            if (tab == MainTab.SETTINGS && hasUpdateBadge) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-2).dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.systemRed)
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = title,
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/** Authentic iOS Inset Grouped Section with uppercase-style subtle section header & rounded white/dark card. */
@Composable
fun AppleInsetGroupedSection(
    header: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = AppleTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        if (!header.isNullOrBlank()) {
            Text(
                text = header,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(start = 16.dp, bottom = 7.dp, end = 16.dp)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.secondaryBackground)
                .border(0.5.dp, colors.separator.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
            content = content
        )
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                fontSize = 12.sp,
                color = colors.secondaryLabel,
                lineHeight = 17.sp,
                modifier = Modifier.padding(start = 16.dp, top = 7.dp, end = 16.dp)
            )
        }
    }
}

/** Authentic iOS Settings row with colorful squircle icon badge, trailing value & chevron. */
@Composable
fun AppleSettingsRow(
    title: String,
    subtitle: String? = null,
    valueText: String? = null,
    icon: ImageVector? = null,
    iconBgColor: Color = AppleTheme.colors.systemBlue,
    titleColor: Color = AppleTheme.colors.label,
    showChevron: Boolean = true,
    showDivider: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val colors = AppleTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .let { mod -> if (onClick != null) mod.clickable(onClick = onClick) else mod }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(29.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(iconBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontSize = 12.5.sp,
                        color = colors.secondaryLabel,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            } else {
                if (!valueText.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = valueText,
                        fontSize = 15.sp,
                        color = colors.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showChevron) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.tertiaryLabel,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = if (icon != null) 55.dp else 14.dp),
                thickness = 0.5.dp,
                color = colors.separator
            )
        }
    }
}

/** Authentic iOS Green Pill Toggle Switch. */
@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppleTheme.colors
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.systemGreen else if (colors.isDark) Color(0xFF39393D) else Color(0xFFE9E9EA),
        label = "switchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "switchThumb"
    )

    Box(
        modifier = modifier
            .width(51.dp)
            .height(31.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(27.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/** Spring-animated iOS primary pill CTA button. */
@Composable
fun ApplePillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = AppleTheme.colors.systemBlue,
    contentColor: Color = Color.White,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "btnScale"
    )

    Row(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) containerColor else containerColor.copy(alpha = 0.45f))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            color = contentColor,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** iOS Bottom Sheet navigation header with Cancel / Title / Action. */
@Composable
fun AppleSheetHeader(
    title: String,
    cancelText: String = "取消",
    confirmText: String? = null,
    confirmEnabled: Boolean = true,
    onCancel: () -> Unit,
    onConfirm: (() -> Unit)? = null
) {
    val colors = AppleTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = cancelText,
                fontSize = 16.sp,
                color = colors.systemBlue,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
            Text(
                text = title,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            if (confirmText != null && onConfirm != null) {
                Text(
                    text = confirmText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (confirmEnabled) colors.systemBlue else colors.tertiaryLabel,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = confirmEnabled, onClick = onConfirm)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                )
            } else {
                Spacer(Modifier.width(40.dp))
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
    }
}

/** Dynamic Island-inspired top floating notification toast. */
@Composable
fun AppleToastBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    val colors = AppleTheme.colors
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (colors.isDark) Color(0xF02C2C2E) else Color(0xF21C1C1E),
        shadowElevation = 10.dp,
        modifier = modifier.border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
    ) {
        Text(
            text = message,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }
}
