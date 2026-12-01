package com.mediahub.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediahub.core.ui.MediaHubSectionHeader
import com.mediahub.core.ui.MediaHubStatus
import com.mediahub.core.ui.ThumbImageWithProgress
import com.mediahub.core.ui.nav.GlassBackdropRecorder
import com.mediahub.core.ui.nav.LiquidGlassNavBar
import com.mediahub.core.ui.nav.NAV_BAR_INSET_DP
import com.mediahub.core.ui.nav.NavBarItemSpec
import com.mediahub.core.ui.nav.glassBackdropSource
import com.mediahub.core.ui.theme.MediaHubSpacing
import com.mediahub.feature.server.ServerCard
import com.mediahub.model.HomeSectionIds
import com.mediahub.model.HomeSectionStyle
import com.mediahub.model.MediaServer
import com.mediahub.model.PlaybackProgress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeRoute(
    onOpenServer: (MediaServer) -> Unit,
    onRelogin: (MediaServer) -> Unit,
    onEditServer: (MediaServer) -> Unit,
    onAddServer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenItem: (PlaybackProgress) -> Unit,
    onOpenAllContinueWatching: (serverId: String, label: String) -> Unit = { _, _ -> },
    forceRestoreId: String? = null,
    onForceRestore: (String) -> Unit = { },
    viewModel: HomeViewModel = hiltViewModel(),
    appearance: HomeAppearanceViewModel = hiltViewModel(),
) {
    val servers by viewModel.servers.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val continueWatching by viewModel.visibleContinueWatching.collectAsStateWithLifecycle()
    val sourceOptions by viewModel.sourceOptions.collectAsStateWithLifecycle()
    val homeServerId by viewModel.homeServerId.collectAsStateWithLifecycle()
    val isTemporaryHome by viewModel.isTemporaryHome.collectAsStateWithLifecycle()
    val serversFailed by viewModel.serversFailed.collectAsStateWithLifecycle()
    val continueWatchingFailed by viewModel.continueWatchingFailed.collectAsStateWithLifecycle()
    val authStates by viewModel.authStates.collectAsStateWithLifecycle()
    val sectionStyles by appearance.sectionStyles.collectAsStateWithLifecycle()

    val currentForceRestore = forceRestoreId
    if (currentForceRestore != null) {
        LaunchedEffect(currentForceRestore) {
            viewModel.forceRestore(currentForceRestore)
            onForceRestore(currentForceRestore)
        }
    }

    HomeContent(
        servers = servers,
        loaded = loaded,
        continueWatching = continueWatching,
        needsRelogin = { server -> viewModel.needsRelogin(server, authStates[server.id]) },
        authState = { server -> authStates[server.id] },
        onOpenServer = onOpenServer,
        onRelogin = onRelogin,
        onEditServer = onEditServer,
        onLogout = { server -> viewModel.logout(server.id) },
        onAddServer = onAddServer,
        onOpenSettings = onOpenSettings,
        onOpenSearch = onOpenSearch,
        onOpenItem = onOpenItem,
        sectionStyles = sectionStyles,
        onCycleSectionStyle = appearance::cycleStyle,
        sourceOptions = sourceOptions,
        homeServerId = homeServerId,
        isTemporaryHome = isTemporaryHome,
        serversFailed = serversFailed,
        continueWatchingFailed = continueWatchingFailed,
        onSetAsHome = viewModel::setAsHome,
        onRestoreDefaultHome = viewModel::restoreDefaultHome,
        onOpenAllContinueWatching = onOpenAllContinueWatching,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    servers: List<MediaServer>,
    loaded: Boolean,
    continueWatching: List<PlaybackProgress>,
    needsRelogin: (MediaServer) -> Boolean,
    authState: (MediaServer) -> com.mediahub.provider.api.AuthSessionState?,
    onOpenServer: (MediaServer) -> Unit,
    onRelogin: (MediaServer) -> Unit,
    onEditServer: (MediaServer) -> Unit,
    onLogout: (MediaServer) -> Unit,
    onAddServer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenItem: (PlaybackProgress) -> Unit,
    sectionStyles: Map<String, HomeSectionStyle> = emptyMap(),
    onCycleSectionStyle: (String) -> Unit = {},
    sourceOptions: List<HomeSourceOption> = emptyList(),
    homeServerId: String? = null,
    isTemporaryHome: Boolean = false,
    serversFailed: Boolean = false,
    continueWatchingFailed: Boolean = false,
    onSetAsHome: (String) -> Unit = {},
    onRestoreDefaultHome: () -> Unit = {},
    onOpenAllContinueWatching: (serverId: String, label: String) -> Unit = { _, _ -> },
) {
    // 条目 29 收尾：API 31+ 用真背板模糊。首页列表的绘制被顺便录进 RenderNode，
    // 导航栏按两者在 root 的坐标差取「自己身后」那一块做模糊；低版本可选性为 false，保持仿制方案。
    val backdropRecorder = remember { GlassBackdropRecorder() }
    DisposableEffect(backdropRecorder) {
        onDispose { backdropRecorder.release() }
    }
    var contentOrigin by remember { mutableStateOf(Offset.Zero) }
    var navBarOrigin by remember { mutableStateOf(Offset.Zero) }
    val selectedSource = sourceOptions.firstOrNull { it.serverId == homeServerId }
    val showContinueWatching = servers.isNotEmpty() || continueWatching.isNotEmpty() || continueWatchingFailed

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text("MediaHub", style = MaterialTheme.typography.headlineSmall)
                },
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Default.Search, contentDescription = "搜索")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            // 条目 29：液态玻璃导航栏，选中态即菜单高亮（70）；放在 Scaffold 里让内容与 FAB 自动让位。
            LiquidGlassNavBar(
                items = homeNavItems,
                selectedId = HOME_NAV_ID,
                onSelect = { id ->
                    when (id) {
                        NAV_SEARCH_ID -> onOpenSearch()
                        NAV_SETTINGS_ID -> onOpenSettings()
                    }
                },
                iconOf = { item -> homeNavIcon(item.id) },
                modifier = Modifier
                    .onGloballyPositioned { navBarOrigin = it.positionInRoot() }
                    .padding(horizontal = NAV_BAR_INSET_DP.dp, vertical = 8.dp),
                backdrop = backdropRecorder,
                backdropOffset = contentOrigin - navBarOrigin,
            )
        },
        floatingActionButton = {
            androidx.compose.material3.FloatingActionButton(onClick = onAddServer) {
                Row(
                    modifier = Modifier.padding(horizontal = MediaHubSpacing.l),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "添加媒体库")
                    Text("添加媒体库")
                }
            }
        },
    ) { padding ->
        val continueStyle = sectionStyleOf(sectionStyles, HomeSectionIds.CONTINUE_WATCHING)
        val serverStyle = sectionStyleOf(sectionStyles, HomeSectionIds.SERVERS)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .onGloballyPositioned { contentOrigin = it.positionInRoot() }
                .glassBackdropSource(backdropRecorder),
            contentPadding = PaddingValues(
                start = MediaHubSpacing.l,
                top = MediaHubSpacing.l,
                end = MediaHubSpacing.l,
                // 100dp：给悬浮「添加媒体库」按钮留出不被最后一张卡片压住的空间。
                bottom = padding.calculateBottomPadding() + 100.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(MediaHubSpacing.m),
        ) {
            item(contentType = "intro") {
                Text(
                    "你的媒体，尽在一处",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showContinueWatching) {
                item(contentType = "continueHeader") {
                    MediaHubSectionHeader(
                        title = "继续观看",
                        subtitle = selectedSource?.let { "当前首页：${it.label}" }
                            ?: "从上次离开的地方继续",
                        modifier = Modifier.padding(top = MediaHubSpacing.m),
                        action = {
                            IconButton(onClick = { onCycleSectionStyle(HomeSectionIds.CONTINUE_WATCHING) }) {
                                Icon(
                                    Icons.Default.List,
                                    contentDescription = "切换继续观看卡片样式，当前${homeStyleLabel(continueStyle)}",
                                )
                            }
                            if (selectedSource != null) {
                                if (isTemporaryHome) {
                                    TextButton(onClick = onRestoreDefaultHome) {
                                        Text("恢复默认", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                TextButton(
                                    onClick = { onOpenAllContinueWatching(selectedSource.serverId, selectedSource.label) },
                                ) {
                                    Text("查看全部", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        },
                    )
                }
                if (sourceOptions.isNotEmpty()) {
                    item {
                        // 数据源选择器只显示线路名称（条目 144），点击即临时切换首页（条目 117）。
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(MediaHubSpacing.s)) {
                            items(sourceOptions, key = { it.serverId }) { option ->
                                FilterChip(
                                    selected = option.serverId == homeServerId,
                                    onClick = { onSetAsHome(option.serverId) },
                                    label = { Text(option.label) },
                                )
                            }
                        }
                    }
                }
                when {
                    continueWatchingFailed -> item {
                        MediaHubStatus(
                            title = "继续观看加载失败",
                            message = "媒体源分区不受影响，稍后重进首页会再次尝试。",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    continueWatching.isNotEmpty() -> {
                        if (continueStyle == HomeSectionStyle.ROW) {
                            item(contentType = "continueRows") {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    continueWatching.take(4).forEach { progress ->
                                        ContinueWatchingCard(
                                            progress = progress,
                                            lineName = continueWatchingLineName(servers, progress.serverId),
                                            onClick = { onOpenItem(progress) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        } else {
                            item(contentType = "continueCarousel") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(MediaHubSpacing.l)) {
                                    items(continueWatching, key = { "${it.serverId}/${it.itemId}" }) { progress ->
                                        ContinueWatchingCard(
                                            progress = progress,
                                            lineName = continueWatchingLineName(servers, progress.serverId),
                                            onClick = { onOpenItem(progress) },
                                            modifier = Modifier.width(continueCardWidthDp(continueStyle).dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    shouldShowNoPlayableResources(servers, continueWatching) -> item {
                        // 资源聚合空态（条目 148）：来源存在但没有可继续播放的内容。
                        MediaHubStatus(
                            title = NO_PLAYABLE_RESOURCES,
                            message = "换个媒体源，或先去媒体库挑一部开始播放。",
                            icon = Icons.Default.PlayArrow,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item(contentType = "serverHeader") {
                MediaHubSectionHeader(
                    title = "媒体源",
                    subtitle = if (servers.isEmpty()) "连接你的媒体世界" else "${servers.size} 个媒体源",
                    modifier = Modifier.padding(top = if (showContinueWatching) MediaHubSpacing.xl else MediaHubSpacing.l),
                    action = {
                        IconButton(onClick = { onCycleSectionStyle(HomeSectionIds.SERVERS) }) {
                            Icon(
                                Icons.Default.List,
                                contentDescription = "切换媒体源卡片样式，当前${homeStyleLabel(serverStyle)}",
                            )
                        }
                    },
                )
            }
            if (!loaded) {
                item(contentType = "status") {
                    MediaHubStatus(
                        title = "正在整理媒体库",
                        message = "片刻就好",
                        loading = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else if (serversFailed) {
                item {
                    MediaHubStatus(
                        title = "媒体源加载失败",
                        message = "继续观看分区不受影响，稍后重进首页会再次尝试。",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else if (servers.isEmpty()) {
                item(contentType = "status") {
                    MediaHubStatus(
                        title = "从添加媒体源开始",
                        message = "支持 Emby、Jellyfin、WebDAV 和本地存储。连接后，在这里统一浏览与播放。",
                        icon = Icons.Default.PlayArrow,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                items(servers, key = { it.id }, contentType = { "server" }) { server ->
                    ServerCard(
                        server = server,
                        onClick = {
                            if (needsRelogin(server)) onRelogin(server) else onOpenServer(server)
                        },
                        authState = authState(server),
                        onLogout = { onLogout(server) },
                        onEdit = { onEditServer(server) },
                        compact = serverStyle != HomeSectionStyle.CARD,
                        isHome = server.id == homeServerId,
                        onSetAsHome = if (server.id == homeServerId) {
                            null
                        } else {
                            ({ onSetAsHome(server.id) })
                        },
                    )
                }
            }

            if (!showContinueWatching) {
                item(contentType = "status") {
                    MediaHubStatus(
                        title = "准备好看点什么？",
                        message = "播放记录会出现在这里，随时继续。",
                        icon = Icons.Default.PlayArrow,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
/** 样式中文标签（用户口径），用于区块副标题。 */
internal fun homeStyleLabel(style: HomeSectionStyle): String = when (style) {
    HomeSectionStyle.CARD -> "大卡片"
    HomeSectionStyle.COMPACT -> "紧凑"
    HomeSectionStyle.ROW -> "列表"
}

// 底部导航（条目 29）：首页为当前页，搜索/设置是跳转项。
internal const val HOME_NAV_ID = "home"
internal const val NAV_SEARCH_ID = "search"
internal const val NAV_SETTINGS_ID = "settings"

private val homeNavItems = listOf(
    NavBarItemSpec(id = HOME_NAV_ID, label = "首页"),
    NavBarItemSpec(id = NAV_SEARCH_ID, label = "搜索"),
    NavBarItemSpec(id = NAV_SETTINGS_ID, label = "设置"),
)

private fun homeNavIcon(id: String) = when (id) {
    NAV_SEARCH_ID -> Icons.Default.Search
    NAV_SETTINGS_ID -> Icons.Default.Settings
    else -> Icons.Default.Home
}
