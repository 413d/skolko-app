package app.skolko.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.skolko.domain.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFAFAF9),
    onPrimary = Color(0xFF1C1917),
    secondary = Color(0xFFA8A29E),
    onSecondary = Color(0xFF1C1917),
    background = Color(0xFF0C0A09),
    onBackground = Color(0xFFFAFAF9),
    surface = Color(0xFF141210),
    onSurface = Color(0xFFFAFAF9),
    surfaceVariant = Color(0xFF262321),
    onSurfaceVariant = Color(0xFFA8A29E),
    surfaceContainer = Color(0xFF141210),
    surfaceContainerHigh = Color(0xFF1C1917),
    surfaceContainerHighest = Color(0xFF262321),
    outline = Color(0xFF292524),
    outlineVariant = Color(0xFF292524),
    error = Color(0xFFEF4444),
    onError = Color(0xFFFAFAF9),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1C1917),
    onPrimary = Color(0xFFFAFAF9),
    secondary = Color(0xFF78716C),
    onSecondary = Color(0xFFFAFAF9),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1C1917),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1917),
    surfaceVariant = Color(0xFFF5F5F4),
    onSurfaceVariant = Color(0xFF78716C),
    surfaceContainer = Color(0xFFFAFAF9),
    surfaceContainerHigh = Color(0xFFF5F5F4),
    surfaceContainerHighest = Color(0xFFE7E5E4),
    outline = Color(0xFFE7E5E4),
    outlineVariant = Color(0xFFE7E5E4),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
)

val SkolkoAmountTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 18.sp,
    lineHeight = 24.sp,
    fontFeatureSettings = "tnum",
)

val SkolkoCurrencyCodeStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.5.sp,
    fontFeatureSettings = "tnum",
)

val SkolkoBrandTitleStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.SemiBold,
    fontSize = 15.sp,
    lineHeight = 20.sp,
    letterSpacing = 3.sp,
)

private val SkolkoTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    ),
)

private val SkolkoShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
)

@Composable
fun resolveDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun SkolkoTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = SkolkoTypography,
        shapes = SkolkoShapes,
        content = content,
    )
}
