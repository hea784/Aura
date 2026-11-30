package com.heasafe.aura.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * iOS 27 液态玻璃按压动效（客体连续性）：
 * 按下 → 按钮弹簧收缩（scale 0.9）+ 触点水珠涟漪扩散 + 高光增强；
 * 抬起 → 弹性回弹（overshoot）+ 涟漪淡出。Menu/面板从按钮飞出时由 [liquidMenuEnter] 承接。
 * 遵循 skill：pressed/active 即时反馈、spatial continuity、reduce-motion。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiquidIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp, // 满足 Android ≥48dp 触摸目标（ui-ux-pro-max 审查项）
    shape: Shape = CircleShape,
    reduceMotion: Boolean = false,
    solidColor: Color? = null, // 非空时用实心材质（主操作 FAB）
    bare: Boolean = false, // 无玻璃底：仅保留按压缩放与水珠涟漪（列表行内操作）
    iconSize: Dp? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val ripple = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = if (reduceMotion) tween(0) else spring(
            dampingRatio = if (pressed) 0.75f else 0.58f, // 抬起过冲回弹
            stiffness = 620f
        ),
        label = "liquid-press"
    )

    LaunchedEffect(pressed) {
        if (reduceMotion) return@LaunchedEffect
        if (pressed) {
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
        } else {
            ripple.animateTo(0f, tween(220))
        }
    }

    Box(
        modifier
            .size(size) // 视觉尺寸
            .scale(scale)
            .clip(shape)
            .then(
                when {
                    solidColor != null -> Modifier.background(solidColor)
                    bare -> Modifier
                    else -> Modifier.liquidGlass(shape)
                }
            )
            .drawBehind {
                val p = ripple.value
                if (p > 0f) {
                    // 水珠涟漪：从中心扩散的圆环；无底形态用图标色，避免浅色背景上白色不可见
                    val core = if (bare) tint else Color.White
                    val r = this.size.minDimension * p * 0.55f
                    drawCircle(
                        color = core.copy(alpha = 0.22f * (1f - p)),
                        radius = r,
                        center = Offset(this.size.width / 2f, this.size.height / 2f)
                    )
                    drawCircle(
                        color = core.copy(alpha = 0.38f * (1f - p)),
                        radius = r * 0.6f,
                        center = Offset(this.size.width / 2f, this.size.height / 2f)
                    )
                }
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.Icon(
            imageVector = icon, contentDescription = contentDescription,
            tint = tint, modifier = Modifier.size(iconSize ?: (size.value * 0.5f).dp)
        )
    }
}

/** 胶囊按钮的液态按压（用于分段控件/主操作）。 */
@Composable
fun LiquidPressSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "liquid-surface"
    )
    Box(
        modifier.scale(scale).clip(shape).combinedClickable(
            interactionSource = interaction, indication = null, onClick = onClick
        ),
        contentAlignment = Alignment.Center
    ) { content() }
}
