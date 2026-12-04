package com.heasafe.aura.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import com.heasafe.aura.ui.theme.LocalAuraGlass

/**
 * 玻璃材质（Apple Liquid Glass 的功能化用法）。
 *
 * Apple HIG 的核心规则：**玻璃只属于功能层**（导航栏、工具栏、悬浮控件），
 * "Do not apply glass to content" —— 列表与主要内容用标准材质，不用玻璃。
 * 旧实现把每个列表容器都做成玻璃 + 高光 + 描边，这是「塑料感」的真正来源。
 *
 * 现在：
 *  - [contentSurface] 列表/内容容器：标准材质（纯色 surface + 发丝边），无高光无模糊
 *  - [hazeGlass] 导航栏/悬浮面板：真实背景模糊 + 投影
 *  - [liquidGlass] 悬浮圆形按钮：高透 + 发丝边
 */

/** 内容层容器：标准材质。列表、设置项、防护项都用它。 */
@Composable
fun Modifier.contentSurface(shape: Shape): Modifier {
    val g = LocalAuraGlass.current
    return this
        .clip(shape)
        .background(MaterialTheme.colorScheme.surface)
        .border(0.5.dp, g.hairline, shape)
}

/**
 * 行组容器：内容层用标准材质，不用玻璃（Apple: glass 不用于 content）。
 * 名字保留 glassCard 以免改动所有调用点；实现指向 [contentSurface]。
 */
@Composable
fun Modifier.glassCard(shape: Shape): Modifier = contentSurface(shape)

/** 悬浮层玻璃（导航栏/面板）：真实背景模糊 + 投影。 */
@Composable
fun Modifier.hazeGlass(state: HazeState, shape: Shape): Modifier {
    val g = LocalAuraGlass.current
    val base = if (g.isDark) Color(0xFF131A2C) else Color.White
    return this
        .shadow(
            elevation = 12.dp, shape = shape, clip = false,
            ambientColor = Color.Black.copy(alpha = if (g.isDark) 0.40f else 0.06f),
            spotColor = Color.Black.copy(alpha = if (g.isDark) 0.50f else 0.10f)
        )
        .graphicsLayer { clip = true; this.shape = shape }
        .hazeChild(
            state = state,
            style = HazeStyle(
                backgroundColor = base,
                tint = HazeTint(g.tint),
                blurRadius = 24.dp
            )
        )
        .drawBehind {
            drawRect(color = g.specular, size = Size(size.width, 1.dp.toPx()))
        }
        .border(0.5.dp, g.edge, shape)
}

/** 媒体上方的高透玻璃（浏览页顶部工具层的圆形按钮）：不模糊，只做轻透 + 发丝边。 */
@Composable
fun Modifier.liquidGlass(shape: Shape): Modifier {
    val g = LocalAuraGlass.current
    return this
        .clip(shape)
        .background(g.tint.copy(alpha = if (g.isDark) 0.55f else 0.80f))
        .drawBehind {
            drawRect(color = g.specular, size = Size(size.width, 1.dp.toPx()))
        }
        .border(0.5.dp, g.edge, shape)
}

/** 兼容旧调用点（无 shape 参数的默认形态）。 */
@Composable
fun Modifier.glassCard(): Modifier = glassCard(com.heasafe.aura.ui.theme.AuraRadius.row)

@Composable
fun Modifier.liquidGlass(): Modifier = liquidGlass(androidx.compose.foundation.shape.CircleShape)

@Composable
fun Modifier.hazeGlass(state: HazeState): Modifier =
    hazeGlass(state, com.heasafe.aura.ui.theme.AuraRadius.pill)
