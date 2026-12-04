package com.heasafe.aura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.heasafe.aura.data.SavedSite
import com.heasafe.aura.ui.components.AuraIcons
import com.heasafe.aura.ui.components.AuraSpace
import com.heasafe.aura.ui.components.EmptyState
import com.heasafe.aura.ui.components.PageHeader
import com.heasafe.aura.ui.components.RowDivider
import com.heasafe.aura.ui.components.RowGroup
import com.heasafe.aura.ui.components.SectionSpacer
import com.heasafe.aura.ui.components.SegmentedControl
import com.heasafe.aura.ui.components.SiteRowContent
import com.heasafe.aura.ui.components.TightSpacer
import com.heasafe.aura.ui.components.glassCard
import com.heasafe.aura.ui.theme.AuraGreen
import com.heasafe.aura.ui.theme.AuraRadius
import com.heasafe.aura.ui.theme.LocalAuraGlass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 空间页 —— 卡片目录。
 *
 * 布局契约（DESIGN.md FIRST VIEWPORT）：
 * 1. 大标题「空间」+ 一行防护状态（不再有独立状态卡）
 * 2. 搜索/添加框：全宽玻璃胶囊，主操作入口（不再有竞争注意力的 FAB）
 * 3. 一个行组容器承载全部站点，行间发丝线分隔（不再每站一张卡）
 * 4. 底部导航由 MainActivity 提供
 */
@Composable
fun LibraryScreen(
    sites: List<SavedSite>,
    viewModel: AuraViewModel,
    onOpen: (SavedSite) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SavedSite?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AuraSpace.page, end = AuraSpace.page,
            top = AuraSpace.top, bottom = AuraSpace.bottom
        )
    ) {
        item {
            PageHeader(
                title = "空间",
                status = if (sites.isEmpty()) "防护中" else "${sites.size} 个网站",
                statusIcon = AuraIcons.Check
            )
            TightSpacer()
            AddField(onClick = { showAddDialog = true })
            SectionSpacer()
        }

        if (sites.isEmpty()) {
            item {
                EmptyState(
                    icon = AuraIcons.Link,
                    title = "把常去的网站放进来",
                    body = "添加后会一直保留在这里，只有你手动删除才会消失。\n浏览时广告、跟踪与弹窗会被自动拦掉。"
                )
            }
        } else {
            item {
                RowGroup {
                    sites.forEachIndexed { index, site ->
                        if (index > 0) RowDivider()
                        SiteRow(
                            site = site,
                            onOpen = { onOpen(site) },
                            onFavorite = { viewModel.setFavorite(site, !site.favorite) },
                            onDelete = { pendingDelete = site },
                            onVideoMode = { mode -> viewModel.setVideoMode(site, mode) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddSiteDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { url -> viewModel.addSite(url); showAddDialog = false }
        )
    }

    pendingDelete?.let { site ->
        DeleteConfirmDialog(
            site = site,
            onDismiss = { pendingDelete = null },
            onConfirm = { viewModel.deleteSite(site); pendingDelete = null }
        )
    }
}

/** 添加入口：伪装成搜索框的胶囊按钮。这是本页唯一的主操作。 */
@Composable
private fun AddField(onClick: () -> Unit) {
    val g = LocalAuraGlass.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(AuraRadius.pill)
            .glassCard(AuraRadius.pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            AuraIcons.Plus, contentDescription = "添加网站",
            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.size(10.dp))
        Text(
            "添加网站",
            style = MaterialTheme.typography.bodyLarge,
            color = if (g.isDark) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 站点行：点按打开，长按展开视频模式。行尾只有「更多」一个入口，避免三个图标挤在行尾。 */
@Composable
private fun SiteRow(
    site: SavedSite,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
    onVideoMode: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val meta = remember(site.lastOpenedAt) {
        if (site.lastOpenedAt == 0L) "尚未打开"
        else SimpleDateFormat("M月d日", Locale.getDefault()).format(Date(site.lastOpenedAt))
    }

    Column {
        SiteRowContent(
            title = site.title,
            host = site.host,
            meta = meta,
            onClick = onOpen,
            actions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (site.favorite) {
                        Icon(
                            AuraIcons.Star, contentDescription = "已收藏",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                    }
                    // 44dp 触摸目标，图标 20dp
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .clickable { expanded = !expanded },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (expanded) AuraIcons.ChevronUp else AuraIcons.ChevronDown,
                            contentDescription = "更多操作",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        )

        if (expanded) {
            Column(Modifier.padding(start = 62.dp, end = 14.dp, bottom = 12.dp)) {
                Text(
                    "视频模式",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TightSpacer()
                SegmentedControl(
                    items = listOf("auto" to "自动", "short" to "短视频", "normal" to "普通视频"),
                    selected = site.videoMode,
                    onSelect = onVideoMode
                )
                TightSpacer()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionChip(
                        label = if (site.favorite) "取消收藏" else "收藏",
                        icon = AuraIcons.Star,
                        onClick = onFavorite
                    )
                    ActionChip(
                        label = "删除",
                        icon = AuraIcons.Trash,
                        tint = MaterialTheme.colorScheme.error,
                        onClick = onDelete
                    )
                }
            }
        }
    }
}

/** 行内次级操作：小胶囊。同一类操作全应用同一种形状。 */
@Composable
private fun ActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        Modifier
            .clip(AuraRadius.pill)
            .background(tint.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.size(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
private fun AddSiteDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加网站", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(
                    "输入网址，它会持久保存在你的空间里。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("example.com") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    leadingIcon = { Icon(AuraIcons.Link, null) },
                    shape = AuraRadius.row,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onAdd(text.trim()) }) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun DeleteConfirmDialog(site: SavedSite, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除「${site.title}」？", style = MaterialTheme.typography.titleLarge) },
        text = { Text("删除后可以随时重新添加。", style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
