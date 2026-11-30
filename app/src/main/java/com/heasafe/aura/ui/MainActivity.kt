package com.heasafe.aura.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.rememberHazeState
import com.heasafe.aura.ui.components.AuraIcons
import com.heasafe.aura.ui.components.LiquidPressSurface
import com.heasafe.aura.ui.components.hazeGlass
import com.heasafe.aura.ui.components.liquidGlass
import com.heasafe.aura.ui.theme.AuraTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AuraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // 主题在 AuraApp 内按设置切换；此处仅提供 Composition 根
            ThemedRoot(viewModel)
        }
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
    AuraTheme(darkTheme = dark) {
        AuraApp(viewModel, dark = dark)
    }
}

/** 氛围背景：浅色多色光斑 / 深色深空蓝紫，为玻璃提供可折射的底层。 */
private fun auraBackground(dark: Boolean): androidx.compose.ui.graphics.Brush =
    androidx.compose.ui.graphics.Brush.linearGradient(
        colors = if (dark) listOf(
            Color(0xFF0B1020), Color(0xFF131A35), Color(0xFF1A1640), Color(0xFF0D1428)
        ) else listOf(
            Color(0xFFE8F0FF), Color(0xFFF3ECFF), Color(0xFFFFEFE6), Color(0xFFE6F6F5)
        ),
        start = androidx.compose.ui.geometry.Offset(0f, 0f),
        end = androidx.compose.ui.geometry.Offset.Infinite
    )

@Composable
fun AuraApp(viewModel: AuraViewModel, dark: Boolean = isSystemInDarkTheme()) {
    val sites by viewModel.sites.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeSite by viewModel.activeSite.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var tab by remember { mutableStateOf(0) } // 0=空间 1=防护 2=设置
    var showLogs by remember { mutableStateOf(false) }
    val hazeState = rememberHazeState()

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    // 更新检查仅手动触发（设置页），避免启动即自动联网拉取的可疑 downloader 行为

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) { padding ->
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Box(Modifier.fillMaxSize().background(auraBackground(dark)).padding(padding)) {
            // 内容层作为 Haze 模糊源：功能层玻璃实时模糊其下方内容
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
                    tab == 0 -> LibraryScreen(
                        sites = sites,
                        viewModel = viewModel,
                        onOpen = { viewModel.openSite(it) }
                    )
                    tab == 1 -> ProtectionScreen(viewModel = viewModel, onOpenLogs = { showLogs = true })
                    else -> SettingsScreen(viewModel = viewModel, onOpenLogs = { showLogs = true })
                }
            }

            // 底部 Tab Bar（regular 液态玻璃：真实背景模糊；仅在非浏览页/非日志页显示）
            if (activeSite == null && !showLogs) {
                GlassTabBar(
                    current = tab,
                    onTab = { tab = it },
                    hazeState = hazeState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 40.dp, end = 40.dp, bottom = 20.dp)
                )
            }
        }
        }
    }

    // 更新提示弹窗
    update?.let { info ->
        AlertDialog(
            onDismissRequest = { viewModel.consumeUpdate() },
            title = { Text("发现新版本 ${info.version}", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        info.notes.ifBlank { "包含改进与修复。" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        // 只打开 HTTPS 发布页（网页），不直接跳转 .apk 下载，降低 downloader 启发式误报
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.pageUrl)))
                    } catch (_: Exception) { }
                    viewModel.consumeUpdate()
                }) { Text("前往发布页") }
            },
            dismissButton = { TextButton(onClick = { viewModel.consumeUpdate() }) { Text("稍后") } }
        )
    }
}

@Composable
private fun GlassTabBar(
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
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .hazeGlass(hazeState, RoundedCornerShape(32.dp))
    ) {
        val tabWidth = maxWidth / items.size
        // 选中指示器：弹簧滑动到当前 tab
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * current,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
            label = "tab-indicator"
        )
        // 液态水珠形变：切换瞬间横向拉伸再回弹（拉伸系数随滑动进度衰减）
        val stretch = remember { Animatable(1f) }
        LaunchedEffect(current) {
            stretch.snapTo(1.34f)
            stretch.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 210f))
        }
        // 玻璃胶囊高亮（水珠）
        Box(
            Modifier
                .offset(x = indicatorOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .padding(horizontal = 14.dp, vertical = 9.dp)
                .graphicsLayer {
                    scaleX = stretch.value
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { index, (icon, label) ->
                val selected = current == index
                val selectedColor = MaterialTheme.colorScheme.primary
                val idleColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
                val iconColor by animateColorAsState(
                    targetValue = if (selected) selectedColor else idleColor,
                    animationSpec = tween(220),
                    label = "icon-color"
                )
                val labelColor by animateColorAsState(
                    targetValue = if (selected) selectedColor else idleColor,
                    animationSpec = tween(220),
                    label = "label-color"
                )
                // 选中图标弹簧放大
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.14f else 1f,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = 520f),
                    label = "icon-scale"
                )
                Box(
                    Modifier
                        .width(tabWidth)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidPressSurface(onClick = { onTab(index) }, modifier = Modifier.fillMaxSize()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                icon, contentDescription = label, tint = iconColor,
                                modifier = Modifier.size(22.dp).scale(iconScale)
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                label, fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = labelColor
                            )
                        }
                    }
                }
            }
        }
    }
}
