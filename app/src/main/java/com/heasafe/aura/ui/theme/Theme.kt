package com.heasafe.aura.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Apple 风格系统色板
val AuraBlue = Color(0xFF007AFF)
val AuraIndigo = Color(0xFF5E5CE6)
val AuraGreen = Color(0xFF34C759)
val AuraOrange = Color(0xFFFF9500)
val AuraRed = Color(0xFFFF3B30)
val AuraTeal = Color(0xFF30B0C7)

private val LightColors = lightColorScheme(
    primary = AuraBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    secondary = AuraIndigo,
    secondaryContainer = Color(0xFFE5E5FF),
    tertiary = AuraTeal,
    background = Color(0xFFF2F2F7),
    surface = Color.White,
    surfaceVariant = Color(0xFFF2F2F7),
    onBackground = Color(0xFF1C1C1E),
    onSurface = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFF8E8E93),
    outline = Color(0xFFC7C7CC),
    error = AuraRed
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6BA9FF),
    onPrimary = Color(0xFF04121F),
    primaryContainer = Color(0xFF1B3A63),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFF9E9BFF),
    secondaryContainer = Color(0xFF2B2B55),
    onSecondaryContainer = Color(0xFFE3E2FF),
    tertiary = Color(0xFF5FD3E8),
    // 深空蓝黑：与 auraBackground 渐变同色系，避免纯黑死板
    background = Color(0xFF0B1020),
    surface = Color(0xFF141B30),
    surfaceVariant = Color(0xFF222A44),
    onBackground = Color(0xFFF1F4FB),
    onSurface = Color(0xFFE8ECF6),
    onSurfaceVariant = Color(0xFF98A2C0),
    outline = Color(0xFF39415E),
    outlineVariant = Color(0xFF262E48),
    error = Color(0xFFFF6B63)
)

@Composable
fun AuraTheme(
    darkTheme: Boolean = false, // 浅色液态玻璃：靠背景氛围光斑 + 半透明磨砂呈现玻璃感
    dynamicColor: Boolean = false, // 默认关闭，保持定制造品牌观感
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = AuraTypography,
        shapes = AuraShapes,
        content = content
    )
}
