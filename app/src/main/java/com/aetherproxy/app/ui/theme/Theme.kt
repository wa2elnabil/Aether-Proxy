package com.aetherproxy.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.aetherproxy.app.data.model.ThemeMode

val ConnectedGreen = Color(0xFF34D399)
val WarningAmber = Color(0xFFFBBF24)
val DangerRed = Color(0xFFFF6B6B)
val ElectricIndigo = Color(0xFF7C7CFF)
val ElectricCyan = Color(0xFF22D3EE)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7C7EFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2A2A63),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF0B3944),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFF047857),
    onTertiary = Color.White,
    background = Color(0xFF070A12),
    onBackground = Color.White,
    surface = Color(0xFF0D1220),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF171F30),
    onSurfaceVariant = Color(0xFFE1E6F2),
    outline = Color(0xFF3A4660),
    outlineVariant = Color(0xFF1E273B),
    error = DangerRed,
    onError = Color.White,
    errorContainer = Color(0xFF4B1010),
    onErrorContainer = Color.White
)

/** True-black surfaces for OLED panels; text stays bright white. */
private val AmoledColors = DarkColors.copy(
    background = Color.Black,
    surface = Color(0xFF050505),
    surfaceVariant = Color(0xFF121212),
    primaryContainer = Color(0xFF1E1E4A),
    secondaryContainer = Color(0xFF062A33),
    outline = Color(0xFF333333),
    outlineVariant = Color(0xFF1C1C1C)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5148D8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E1FF),
    onPrimaryContainer = Color(0xFF130067),
    secondary = Color(0xFF067A8C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFB6EBF5),
    onSecondaryContainer = Color(0xFF001F25),
    tertiary = Color(0xFF087F5B),
    onTertiary = Color.White,
    background = Color(0xFFF6F7FC),
    onBackground = Color(0xFF12141C),
    surface = Color.White,
    onSurface = Color(0xFF12141C),
    surfaceVariant = Color(0xFFECEFF7),
    onSurfaceVariant = Color(0xFF4A5265),
    outline = Color(0xFFC5CBDA),
    outlineVariant = Color(0xFFDDE2EC),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val AetherTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 34.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    )
)

@Composable
fun AetherTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.AMOLED, ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colors = when {
        themeMode == ThemeMode.AMOLED -> AmoledColors
        dark -> DarkColors
        else -> LightColors
    }
    val view = LocalView.current
    val context = LocalContext.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AetherTypography
    ) {
        // Text with no explicit color (screen titles, plain labels) must follow the theme.
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}
