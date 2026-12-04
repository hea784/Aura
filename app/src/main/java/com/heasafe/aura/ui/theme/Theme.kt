package com.heasafe.aura.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Aura 视觉世界：卡片目录 × 午夜珐琅蓝。
 *
 * 色彩策略 = Restrained：中性色 + 单一强调色（钴蓝）。状态色按「地铁线路图」语义使用：
 * 绿=已保护、猩红=已拦截、琥珀=警告、钴蓝=当前选中。除此之外不出现装饰性彩色。
 * 深色不是浅色的反相：深色是午夜珐琅蓝（带蓝的近黑），浅色是冷调纸白。
 */

// ── 状态语义色（浅/深两套，保证对比度） ──────────────────────────────
val AuraBlue = Color(0xFF0A84FF)        // 钴蓝：选中 / 主操作
val AuraGreen = Color(0xFF30D158)       // 绿：已保护
val AuraRed = Color(0xFFFF453A)         // 猩红：已拦截 / 危险
val AuraOrange = Color(0xFFFF9F0A)      // 琥珀：警告
val AuraTeal = Color(0xFF64D2FF)        // 青：信息

// 兼容旧引用（浏览页图标着色）
val AuraIndigo = AuraBlue

// ── 深色：午夜珐琅蓝 ────────────────────────────────────────────────
private val MidnightEnamel = Color(0xFF0A0F1E)     // 底
private val MidnightSurface = Color(0xFF131A2C)    // 容器
private val MidnightSurfaceHigh = Color(0xFF1B2438) // 抬升容器
private val MidnightHairline = Color(0xFF28324A)   // 发丝分隔线
private val MidnightText = Color(0xFFF2F5FA)
private val MidnightTextDim = Color(0xFF93A0BC)    // 次级文字（对底 6.4:1）

private val DarkColors = darkColorScheme(
    primary = AuraBlue,
    onPrimary = Color(0xFF00182E),
    primaryContainer = Color(0xFF0E2A4A),
    onPrimaryContainer = Color(0xFFCFE6FF),
    secondary = Color(0xFF8FB8FF),
    secondaryContainer = MidnightSurfaceHigh,
    onSecondaryContainer = MidnightText,
    tertiary = AuraTeal,
    background = MidnightEnamel,
    onBackground = MidnightText,
    surface = MidnightSurface,
    onSurface = MidnightText,
    surfaceVariant = MidnightSurfaceHigh,
    onSurfaceVariant = MidnightTextDim,
    outline = MidnightHairline,
    outlineVariant = Color(0xFF1F283C),
    error = AuraRed,
    onError = Color(0xFF2A0604)
)

// ── 浅色：冷调纸白 ──────────────────────────────────────────────────
private val PaperWhite = Color(0xFFF7F8FA)
private val PaperSurface = Color(0xFFFFFFFF)
private val PaperSurfaceHigh = Color(0xFFEFF1F5)
private val PaperHairline = Color(0xFFDDE1E8)
private val PaperText = Color(0xFF10131A)
private val PaperTextDim = Color(0xFF5B6472)       // 次级文字（对底 6.1:1）

private val LightColors = lightColorScheme(
    primary = Color(0xFF0066D6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF00254A),
    secondary = Color(0xFF0066D6),
    secondaryContainer = PaperSurfaceHigh,
    onSecondaryContainer = PaperText,
    tertiary = Color(0xFF0077A8),
    background = PaperWhite,
    onBackground = PaperText,
    surface = PaperSurface,
    onSurface = PaperText,
    surfaceVariant = PaperSurfaceHigh,
    onSurfaceVariant = PaperTextDim,
    outline = PaperHairline,
    outlineVariant = Color(0xFFE8EBF0),
    error = Color(0xFFD1291E),
    onError = Color.White
)

/** 玻璃材质参数：随主题切换，组件从这里取值而不是各自判断深浅。 */
data class AuraGlass(
    val isDark: Boolean,
    val tint: Color,          // 玻璃底色（半透明）
    val edge: Color,          // 0.5dp 发丝描边
    val specular: Color,      // 顶部高光
    val hairline: Color,      // 组内分隔线
    val textDim: Color
)

val LocalAuraGlass = staticCompositionLocalOf {
    AuraGlass(false, Color.White, Color.White, Color.White, PaperHairline, PaperTextDim)
}

@Composable
fun AuraTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val glass = if (darkTheme) {
        AuraGlass(
            isDark = true,
            tint = MidnightSurface.copy(alpha = 0.62f),
            edge = Color.White.copy(alpha = 0.10f),
            specular = Color.White.copy(alpha = 0.07f),
            hairline = MidnightHairline,
            textDim = MidnightTextDim
        )
    } else {
        AuraGlass(
            isDark = false,
            tint = Color.White.copy(alpha = 0.72f),
            edge = Color(0xFF10131A).copy(alpha = 0.08f),
            specular = Color.White.copy(alpha = 0.9f),
            hairline = PaperHairline,
            textDim = PaperTextDim
        )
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

    CompositionLocalProvider(LocalAuraGlass provides glass) {
        MaterialTheme(
            colorScheme = colors,
            typography = AuraTypography,
            shapes = AuraShapes,
            content = content
        )
    }
}
