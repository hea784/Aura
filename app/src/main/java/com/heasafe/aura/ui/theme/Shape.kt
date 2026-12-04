package com.heasafe.aura.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * 圆角体系收敛到 12–16dp：过大的圆角（24–36dp）会让容器显得像塑料片。
 * 胶囊形只留给小控件（搜索框、分段控件、开关），不用于列表容器。
 */
val AuraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

/** 语义化圆角常量：组件直接引用，避免到处写魔法数字。 */
object AuraRadius {
    val row = RoundedCornerShape(16.dp)      // 行组容器
    val tile = RoundedCornerShape(10.dp)     // 图标块
    val pill = RoundedCornerShape(50)        // 搜索框 / 分段控件
    val panel = RoundedCornerShape(20.dp)    // 底部面板（唯一允许略大的）
}
