package com.provodnik.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4FA8E8),
    onPrimary = Color(0xFF04263F),
    primaryContainer = Color(0xFF123A58),
    onPrimaryContainer = Color(0xFFD5EAFF),
    secondary = Color(0xFF9DC6E8),
    onSecondary = Color(0xFF0A2A42),
    secondaryContainer = Color(0xFF17364D),
    onSecondaryContainer = Color(0xFFD5EAFF),
    tertiary = Color(0xFFF2C14E),
    onTertiary = Color(0xFF3A2A00),
    background = Color(0xFF1B1B1B),
    onBackground = Color(0xFFF3F3F3),
    surface = Color(0xFF202020),
    onSurface = Color(0xFFF3F3F3),
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFFA8A8A8),
    outline = Color(0xFF3E3E3E),
    outlineVariant = Color(0xFF303030),
    error = Color(0xFFE86B5A),
    onError = Color(0xFF2B0906),
    errorContainer = Color(0xFF5A1A12),
    onErrorContainer = Color(0xFFFFDAD4),
    surfaceContainerLowest = Color(0xFF181818),
    surfaceContainerLow = Color(0xFF232323),
    surfaceContainer = Color(0xFF272727),
    surfaceContainerHigh = Color(0xFF303030),
    surfaceContainerHighest = Color(0xFF383838),
    scrim = Color(0xFF000000),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0067C0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E7FF),
    onPrimaryContainer = Color(0xFF001C38),
    secondary = Color(0xFF4F6F8F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD3E7FF),
    onSecondaryContainer = Color(0xFF001C38),
    tertiary = Color(0xFF8A6100),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF3F3F3),
    onBackground = Color(0xFF1A1A1A),
    surface = Color(0xFFFAFAFA),
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFECECEC),
    onSurfaceVariant = Color(0xFF5A5A5A),
    outline = Color(0xFFC4C4C4),
    outlineVariant = Color(0xFFDDDDDD),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F7F7),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF0F0F0),
    surfaceContainerHighest = Color(0xFFE8E8E8),
    scrim = Color(0xFF000000),
)

private val ProvodnikTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun ProvodnikTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = ProvodnikTypography,
        content = content,
    )
}
