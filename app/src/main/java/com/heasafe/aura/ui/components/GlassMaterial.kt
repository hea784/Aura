package com.heasafe.aura.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/**
 * iOS 27 Liquid Glass（Apple HIG Materials）：
 *  - regular 变体：真实背景模糊 + 亮度调整（Haze），用于内容上方的功能层；
 *  - clear 变体：高透 + 高光/折射边缘，用于媒体（视频/图片）上方；
 *  - 玻璃仅用于功能层（工具栏/TabBar/面板），内容层用标准材质。
 * 高光（specular）+ 发丝折射描边模拟玻璃边缘反光。
 */

private fun DrawScope.drawSpecular(dark: Boolean) {
    // 顶部高光：玻璃上缘的反光 sheen
    drawRect(
        brush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (dark) 0.22f else 0.45f),
                Color.White.copy(alpha = 0f)
            ),
            startY = 0f,
            endY = size.height * 0.5f
        ),
        size = Size(size.width, size.height * 0.5f)
    )
    // 上缘一条更亮的折射边
    drawRect(
        color = Color.White.copy(alpha = if (dark) 0.18f else 0.65f),
        size = Size(size.width, 1.dp.toPx())
    )
}

/** clear 变体：高透玻璃 + 高光/折射边（媒体上方）。 */
@Composable
fun Modifier.liquidGlass(shape: Shape = CircleShape): Modifier {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val body = if (dark) {
        Brush.verticalGradient(
            listOf(Color(0xFFFFFFFF).copy(alpha = 0.10f), Color(0xFFFFFFFF).copy(alpha = 0.04f))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.35f))
        )
    }
    val edge = if (dark) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.75f)
    return this
        .clip(shape)
        .background(body)
        .drawBehind { drawSpecular(dark) }
        .border(0.5.dp, edge, shape)
}

/** 内容层可用的半透明玻璃卡片：按当前 MaterialTheme 实际亮度取色（跟随应用内主题切换）。 */
@Composable
fun Modifier.glassCard(shape: Shape = RoundedCornerShape(24.dp)): Modifier {
    // 用 colorScheme 背景亮度判断深浅，避免 isSystemInDarkTheme 不跟随应用内主题
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // 深色用主题 surface 的蓝黑底，浅色保持纯白磨砂
    val body = if (dark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)
    else Color.White.copy(alpha = 0.46f)
    val edge = if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.9f)
    return this
        .clip(shape)
        .background(body)
        .drawBehind { drawSpecular(dark) }
        .border(0.5.dp, edge, shape)
}

/** regular 变体：Haze 真实背景模糊 + 亮度 tint + 高光/折射边（内容上方）。 */
@Composable
fun Modifier.hazeGlass(state: HazeState, shape: Shape = CircleShape): Modifier {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val base = if (dark) MaterialTheme.colorScheme.surface else Color.White
    val edge = if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.75f)
    return this
        // 柔和投影增强轮廓（浅色背景上玻璃边界更清晰）
        .shadow(
            elevation = 10.dp, shape = shape, clip = false,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.35f else 0.07f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.45f else 0.10f)
        )
        // 先按形状裁剪（graphicsLayer 才能真正裁掉 hazeChild 的模糊层，clip 顺序在后会漏出矩形）
        .graphicsLayer { clip = true; this.shape = shape }
        .hazeChild(
            state = state,
            style = HazeStyle(
                backgroundColor = base,
                tint = HazeTint(base.copy(alpha = if (dark) 0.28f else 0.62f)),
                blurRadius = 20.dp // ui-ux-pro-max: backdrop blur 10-20px 区间
            )
        )
        .drawBehind { drawSpecular(dark) }
        .border(0.5.dp, edge, shape)
}
