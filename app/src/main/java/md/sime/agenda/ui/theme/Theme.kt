package md.sime.agenda.ui.theme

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import md.sime.agenda.model.ThemeMode

@Immutable
data class SimePalette(
    val background: Color,
    val surface: Color,
    val surfaceSecondary: Color,
    val surfaceElevated: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val cardBorderAccent: Color,
    val cardBorderSim: Color,
    val glassBg: Color,
    val glassBgStrong: Color,
    val glassTopbarBg: Color,
    val glassBorder: Color,
    val glassActivePill: Color,
    val segActiveBg: Color,
    val backdrop: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentFg: Color,
    val accentSoft: Color,
    val avatarBg: Color,
    val avatarFg: Color,
    val switchOn: Color,
    val green: Color,
    val orange: Color,
    val red: Color,
    val indigo: Color,
    val badgeHighBg: Color,
    val badgeHighText: Color,
    val badgeMidBg: Color,
    val badgeMidText: Color,
    val badgeLowBg: Color,
    val badgeLowText: Color,
    val badgeQualBg: Color,
    val badgeQualText: Color,
    val badgeDescBg: Color,
    val badgeDescText: Color,
    val badgeAbsBg: Color,
    val badgeAbsText: Color,
    val subjectAccents: List<Color>,
    val isDark: Boolean
)

val DarkPalette = SimePalette(
    background = Color(0xFF000000),
    surface = Color(0xFF111113),
    surfaceSecondary = Color(0xFF1B1B1E),
    surfaceElevated = Color(0xFF26262A),
    hairline = Color(0x13FFFFFF),
    hairlineStrong = Color(0x24FFFFFF),
    cardBorderAccent = Color(0x47F5F5F7),
    cardBorderSim = Color(0x7AD4B483),
    glassBg = Color(0xBD161619),
    glassBgStrong = Color(0xF5141417),
    glassTopbarBg = Color(0xC2000000),
    glassBorder = Color(0x21FFFFFF),
    glassActivePill = Color(0x21FFFFFF),
    segActiveBg = Color(0xFF2E2E33),
    backdrop = Color(0xA8000000),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFF98989F),
    textMuted = Color(0xFF63636B),
    accent = Color(0xFFF5F5F7),
    accentFg = Color(0xFF0A0A0C),
    accentSoft = Color(0x1CF5F5F7),
    avatarBg = Color(0xFF242429),
    avatarFg = Color(0xFFF5F5F7),
    switchOn = Color(0xFF5B9F77),
    green = Color(0xFF88C9A1),
    orange = Color(0xFFD4B483),
    red = Color(0xFFD9736C),
    indigo = Color(0xFF9BA6C4),
    badgeHighBg = Color(0xFF88C9A1).copy(alpha = 0.11f),
    badgeHighText = Color(0xFF9AD4B0),
    badgeMidBg = Color(0xFFF5F5F7).copy(alpha = 0.08f),
    badgeMidText = Color(0xFFE2E2E7),
    badgeLowBg = Color(0xFFD9736C).copy(alpha = 0.13f),
    badgeLowText = Color(0xFFE58983),
    badgeQualBg = Color(0xFFD4B483).copy(alpha = 0.12f),
    badgeQualText = Color(0xFFDFC397),
    badgeDescBg = Color(0xFF9BA6C4).copy(alpha = 0.11f),
    badgeDescText = Color(0xFFAEB8D4),
    badgeAbsBg = Color(0xFFD9736C).copy(alpha = 0.15f),
    badgeAbsText = Color(0xFFE58983),
    subjectAccents = listOf(
        Color(0xFFF5F5F7).copy(alpha = 0.26f),
        Color(0xFF88C9A1).copy(alpha = 0.48f),
        Color(0xFFD4B483).copy(alpha = 0.48f),
        Color(0xFF9BA6C4).copy(alpha = 0.48f),
        Color(0xFFC4A8AE).copy(alpha = 0.44f)
    ),
    isDark = true
)

val LightPalette = SimePalette(
    background = Color(0xFFF4F4F5),
    surface = Color(0xFFFFFFFF),
    surfaceSecondary = Color(0x0F18181B),
    surfaceElevated = Color(0x1A18181B),
    hairline = Color(0x1818181B),
    hairlineStrong = Color(0x2918181B),
    cardBorderAccent = Color(0x4718181B),
    cardBorderSim = Color(0x6B8D6220),
    glassBg = Color(0xC2FFFFFF),
    glassBgStrong = Color(0xF7FFFFFF),
    glassTopbarBg = Color(0xC7F4F4F5),
    glassBorder = Color(0xE0FFFFFF),
    glassActivePill = Color(0x13141416),
    segActiveBg = Color(0xFFFFFFFF),
    backdrop = Color(0x610F0F14),
    textPrimary = Color(0xFF141416),
    textSecondary = Color(0xFF5C5C64),
    textMuted = Color(0xFF8A8A93),
    accent = Color(0xFF18181B),
    accentFg = Color(0xFFFFFFFF),
    accentSoft = Color(0x1318181B),
    avatarBg = Color(0xFF1C1C1F),
    avatarFg = Color(0xFFFFFFFF),
    switchOn = Color(0xFF246A46),
    green = Color(0xFF246A46),
    orange = Color(0xFF8D6220),
    red = Color(0xFFB23A34),
    indigo = Color(0xFF4B5775),
    badgeHighBg = Color(0xFF246A46).copy(alpha = 0.095f),
    badgeHighText = Color(0xFF1E5C3C),
    badgeMidBg = Color(0xFF18181B).copy(alpha = 0.065f),
    badgeMidText = Color(0xFF27272B),
    badgeLowBg = Color(0xFFB23A34).copy(alpha = 0.095f),
    badgeLowText = Color(0xFF9E302B),
    badgeQualBg = Color(0xFF8D6220).copy(alpha = 0.10f),
    badgeQualText = Color(0xFF7D5519),
    badgeDescBg = Color(0xFF4B5775).copy(alpha = 0.095f),
    badgeDescText = Color(0xFF424E6A),
    badgeAbsBg = Color(0xFFB23A34).copy(alpha = 0.105f),
    badgeAbsText = Color(0xFFA6332E),
    subjectAccents = listOf(
        Color(0xFF18181B).copy(alpha = 0.24f),
        Color(0xFF246A46).copy(alpha = 0.42f),
        Color(0xFF8D6220).copy(alpha = 0.42f),
        Color(0xFF4B5775).copy(alpha = 0.42f),
        Color(0xFF8C5862).copy(alpha = 0.40f)
    ),
    isDark = false
)

val LocalSimePalette = staticCompositionLocalOf { DarkPalette }

object SimeTheme {
    val colors: SimePalette
        @Composable get() = LocalSimePalette.current
}

private val SimeTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 42.sp,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.65).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.9).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.35).sp,
        fontFeatureSettings = "tnum"
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum"
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontFeatureSettings = "tnum"
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 21.sp,
        fontFeatureSettings = "tnum"
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun SimeAgendaTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val palette = when (themeMode) {
        ThemeMode.SYSTEM -> if (systemDark) DarkPalette else LightPalette
        ThemeMode.DARK -> DarkPalette
        ThemeMode.LIGHT -> LightPalette
    }

    val m3Scheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentFg,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.hairline,
            error = palette.red
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.accentFg,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.hairline,
            error = palette.red
        )
    }

    CompositionLocalProvider(LocalSimePalette provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = SimeTypography,
            content = content
        )
    }
}

fun gradeColor(grade: Int?, palette: SimePalette): Color {
    return when {
        grade == null -> palette.textSecondary
        grade >= 9 -> palette.green
        grade >= 7 -> palette.textPrimary
        grade >= 5 -> palette.orange
        else -> palette.red
    }
}
