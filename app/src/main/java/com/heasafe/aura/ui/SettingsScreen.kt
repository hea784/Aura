package com.heasafe.aura.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.heasafe.aura.BuildConfig
import com.heasafe.aura.data.SettingsKeys
import com.heasafe.aura.ui.components.AuraIcons
import com.heasafe.aura.ui.components.AuraRow
import com.heasafe.aura.ui.components.AuraSpace
import com.heasafe.aura.ui.components.AuraSwitch
import com.heasafe.aura.ui.components.GroupTitle
import com.heasafe.aura.ui.components.PageHeader
import com.heasafe.aura.ui.components.RowDivider
import com.heasafe.aura.ui.components.RowGroup
import com.heasafe.aura.ui.components.SectionSpacer
import com.heasafe.aura.ui.components.TightSpacer
import com.heasafe.aura.ui.components.SegmentedControl
import com.heasafe.aura.ui.theme.AuraRadius
import com.heasafe.aura.ui.theme.AuraTeal

/**
 * 设置页 —— 分组行组。
 *
 * 旧版每组一张白卡、每行图标尺寸不一、开关行与导航行形态不同。
 * 现在：每组一个行组容器；所有行同一形态（图标块 + 标题 + 副标题 + 尾部控件），
 * 开关行与导航行只靠尾部控件区分。
 */
@Composable
fun SettingsScreen(
    viewModel: AuraViewModel,
    onOpenLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var subUrl by remember { mutableStateOf("") }
    var showSubDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AuraSpace.page, end = AuraSpace.page,
            top = AuraSpace.top, bottom = AuraSpace.bottom
        )
    ) {
        item {
            PageHeader(
                title = "设置",
                status = "v${BuildConfig.VERSION_NAME}"
            )
            TightSpacer()
        }

        item {
            GroupTitle("隐私与安全")
            RowGroup {
                AuraRow(
                    title = "仅 HTTPS",
                    subtitle = "拦截明文 http 请求，强制加密连接",
                    icon = AuraIcons.Shield,
                    trailing = {
                        AuraSwitch(
                            checked = settings.strictHttps,
                            onCheckedChange = { viewModel.setSetting(SettingsKeys.STRICT_HTTPS, it) }
                        )
                    }
                )
                RowDivider()
                AuraRow(
                    title = "防指纹跟踪",
                    subtitle = "收敛硬件 / Canvas / WebGL 指纹，降低可识别性",
                    icon = AuraIcons.Block,
                    trailing = {
                        AuraSwitch(
                            checked = settings.antiFingerprint,
                            onCheckedChange = { viewModel.setSetting(SettingsKeys.ANTI_FP, it) }
                        )
                    }
                )
            }
            SectionSpacer()
        }

        item {
            GroupTitle("外观")
            RowGroup {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(
                        "主题",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(10.dp))
                    SegmentedControl(
                        items = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色"),
                        selected = settings.themeMode,
                        onSelect = { viewModel.setThemeMode(it) }
                    )
                }
            }
            SectionSpacer()
        }

        item {
            GroupTitle("浏览")
            RowGroup {
                AuraRow(
                    title = "画质增强",
                    subtitle = "提升对比度、饱和度与清晰度",
                    icon = AuraIcons.Sparkles,
                    trailing = {
                        AuraSwitch(
                            checked = settings.enhance,
                            onCheckedChange = { viewModel.setSetting(SettingsKeys.ENHANCE, it) }
                        )
                    }
                )
                RowDivider()
                AuraRow(
                    title = "自动隐藏工具栏",
                    subtitle = "向下滚动时收起顶部工具层，向上滚动恢复",
                    icon = AuraIcons.ChevronUp,
                    trailing = {
                        AuraSwitch(
                            checked = settings.autoHideChrome,
                            onCheckedChange = { viewModel.setSetting(SettingsKeys.AUTO_HIDE, it) }
                        )
                    }
                )
            }
            SectionSpacer()
        }

        item {
            GroupTitle("通用")
            RowGroup {
                AuraRow(
                    title = "检查更新",
                    subtitle = "当前版本 ${BuildConfig.VERSION_NAME}",
                    icon = AuraIcons.Refresh,
                    onClick = { viewModel.checkUpdate(manual = true) },
                    trailing = { Chevron() }
                )
                RowDivider()
                AuraRow(
                    title = "安全日志",
                    subtitle = "拦截与防护事件记录",
                    icon = AuraIcons.List,
                    iconTint = AuraTeal,
                    onClick = onOpenLogs,
                    trailing = { Chevron() }
                )
                RowDivider()
                AuraRow(
                    title = "广告位订阅",
                    subtitle = "导入 CSS 选择器规则（仅 https）",
                    icon = AuraIcons.Block,
                    onClick = { showSubDialog = true },
                    trailing = { Chevron() }
                )
            }
            SectionSpacer()
        }

        item {
            GroupTitle("关于")
            RowGroup {
                AuraRow(
                    title = "Aura ${BuildConfig.VERSION_NAME}",
                    subtitle = "以隐私为先的上网空间。网站添加后一直保留，只有手动删除才会消失。所有安全策略在本地执行，无网络上报。"
                )
            }
        }
    }

    if (showSubDialog) {
        SubscriptionDialog(
            url = subUrl,
            onUrl = { subUrl = it },
            onImport = {
                val target = subUrl.trim()
                showSubDialog = false
                if (target.isNotEmpty()) viewModel.importAdSubscription(target)
            },
            onDismiss = { showSubDialog = false }
        )
    }
}

@Composable
private fun Chevron() {
    Icon(
        AuraIcons.ChevronRight, contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.height(18.dp)
    )
}

@Composable
private fun SubscriptionDialog(
    url: String,
    onUrl: (String) -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("广告位订阅", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(
                    "粘贴 gkd 式 CSS 选择器订阅地址（仅 https），导入后页面内广告位将被隐藏。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = url, onValueChange = onUrl,
                    placeholder = { Text("https://example.com/ads.txt") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = AuraRadius.row,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { TextButton(onClick = onImport) { Text("导入") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
