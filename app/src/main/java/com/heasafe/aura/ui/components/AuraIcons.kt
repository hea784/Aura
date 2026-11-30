package com.heasafe.aura.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * SF Symbols 风格自绘单线图标：统一 24×24 网格、1.8 描边、圆角端点/连接，
 * 比 Material Filled 更轻、更接近 iOS 系统符号观感。
 */
object AuraIcons {

    private fun builder(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name, defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                fill = null
            ) { block() }
        }.build()

    /** 网格（空间）：2×2 四个圆角方块。 */
    val Grid: ImageVector by lazy {
        builder("AuraGrid") {
            // 四宫格
            moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
            moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
            moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
            moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close()
        }
    }

    /** 盾牌（防护）：轮廓 + 中心勾。 */
    val Shield: ImageVector by lazy {
        builder("AuraShield") {
            moveTo(12f, 3f)
            curveTo(14.6f, 4.2f, 17.2f, 4.9f, 19.5f, 5.2f)
            curveTo(19.7f, 8.4f, 19.2f, 12.4f, 17.6f, 15.6f)
            curveTo(16.4f, 17.9f, 14.4f, 19.6f, 12f, 21f)
            curveTo(9.6f, 19.6f, 7.6f, 17.9f, 6.4f, 15.6f)
            curveTo(4.8f, 12.4f, 4.3f, 8.4f, 4.5f, 5.2f)
            curveTo(6.8f, 4.9f, 9.4f, 4.2f, 12f, 3f)
            close()
            // 勾
            moveTo(8.6f, 11.8f); lineTo(11f, 14.2f); lineTo(15.6f, 9.6f)
        }
    }

    /** 设置：iOS 滑块（三条轨道 + 圆钮），比小尺寸齿轮更易辨识。 */
    val Gear: ImageVector by lazy {
        builder("AuraSliders") {
            // 上轨 + 右钮
            moveTo(3.6f, 7.2f); lineTo(12.4f, 7.2f)
            moveTo(16.8f, 7.2f); lineTo(20.4f, 7.2f)
            moveTo(14.6f, 7.2f)
            curveTo(15.8f, 7.2f, 16.8f, 8.2f, 16.8f, 9.4f)
            curveTo(16.8f, 10.6f, 15.8f, 11.6f, 14.6f, 11.6f)
            curveTo(13.4f, 11.6f, 12.4f, 10.6f, 12.4f, 9.4f)
            curveTo(12.4f, 8.2f, 13.4f, 7.2f, 14.6f, 7.2f)
            close()
            // 中轨 + 左钮
            moveTo(3.6f, 16.8f); lineTo(7.2f, 16.8f)
            moveTo(11.6f, 16.8f); lineTo(20.4f, 16.8f)
            moveTo(9.4f, 16.8f)
            curveTo(10.6f, 16.8f, 11.6f, 15.8f, 11.6f, 14.6f)
            curveTo(11.6f, 13.4f, 10.6f, 12.4f, 9.4f, 12.4f)
            curveTo(8.2f, 12.4f, 7.2f, 13.4f, 7.2f, 14.6f)
            curveTo(7.2f, 15.8f, 8.2f, 16.8f, 9.4f, 16.8f)
            close()
        }
    }

    /** 返回箭头。 */
    val ChevronLeft: ImageVector by lazy {
        builder("AuraChevronLeft") {
            moveTo(14.5f, 5f); lineTo(7.5f, 12f); lineTo(14.5f, 19f)
        }
    }

    /** 向右指示（列表行）。 */
    val ChevronRight: ImageVector by lazy {
        builder("AuraChevronRight") {
            moveTo(9.5f, 5f); lineTo(16.5f, 12f); lineTo(9.5f, 19f)
        }
    }

    /** 向上折叠。 */
    val ChevronUp: ImageVector by lazy {
        builder("AuraChevronUp") {
            moveTo(5f, 15f); lineTo(12f, 8f); lineTo(19f, 15f)
        }
    }

    /** 向下展开。 */
    val ChevronDown: ImageVector by lazy {
        builder("AuraChevronDown") {
            moveTo(5f, 9f); lineTo(12f, 16f); lineTo(19f, 9f)
        }
    }

    /** 加号。 */
    val Plus: ImageVector by lazy {
        builder("AuraPlus") {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    /** 星（收藏）。 */
    val Star: ImageVector by lazy {
        builder("AuraStar") {
            moveTo(12f, 3.6f)
            lineTo(14.6f, 9.1f); lineTo(20.6f, 9.9f)
            lineTo(16.2f, 14.1f); lineTo(17.3f, 20f)
            lineTo(12f, 17.2f); lineTo(6.7f, 20f)
            lineTo(7.8f, 14.1f); lineTo(3.4f, 9.9f)
            lineTo(9.4f, 9.1f)
            close()
        }
    }

    /** 垃圾桶（删除）。 */
    val Trash: ImageVector by lazy {
        builder("AuraTrash") {
            moveTo(4.5f, 6.8f); lineTo(19.5f, 6.8f)
            moveTo(9.5f, 6.8f); lineTo(9.5f, 4.4f); lineTo(14.5f, 4.4f); lineTo(14.5f, 6.8f)
            moveTo(6.6f, 6.8f); lineTo(7.6f, 20f); lineTo(16.4f, 20f); lineTo(17.4f, 6.8f)
            moveTo(10.3f, 10.4f); lineTo(10.6f, 16.6f)
            moveTo(13.7f, 10.4f); lineTo(13.4f, 16.6f)
        }
    }

    /** 列表（日志）。 */
    val List: ImageVector by lazy {
        builder("AuraList") {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(4f, 12f); lineTo(20f, 12f)
            moveTo(4f, 17f); lineTo(14f, 17f)
        }
    }

    /** 刷新（检查更新）。 */
    val Refresh: ImageVector by lazy {
        builder("AuraRefresh") {
            moveTo(19.2f, 12f)
            curveTo(19.2f, 16f, 16f, 19.2f, 12f, 19.2f)
            curveTo(8f, 19.2f, 4.8f, 16f, 4.8f, 12f)
            curveTo(4.8f, 8f, 8f, 4.8f, 12f, 4.8f)
            curveTo(14.4f, 4.8f, 16.5f, 6f, 17.8f, 7.8f)
            moveTo(17.8f, 4f); lineTo(17.8f, 8.2f); lineTo(13.6f, 8.2f)
        }
    }

    /** 火花（画质增强）。 */
    val Sparkles: ImageVector by lazy {
        builder("AuraSparkles") {
            moveTo(12f, 3.5f)
            lineTo(13.6f, 8.4f); lineTo(18.5f, 10f)
            lineTo(13.6f, 11.6f); lineTo(12f, 16.5f)
            lineTo(10.4f, 11.6f); lineTo(5.5f, 10f)
            lineTo(10.4f, 8.4f)
            close()
            moveTo(18f, 15f); lineTo(18.8f, 17.2f); lineTo(21f, 18f)
            lineTo(18.8f, 18.8f); lineTo(18f, 21f)
            lineTo(17.2f, 18.8f); lineTo(15f, 18f)
            lineTo(17.2f, 17.2f)
            close()
        }
    }

    /** 关闭。 */
    val Close: ImageVector by lazy {
        builder("AuraClose") {
            moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f)
            moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
        }
    }

    /** 视频设置（探测提示）。 */
    val Video: ImageVector by lazy {
        builder("AuraVideo") {
            moveTo(3.6f, 6.6f); lineTo(14.4f, 6.6f); lineTo(14.4f, 17.4f); lineTo(3.6f, 17.4f); close()
            moveTo(14.4f, 10.6f); lineTo(20.4f, 7.6f); lineTo(20.4f, 16.4f); lineTo(14.4f, 13.4f)
        }
    }

    /** 屏蔽（广告订阅）。 */
    val Block: ImageVector by lazy {
        builder("AuraBlock") {
            moveTo(12f, 4.2f)
            curveTo(16.3f, 4.2f, 19.8f, 7.7f, 19.8f, 12f)
            curveTo(19.8f, 16.3f, 16.3f, 19.8f, 12f, 19.8f)
            curveTo(7.7f, 19.8f, 4.2f, 16.3f, 4.2f, 12f)
            curveTo(4.2f, 7.7f, 7.7f, 4.2f, 12f, 4.2f)
            close()
            moveTo(6.9f, 6.9f); lineTo(17.1f, 17.1f)
        }
    }

    /** 链接（空状态）。 */
    val Link: ImageVector by lazy {
        builder("AuraLink") {
            moveTo(10.2f, 13.8f)
            curveTo(11.3f, 14.9f, 13.1f, 14.9f, 14.2f, 13.8f)
            lineTo(17.4f, 10.6f)
            curveTo(18.5f, 9.5f, 18.5f, 7.7f, 17.4f, 6.6f)
            curveTo(16.3f, 5.5f, 14.5f, 5.5f, 13.4f, 6.6f)
            lineTo(12.4f, 7.6f)
            moveTo(13.8f, 10.2f)
            curveTo(12.7f, 9.1f, 10.9f, 9.1f, 9.8f, 10.2f)
            lineTo(6.6f, 13.4f)
            curveTo(5.5f, 14.5f, 5.5f, 16.3f, 6.6f, 17.4f)
            curveTo(7.7f, 18.5f, 9.5f, 18.5f, 10.6f, 17.4f)
            lineTo(11.6f, 16.4f)
        }
    }

    /** 对勾（防护已开启）。 */
    val Check: ImageVector by lazy {
        builder("AuraCheck") {
            moveTo(5f, 12.6f); lineTo(9.8f, 17.4f); lineTo(19f, 6.6f)
        }
    }
}
