package com.heasafe.aura.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.heasafe.aura.ui.components.AuraIcons
import com.heasafe.aura.ui.components.AuraRow
import com.heasafe.aura.ui.components.AuraSpace
import com.heasafe.aura.ui.components.GroupTitle
import com.heasafe.aura.ui.components.PageHeader
import com.heasafe.aura.ui.components.RowDivider
import com.heasafe.aura.ui.components.RowGroup
import com.heasafe.aura.ui.components.SectionSpacer
import com.heasafe.aura.ui.components.TightSpacer
import com.heasafe.aura.ui.theme.AuraGreen
import com.heasafe.aura.ui.theme.AuraTeal

/**
 * 防护页 —— 状态头 + 行组。
 *
 * 旧版把「状态摘要」「查看日志」「六项防护」拆成三张独立卡片，
 * 视觉上三块各自为政；现在聚合为：页头一行状态 + 一个「防护项」行组 + 一个「记录」行组。
 */
@Composable
fun ProtectionScreen(
    viewModel: AuraViewModel,
    onOpenLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val events by viewModel.securityLog.events.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AuraSpace.page, end = AuraSpace.page,
            top = AuraSpace.top, bottom = AuraSpace.bottom
        )
    ) {
        item {
            PageHeader(
                title = "防护",
                status = if (events.isEmpty()) "全部开启" else "已拦截 ${events.size} 次",
                statusIcon = AuraIcons.Check
            )
            TightSpacer()
        }

        item {
            GroupTitle("拦截项")
            RowGroup {
                PROTECTIONS.forEachIndexed { index, (title, desc) ->
                    if (index > 0) RowDivider()
                    AuraRow(
                        title = title,
                        subtitle = desc,
                        icon = PROTECTION_ICONS[index],
                        iconTint = AuraGreen
                    )
                }
            }
            SectionSpacer()
        }

        item {
            GroupTitle("记录")
            RowGroup {
                AuraRow(
                    title = "完整日志",
                    subtitle = if (events.isEmpty()) "本次会话暂无事件"
                    else "本次会话 ${events.size} 条 · 含历史记录",
                    icon = AuraIcons.List,
                    iconTint = AuraTeal,
                    onClick = onOpenLogs,
                    trailing = {
                        androidx.compose.material3.Icon(
                            AuraIcons.ChevronRight, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.height(18.dp)
                        )
                    }
                )
            }
        }

        if (events.isNotEmpty()) {
            item {
                SectionSpacer()
                GroupTitle("最近")
                RowGroup {
                    events.take(5).forEachIndexed { index, e ->
                        if (index > 0) RowDivider()
                        AuraRow(
                            title = e.detail,
                            icon = when (e.type) {
                                com.heasafe.aura.security.SecurityLog.Event.Type.TRACKER -> AuraIcons.Block
                                com.heasafe.aura.security.SecurityLog.Event.Type.BLOCKED_URL -> AuraIcons.Shield
                                else -> AuraIcons.Check
                            },
                            iconTint = when (e.type) {
                                com.heasafe.aura.security.SecurityLog.Event.Type.TRACKER ->
                                    MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }
            }
        }
    }
}

private val PROTECTIONS = listOf(
    "仅 HTTP / HTTPS" to "阻止 file、javascript、data 等协议",
    "本地与内网地址拦截" to "拒绝 localhost、环回与私有地址",
    "跟踪器与广告拦截" to "阻止广告网络与行为追踪脚本",
    "Cookie 与存储隔离" to "退出即清除，不保留登录态",
    "权限请求全部拒绝" to "摄像头、麦克风、定位与文件选择",
    "下载与弹窗拦截" to "阻止可疑文件与页面弹窗"
)

private val PROTECTION_ICONS = listOf(
    AuraIcons.Shield, AuraIcons.Block, AuraIcons.Block,
    AuraIcons.Check, AuraIcons.Shield, AuraIcons.Block
)
