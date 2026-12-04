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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.heasafe.aura.data.LogEntry
import com.heasafe.aura.ui.components.AuraIcons
import com.heasafe.aura.ui.components.AuraSpace
import com.heasafe.aura.ui.components.RowDivider
import com.heasafe.aura.ui.components.RowGroup
import com.heasafe.aura.ui.components.SectionSpacer
import com.heasafe.aura.ui.theme.AuraRadius
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 日志页 —— 顶部栏 + 过滤胶囊 + 行组。
 * 条目按类型着色（拦截=猩红、跟踪=琥珀、更新=钴蓝），其余保持中性。
 */
@Composable
fun LogsScreen(viewModel: AuraViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    // remember 固定 Flow 实例：每次重组新建 Flow 会反复取消/重启收集、重复查询
    val entries by remember { viewModel.logs() }.collectAsStateWithLifecycle(initialValue = emptyList())
    var filter by remember { mutableStateOf("all") }

    val filtered = when (filter) {
        "block" -> entries.filter { it.type == "BLOCKED_URL" || it.type == "DOWNLOAD" }
        "tracker" -> entries.filter { it.type == "TRACKER" }
        "update" -> entries.filter { it.type == "UPDATE" }
        "other" -> entries.filter {
            it.type != "BLOCKED_URL" && it.type != "DOWNLOAD" && it.type != "TRACKER" && it.type != "UPDATE"
        }
        else -> entries
    }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = AuraSpace.top),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(AuraIcons.ChevronLeft, contentDescription = "返回")
            }
            Text(
                "日志",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { viewModel.clearLogs() }) {
                Icon(
                    AuraIcons.Trash, contentDescription = "清空日志",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // 过滤胶囊：与全应用胶囊词汇一致
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AuraSpace.page),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("all" to "全部", "block" to "拦截", "tracker" to "跟踪", "update" to "更新", "other" to "其他")
                .forEach { (key, label) ->
                    val selected = filter == key
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(AuraRadius.pill)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { filter = key }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
        }

        SectionSpacer()

        if (filtered.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "暂无日志",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "浏览网站时的拦截与防护事件会记录在这里。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AuraSpace.page, end = AuraSpace.page, bottom = AuraSpace.bottom
                )
            ) {
                item {
                    RowGroup {
                        filtered.forEachIndexed { index, e ->
                            if (index > 0) RowDivider()
                            LogRow(e)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogRow(entry: LogEntry) {
    val time = remember(entry.time) {
        SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(entry.time))
    }
    val (tag, color) = when (entry.type) {
        "BLOCKED_URL" -> "拦截" to MaterialTheme.colorScheme.error
        "DOWNLOAD" -> "下载" to MaterialTheme.colorScheme.error
        "TRACKER" -> "跟踪" to com.heasafe.aura.ui.theme.AuraOrange
        "PERMISSION" -> "权限" to MaterialTheme.colorScheme.tertiary
        "UPDATE" -> "更新" to MaterialTheme.colorScheme.primary
        else -> "事件" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier
                .width(40.dp)
                .clip(AuraRadius.tile)
                .background(color.copy(alpha = 0.12f))
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(tag, style = MaterialTheme.typography.labelSmall, color = color)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                time,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
