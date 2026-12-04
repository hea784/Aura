package com.heasafe.aura.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.rememberHazeState
import com.heasafe.aura.ui.components.AuraIcons
import com.heasafe.aura.ui.components.hazeGlass
import com.heasafe.aura.ui.theme.AuraRadius
import com.heasafe.aura.ui.theme.AuraTheme
import com.heasafe.aura.ui.theme.LocalAuraGlass

class MainActivity : ComponentActivity() {
    private val viewModel: AuraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ThemedRoot(viewModel) }
    }
}

@Composable
private fun ThemedRoot(viewModel: AuraViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.themeMode) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }
    AuraTheme(darkTheme = dark) { AuraApp(viewModel) }
}

@Composable
fun AuraApp(viewModel: AuraViewModel) {
    val sites by viewModel.sites.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeSite by viewModel.activeSite.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val glass = LocalAuraGlass.current

    var tab by remember { mutableStateOf(0) } // 0=空间 1=防护 2=设置
    var showLogs by remember { mutableStateOf(false) }
    val hazeState = rememberHazeState()

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // 纯色底：玻璃需要的是稳定底层才能折射出层次，多色渐变会让玻璃发灰发塑料
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            // 内容层作为 Haze 模糊源：导航栏玻璃实时模糊其下方内容
            Box(Modifier.fillMaxSize().haze(hazeState)) {
                when {
                    showLogs -> LogsScreen(viewModel = viewModel, onBack = { showLogs = false })
                    activeSite != null -> {
                        val site = activeSite!!
                        BrowseScreen(
                            url = site.url,
                            siteTitle = site.title,
                            initialMode = site.videoMode,
                            viewModel = viewModel,
                            onClose = { viewModel.closeSite() }
                        )
                    }
                    tab == 0 -> LibraryScreen(sites = sites, viewModel = viewModel, onOpen = { viewModel.openSite(it) })
                    tab == 1 -> ProtectionScreen(viewModel = viewModel, onOpenLogs = { showLogs = true })
                    else -> SettingsScreen(viewModel = viewModel, onOpenLogs = { showLogs = true })
                }
            }

            // 底部导航：Material 3 navigation bar 语义 + 玻璃材质
            if (activeSite == null && !showLogs) {
                AuraNavBar(
                    current = tab,
                    onTab = { tab = it },
                    hazeState = hazeState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 20.dp)
                )
            }
        }
    }

    update?.let { info ->
        AlertDialog(
            onDismissRequest = { viewModel.consumeUpdate() },
            title = { Text("发现新版本 ${info.version}", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    info.notes.ifBlank { "包含改进与修复。" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        // 只打开 HTTPS 发布页（网页），不直接跳转 .apk 下载
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.pageUrl)))
                    } catch (_: Exception) { }
                    viewModel.consumeUpdate()
                }) { Text("前往发布页") }
            },
            dismissButton = { TextButton(onClick = { viewModel.consumeUpdate() }) { Text("稍后") } }
        )
    }
}

/**
 * 底部导航栏：三个目的地。
 * 选中态用「指示胶囊 + 图标放大 + 主色」三重表达，旧版只有淡蓝底，辨识度不足。
 */
@Composable
private fun AuraNavBar(
    current: Int,
    onTab: (Int) -> Unit,
    hazeState: dev.chrisbanes.haze.HazeState,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        AuraIcons.Grid to "空间",
        AuraIcons.Shield to "防护",
        AuraIcons.Gear to "设置"
    )
    val glass = LocalAuraGlass.current

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .hazeGlass(hazeState, AuraRadius.pill)
    ) {
        val tabWidth = maxWidth / items.size
        val indicatorOffset by androidx.compose.animation.core.animateDpAsState(
            targetValue = tabWidth * current,
            animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
            label = "nav-indicator"
        )

        // 选中指示：玻璃内的实色胶囊，清晰标示当前位置
        // 浅色下玻璃本身偏白，淡蓝底几乎看不见 → 用更高不透明度 + 描边
        Box(
            Modifier
                .offset(x = indicatorOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .clip(AuraRadius.pill)
                .background(
                    MaterialTheme.colorScheme.primary.copy(
                        alpha = if (glass.isDark) 0.24f else 0.16f
                    )
                )
                .border(
                    0.5.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = if (glass.isDark) 0.32f else 0.24f),
                    AuraRadius.pill
                )
        )

        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { index, (icon, label) ->
                val selected = current == index
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 1f,
                    animationSpec = tween(200),
                    label = "nav-icon-scale"
                )
                val tint = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant

                Box(
                    Modifier
                        .width(tabWidth)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onTab(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            icon, contentDescription = label, tint = tint,
                            modifier = Modifier.size(21.dp).scale(scale)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = tint
                        )
                    }
                }
            }
        }
    }
}
