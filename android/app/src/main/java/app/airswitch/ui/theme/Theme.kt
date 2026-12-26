package app.airswitch.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AirColors {
    val Background = Color(0xFF0A0C0F)
    val Surface = Color(0xFF13161B)
    val SurfaceHigh = Color(0xFF1A1E25)
    val Outline = Color(0xFF262B34)
    val ElectricBlue = Color(0xFF2E7DFF)
    val Cyan = Color(0xFF22D3EE)
    val TextPrimary = Color(0xFFF2F4F7)
    val TextSecondary = Color(0xFF9AA3B2)
    val TextMuted = Color(0xFF6B7280)
    val Positive = Color(0xFF2DD4BF)
    val Warning = Color(0xFFF5A524)
    val Danger = Color(0xFFFF5C5C)
}

private val scheme = darkColorScheme(
    primary = AirColors.ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF12305F),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = AirColors.Cyan,
    onSecondary = Color(0xFF00242B),
    background = AirColors.Background,
    onBackground = AirColors.TextPrimary,
    surface = AirColors.Surface,
    onSurface = AirColors.TextPrimary,
    surfaceVariant = AirColors.SurfaceHigh,
    onSurfaceVariant = AirColors.TextSecondary,
    surfaceContainer = AirColors.Surface,
    surfaceContainerHigh = AirColors.SurfaceHigh,
    surfaceContainerHighest = AirColors.SurfaceHigh,
    outline = AirColors.Outline,
    outlineVariant = AirColors.Outline,
    error = AirColors.Danger,
)

private val typography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
)

@Composable
fun AirSwitchTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
