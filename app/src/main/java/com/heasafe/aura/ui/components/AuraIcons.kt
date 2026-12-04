package com.heasafe.aura.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 图标集：统一来自 Material Icons Outlined（真实图标库，形状经专业设计）。
 *
 * 旧实现是手写贝塞尔曲线的自绘细线图标：小尺寸下线条发虚、比例不准，
 * 是界面显得像 demo 的主因。Outlined 变体的观感接近 SF Symbols regular，
 * 与 Liquid Glass 的轻量气质一致，且全套图标共享同一套网格与笔画规范。
 */
object AuraIcons {
    val Grid: ImageVector get() = Icons.Outlined.GridView
    val Shield: ImageVector get() = Icons.Outlined.Shield
    val Gear: ImageVector get() = Icons.Outlined.Tune
    val ChevronLeft: ImageVector get() = Icons.Outlined.ChevronLeft
    val ChevronRight: ImageVector get() = Icons.Outlined.ChevronRight
    val ChevronUp: ImageVector get() = Icons.Outlined.ExpandLess
    val ChevronDown: ImageVector get() = Icons.Outlined.ExpandMore
    val Plus: ImageVector get() = Icons.Outlined.Add
    val Star: ImageVector get() = Icons.Outlined.Star
    val StarOutline: ImageVector get() = Icons.Outlined.StarBorder
    val Trash: ImageVector get() = Icons.Outlined.DeleteOutline
    val List: ImageVector get() = Icons.Outlined.ViewList
    val Refresh: ImageVector get() = Icons.Outlined.Refresh
    val Sparkles: ImageVector get() = Icons.Outlined.AutoAwesome
    val Close: ImageVector get() = Icons.Outlined.Close
    val Video: ImageVector get() = Icons.Outlined.Videocam
    val Block: ImageVector get() = Icons.Outlined.Block
    val Link: ImageVector get() = Icons.Outlined.Link
    val Check: ImageVector get() = Icons.Outlined.Check
}
