package com.heasafe.aura.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.heasafe.aura.ui.theme.AuraRadius
import com.heasafe.aura.ui.theme.LocalAuraGlass

/**
 * 行组体系：本应用的容器语言。
 *
 * 同类功能聚合进一个玻璃容器，行与行之间用发丝线分隔 —— 取代「每项一张独立卡片」。
 * 独立卡片会让同类信息在视觉上散开，且每张都重复圆角/描边/间距，塑料感正来自这种重复。
 */

/** 行组容器：一次玻璃 + 内部发丝分隔。 */
@Composable
fun RowGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .glassCard(AuraRadius.row)
    ) { content() }
}

/** 组内分隔线：左缩进对齐文字，不贯穿整行。 */
@Composable
fun RowDivider(startIndent: androidx.compose.ui.unit.Dp = 56.dp) {
    val g = LocalAuraGlass.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(g.hairline)
    )
}

/** 分组标题：页面级小标题，位于行组上方。 */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

/**
 * 标准行：图标块 + 标题 + 副标题 + 尾部控件。
 * [trailing] 传 null 时无尾部；有导航语义时传 ChevronRight。
 */
@Composable
fun AuraRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val g = LocalAuraGlass.current
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            // 图标块：淡色底 + 图标，比裸图标更有秩序，且保证不同图标视觉重量一致
            Box(
                Modifier
                    .size(32.dp)
                    .clip(AuraRadius.tile)
                    .background(iconTint.copy(alpha = if (g.isDark) 0.16f else 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

/** 站点行：首字母块 + 名称 + 域名 · 最近打开。与 AuraRow 同构，保证列表里只有一种行。 */
@Composable
fun SiteRowContent(
    title: String,
    host: String,
    meta: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    actions: @Composable () -> Unit = {}
) {
    val g = LocalAuraGlass.current
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 首字母块：站点图标统一为 36dp 方块 + 品牌蓝，取代原先的渐变方块（渐变是塑料感来源）
        Box(
            Modifier
                .size(36.dp)
                .clip(AuraRadius.tile)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = if (g.isDark) 0.20f else 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                title.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(1.dp))
            Text(
                "$host · $meta",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        actions()
    }
}

/** 空态：教用户下一步怎么做，而不是只说「什么都没有」。紧凑，不占据半屏。 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .glassCard(AuraRadius.row)
            .padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/**
 * 页面顶栏：小标签 + 右侧状态徽章，一行 44dp。
 *
 * 设计依据（ui-ux-pro-max → minimalism-and-swiss-style）：
 * "clear type hierarchy, essential elements only, no unnecessary decorations"。
 * 旧版用 32sp 大字标题占据顶部，既抢占首屏空间，又与列表行标题争视觉权重。
 * 现在页面名降为 17sp 标签，让主操作（搜索/添加框）与列表内容主导首屏。
 */
@Composable
fun PageHeader(
    title: String,
    status: String? = null,
    statusIcon: ImageVector? = null,
    statusTint: Color = com.heasafe.aura.ui.theme.AuraGreen,
    modifier: Modifier = Modifier
) {
    val g = LocalAuraGlass.current
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.weight(1f))
        if (status != null) {
            Row(
                Modifier
                    .clip(AuraRadius.pill)
                    .background(statusTint.copy(alpha = if (g.isDark) 0.16f else 0.12f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (statusIcon != null) {
                    Icon(
                        statusIcon, contentDescription = null,
                        tint = statusTint, modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(status, style = MaterialTheme.typography.labelMedium, color = statusTint)
            }
        }
    }
}

/** 竖向间距常量：统一节奏，避免各页面各写一套。 */
object AuraSpace {
    val page = 20.dp          // 页面左右边距
    val top = 16.dp           // 页面顶部（状态栏下）
    val bottom = 112.dp       // 页面底部（避开导航栏）
    val section = 24.dp       // 分组之间
    val tight = 10.dp         // 组内紧凑间距
}

/** 组间距辅助。 */
@Composable
fun SectionSpacer() = Spacer(Modifier.height(AuraSpace.section))

@Composable
fun TightSpacer() = Spacer(Modifier.height(AuraSpace.tight))
