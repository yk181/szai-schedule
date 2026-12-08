package cn.edu.szai.schedule.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import cn.edu.szai.schedule.model.ThemeMode

@Immutable
data class CourseColorPalette(
    val name: String,
    val accent: Color,
    val container: Color,
    val onContainer: Color,
    val subText: Color,
    val border: Color
)

@Immutable
data class AppleColors(
    val isDark: Boolean,
    val background: Color,
    val secondaryBackground: Color,
    val tertiaryBackground: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    val gridLine: Color,
    val systemBlue: Color,
    val systemGreen: Color,
    val systemRed: Color,
    val systemOrange: Color,
    val systemPurple: Color,
    val systemIndigo: Color,
    val systemTeal: Color,
    val systemPink: Color,
    val segmentedTrack: Color,
    val segmentedThumb: Color,
    val ghostFill: Color,
    val ghostText: Color,
    val coursePalettes: List<CourseColorPalette>
)

private val LightCoursePalettes = listOf(
    CourseColorPalette("天空蓝", Color(0xFF007AFF), Color(0xFFE7F3FF), Color(0xFF00408F), Color(0xFF1A64B8), Color(0x33007AFF)),
    CourseColorPalette("翠竹绿", Color(0xFF28B44D), Color(0xFFE6F8EB), Color(0xFF125A26), Color(0xFF247A3C), Color(0x3328B44D)),
    CourseColorPalette("暖阳橙", Color(0xFFFF9500), Color(0xFFFFF2DF), Color(0xFF7D4500), Color(0xFFB36600), Color(0x33FF9500)),
    CourseColorPalette("薰衣紫", Color(0xFFAF52DE), Color(0xFFF5E9FC), Color(0xFF561D73), Color(0xFF8135A8), Color(0x33AF52DE)),
    CourseColorPalette("珊瑚红", Color(0xFFFF2D55), Color(0xFFFFE8ED), Color(0xFF870B25), Color(0xFFC21E3E), Color(0x33FF2D55)),
    CourseColorPalette("湖水青", Color(0xFF1AA7EC), Color(0xFFE5F6FD), Color(0xFF095175), Color(0xFF1477A8), Color(0x331AA7EC)),
    CourseColorPalette("琥珀金", Color(0xFFD99B00), Color(0xFFFEF7DE), Color(0xFF6B4C00), Color(0xFF996E00), Color(0x33D99B00)),
    CourseColorPalette("靛青蓝", Color(0xFF5856D6), Color(0xFFECECFD), Color(0xFF272578), Color(0xFF4543B0), Color(0x335856D6)),
    CourseColorPalette("薄荷青", Color(0xFF00B8B0), Color(0xFFE3F9F8), Color(0xFF005753), Color(0xFF00807A), Color(0x3300B8B0)),
    CourseColorPalette("柔雾棕", Color(0xFFA2845E), Color(0xFFF5EFE7), Color(0xFF523F28), Color(0xFF7A6141), Color(0x33A2845E))
)

private val DarkCoursePalettes = listOf(
    CourseColorPalette("天空蓝", Color(0xFF0A84FF), Color(0x380A84FF), Color(0xFFD4EAFF), Color(0xFF8CC4FF), Color(0x550A84FF)),
    CourseColorPalette("翠竹绿", Color(0xFF30D158), Color(0x3830D158), Color(0xFFD5F9DF), Color(0xFF86E59F), Color(0x5530D158)),
    CourseColorPalette("暖阳橙", Color(0xFFFF9F0A), Color(0x38FF9F0A), Color(0xFFFFE9C7), Color(0xFFFFC978), Color(0x55FF9F0A)),
    CourseColorPalette("薰衣紫", Color(0xFFBF5AF2), Color(0x38BF5AF2), Color(0xFFF2DCFF), Color(0xFFDDA1FA), Color(0x55BF5AF2)),
    CourseColorPalette("珊瑚红", Color(0xFFFF375F), Color(0x38FF375F), Color(0xFFFFD6DF), Color(0xFFFF8AA1), Color(0x55FF375F)),
    CourseColorPalette("湖水青", Color(0xFF64D2FF), Color(0x3864D2FF), Color(0xFFD9F4FF), Color(0xFF9BE4FF), Color(0x5564D2FF)),
    CourseColorPalette("琥珀金", Color(0xFFFFD60A), Color(0x33FFD60A), Color(0xFFFFF5C2), Color(0xFFFFE56B), Color(0x50FFD60A)),
    CourseColorPalette("靛青蓝", Color(0xFF5E5CE6), Color(0x3D5E5CE6), Color(0xFFE0E0FF), Color(0xFFA7A6FF), Color(0x555E5CE6)),
    CourseColorPalette("薄荷青", Color(0xFF63E6E2), Color(0x3363E6E2), Color(0xFFD8FAF9), Color(0xFF96EFEA), Color(0x5063E6E2)),
    CourseColorPalette("柔雾棕", Color(0xFFAC8E68), Color(0x38AC8E68), Color(0xFFF2E6D8), Color(0xFFD4BDA1), Color(0x55AC8E68))
)

val LightAppleColors = AppleColors(
    isDark = false,
    background = Color(0xFFF2F2F7),
    secondaryBackground = Color(0xFFFFFFFF),
    tertiaryBackground = Color(0xFFE5E5EA),
    glassSurface = Color(0xEBFFFFFF),
    glassBorder = Color(0x1F000000),
    label = Color(0xFF000000),
    secondaryLabel = Color(0x993C3C43),
    tertiaryLabel = Color(0x4D3C3C43),
    separator = Color(0x213C3C43),
    gridLine = Color(0x143C3C43),
    systemBlue = Color(0xFF007AFF),
    systemGreen = Color(0xFF34C759),
    systemRed = Color(0xFFFF3B30),
    systemOrange = Color(0xFFFF9500),
    systemPurple = Color(0xFFAF52DE),
    systemIndigo = Color(0xFF5856D6),
    systemTeal = Color(0xFF30B0C7),
    systemPink = Color(0xFFFF2D55),
    segmentedTrack = Color(0x1F767680),
    segmentedThumb = Color(0xFFFFFFFF),
    ghostFill = Color(0x14767680),
    ghostText = Color(0xFF8E8E93),
    coursePalettes = LightCoursePalettes
)

val DarkAppleColors = AppleColors(
    isDark = true,
    background = Color(0xFF000000),
    secondaryBackground = Color(0xFF1C1C1E),
    tertiaryBackground = Color(0xFF2C2C2E),
    glassSurface = Color(0xEB1C1C1E),
    glassBorder = Color(0x2BFFFFFF),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0x99EBEBF5),
    tertiaryLabel = Color(0x4DEBEBF5),
    separator = Color(0x5C545458),
    gridLine = Color(0x33545458),
    systemBlue = Color(0xFF0A84FF),
    systemGreen = Color(0xFF30D158),
    systemRed = Color(0xFFFF453A),
    systemOrange = Color(0xFFFF9F0A),
    systemPurple = Color(0xFFBF5AF2),
    systemIndigo = Color(0xFF5E5CE6),
    systemTeal = Color(0xFF40C8E0),
    systemPink = Color(0xFFFF375F),
    segmentedTrack = Color(0x3D767680),
    segmentedThumb = Color(0xFF3A3A3C),
    ghostFill = Color(0x24767680),
    ghostText = Color(0xFF8E8E93),
    coursePalettes = DarkCoursePalettes
)

val LocalAppleColors = staticCompositionLocalOf { LightAppleColors }

object AppleTheme {
    val colors: AppleColors
        @Composable
        get() = LocalAppleColors.current
}

private val AppleTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
        lineHeight = 36.sp
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp
    )
)

@Composable
fun SzaiAppleTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val appleColors = if (darkTheme) DarkAppleColors else LightAppleColors
    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = appleColors.systemBlue,
            onPrimary = Color.White,
            background = appleColors.background,
            onBackground = appleColors.label,
            surface = appleColors.secondaryBackground,
            onSurface = appleColors.label,
            surfaceVariant = appleColors.tertiaryBackground,
            onSurfaceVariant = appleColors.secondaryLabel,
            error = appleColors.systemRed,
            outline = appleColors.separator
        )
    } else {
        lightColorScheme(
            primary = appleColors.systemBlue,
            onPrimary = Color.White,
            background = appleColors.background,
            onBackground = appleColors.label,
            surface = appleColors.secondaryBackground,
            onSurface = appleColors.label,
            surfaceVariant = appleColors.tertiaryBackground,
            onSurfaceVariant = appleColors.secondaryLabel,
            error = appleColors.systemRed,
            outline = appleColors.separator
        )
    }

    CompositionLocalProvider(LocalAppleColors provides appleColors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = AppleTypography,
            content = content
        )
    }
}
