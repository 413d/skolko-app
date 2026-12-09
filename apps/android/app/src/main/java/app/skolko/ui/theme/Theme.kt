package app.skolko.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.skolko.R
import app.skolko.domain.ThemeMode

@Immutable
data class SkolkoExtendedColors(
    val copyContainer: Color,
    val onCopyContainer: Color,
    val deleteContainer: Color,
    val onDeleteContainer: Color,
)

private val DarkExtendedColors = SkolkoExtendedColors(
    copyContainer = Color(0xFF192920),
    onCopyContainer = Color(0xFF86EFAC),
    deleteContainer = Color(0xFF381818),
    onDeleteContainer = Color(0xFFF87171),
)

private val LightExtendedColors = SkolkoExtendedColors(
    copyContainer = Color(0xFFDCFCE7),
    onCopyContainer = Color(0xFF15803D),
    deleteContainer = Color(0xFFFEE2E2),
    onDeleteContainer = Color(0xFFDC2626),
)

val LocalSkolkoColors = staticCompositionLocalOf { DarkExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFAFAF9),
    onPrimary = Color(0xFF141210),
    primaryContainer = Color(0xFF2B2623),
    onPrimaryContainer = Color(0xFFFAFAF9),
    secondary = Color(0xFF9C958F),
    onSecondary = Color(0xFF141210),
    background = Color(0xFF0C0A09),
    onBackground = Color(0xFFFAFAF9),
    surface = Color(0xFF171412),
    onSurface = Color(0xFFFAFAF9),
    surfaceVariant = Color(0xFF24201D),
    onSurfaceVariant = Color(0xFF9C958F),
    surfaceContainerLowest = Color(0xFF0C0A09),
    surfaceContainerLow = Color(0xFF141210),
    surfaceContainer = Color(0xFF171412),
    surfaceContainerHigh = Color(0xFF24201D),
    surfaceContainerHighest = Color(0xFF2E2A26),
    outline = Color(0xFF2E2A26),
    outlineVariant = Color(0x38FAFAF9),
    error = Color(0xFFF87171),
    onError = Color(0xFF381818),
    errorContainer = Color(0xFF381818),
    onErrorContainer = Color(0xFFF87171),
    inverseSurface = Color(0xFF2B2623),
    inverseOnSurface = Color(0xFFFAFAF9),
    inversePrimary = Color(0xFFFAFAF9),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF171412),
    onPrimary = Color(0xFFFAFAF9),
    primaryContainer = Color(0xFFEAE7E1),
    onPrimaryContainer = Color(0xFF171412),
    secondary = Color(0xFF6F6963),
    onSecondary = Color(0xFFFAFAF9),
    background = Color(0xFFF5F4F1),
    onBackground = Color(0xFF171412),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171412),
    surfaceVariant = Color(0xFFECEAE5),
    onSurfaceVariant = Color(0xFF6F6963),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFAF8),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFECEAE5),
    surfaceContainerHighest = Color(0xFFE2DFD9),
    outline = Color(0xFFE2DFD9),
    outlineVariant = Color(0x38171412),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFFDC2626),
    inverseSurface = Color(0xFF1C1917),
    inverseOnSurface = Color(0xFFFAFAF9),
    inversePrimary = Color(0xFFFAFAF9),
)

@OptIn(ExperimentalTextApi::class)
val ManropeFontFamily = FontFamily(
    Font(
        resId = R.font.manrope_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.manrope_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.manrope_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.manrope_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
)

val SkolkoAmountTextStyle = TextStyle(
    fontFamily = ManropeFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 22.sp,
    lineHeight = 28.sp,
    letterSpacing = (-0.4).sp,
    fontFeatureSettings = "tnum",
)

val SkolkoCurrencyCodeStyle = TextStyle(
    fontFamily = ManropeFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    letterSpacing = 0.sp,
    fontFeatureSettings = "tnum",
)

val SkolkoBrandTitleStyle = TextStyle(
    fontFamily = ManropeFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 18.sp,
    lineHeight = 24.sp,
    letterSpacing = (-0.2).sp,
)

private val SkolkoTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    ),
    labelLarge = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    ),
)

private val SkolkoShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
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
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    CompositionLocalProvider(LocalSkolkoColors provides extendedColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = SkolkoTypography,
            shapes = SkolkoShapes,
            content = content,
        )
    }
}
