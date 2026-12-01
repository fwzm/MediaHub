package com.mediahub.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediahub.core.ui.MediaHubCard
import com.mediahub.core.ui.MediaHubLabel
import com.mediahub.core.ui.MediaHubStatus
import com.mediahub.core.ui.MediaLogo
import com.mediahub.core.ui.PosterImage
import com.mediahub.core.ui.ThumbImage
import com.mediahub.core.ui.theme.MediaHubSpacing
import com.mediahub.provider.api.ProviderErrorText
import com.mediahub.model.MediaFilter
import com.mediahub.model.MediaFilterField
import com.mediahub.model.MediaItem
import com.mediahub.model.MediaLibrary
import com.mediahub.model.MediaSort
import com.mediahub.model.MediaSortField
import com.mediahub.model.MediaType
import com.mediahub.model.applyLibraryOrder
import kotlinx.coroutines.flow.distinctUntilChanged

/** 媒体库浏览（本地文件树真实可用；服务端媒体库待 Provider 接入）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryRoute(
    serverId: String,
    libraryId: String,
    name: String,
    onBack: () -> Unit,
    onOpenLibrary: (MediaLibrary) -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    /** 「我的收藏」入口（task-25 / A2）；null = 宿主未接线，不显示入口。 */
    onOpenFavorites: (() -> Unit)? = null,
    onReauthorizeDirectory: (() -> Unit)? = null,
    onOpenFileBrowser: (() -> Unit)? = null,
    reauthorizedSource: String? = null,
    onReauthorizationConsumed: () -> Unit = {},
    viewModel: LibraryViewModel = hiltViewModel(),
    appearance: LibraryAppearanceViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryOrder by appearance.libraryOrder.collectAsStateWithLifecycle()
    LaunchedEffect(reauthorizedSource) {
        if (reauthorizedSource == serverId) {
            viewModel.load()
            onReauthorizationConsumed()
        }
    }
    LibraryContent(
        state = state,
        fallbackName = name,
        onBack = onBack,
        onOpenLibrary = onOpenLibrary,
        onOpenItem = onOpenItem,
        onOpenFavorites = onOpenFavorites,
        onRefresh = viewModel::load,
        onLoadMore = viewModel::loadMore,
        onGoToParent = viewModel::goToParent,
        onOpenFolder = viewModel::openFolder,
        onSortSelected = viewModel::onSortSelected,
        onFilterSelected = viewModel::onFilterSelected,
        onReauthorizeDirectory = onReauthorizeDirectory,
        onOpenFileBrowser = onOpenFileBrowser,
        libraryOrder = libraryOrder,
        onMoveLibrary = appearance::move,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryContent(
    state: LibraryUiState,
    fallbackName: String,
    onBack: () -> Unit,
    onOpenLibrary: (MediaLibrary) -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    onOpenFavorites: (() -> Unit)?,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onGoToParent: () -> Unit,
    onOpenFolder: (MediaItem) -> Unit,
    onSortSelected: (MediaSort) -> Unit,
    onFilterSelected: (MediaFilter) -> Unit,
    onReauthorizeDirectory: (() -> Unit)? = null,
    onOpenFileBrowser: (() -> Unit)? = null,
    libraryOrder: List<String> = emptyList(),
    onMoveLibrary: (from: Int, to: Int, currentIds: List<String>) -> Unit = { _, _, _ -> },
) {
    var showSortSheet by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var viewMode by rememberSaveable { mutableStateOf(LibraryViewMode.STANDARD) }
    val landscapeWindow = LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val filterContent = state as? LibraryUiState.Content
    val sortEntryVisible = filterContent?.sortFields?.isNotEmpty() == true
    val filterEntryVisible = filterContent?.filterFields?.isNotEmpty() == true
    val filterActive = filterContent?.filter?.isDefault == false

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (val s = state) {
                            is LibraryUiState.Content -> s.libraryName
                            else -> fallbackName.ifBlank { "媒体库" }
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (onOpenFavorites != null) {
                        IconButton(onClick = onOpenFavorites) {
                            Icon(Icons.Default.Favorite, contentDescription = "我的收藏")
                        }
                    }
                    if (onOpenFileBrowser != null) {
                        IconButton(onClick = onOpenFileBrowser) {
                            Icon(Icons.Default.Folder, contentDescription = "文件浏览器")
                        }
                    }
                    IconButton(
                        onClick = {
                            viewMode = when (viewMode) {
                                LibraryViewMode.STANDARD -> LibraryViewMode.LARGE
                                LibraryViewMode.LARGE -> LibraryViewMode.LIST
                                LibraryViewMode.LIST -> LibraryViewMode.STANDARD
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (viewMode == LibraryViewMode.LIST) {
                                Icons.Default.GridView
                            } else {
                                Icons.Default.ViewList
                            },
                            contentDescription = when (viewMode) {
                                LibraryViewMode.STANDARD -> "切换到文件浏览器大图模式"
                                LibraryViewMode.LARGE -> "切换到文件浏览器列表模式"
                                LibraryViewMode.LIST -> "切换到标准网格"
                            },
                        )
                    }
                    if (filterEntryVisible) {
                        IconButton(onClick = { showFilterSheet = true }) {
                            Icon(
                                Icons.Default.FilterList,
                                contentDescription = if (filterActive) "筛选（已启用）" else "筛选",
                                tint = if (filterActive) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        }
                    }
                    if (sortEntryVisible) {
                        IconButton(onClick = { showSortSheet = true }) {
                            Icon(Icons.Default.Sort, contentDescription = "排序")
                        }
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        when (val s = state) {
            LibraryUiState.Loading -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                MediaHubStatus(title = "正在载入媒体库", loading = true)
            }

            is LibraryUiState.Libraries -> {
                if (s.libraries.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentAlignment = Alignment.Center,
                    ) {
                        MediaHubStatus(
                            title = "没有可用媒体库",
                            message = "连接的媒体源尚未提供可浏览的内容",
                            icon = Icons.Default.Movie,
                        )
                    }
                } else {
                    val ordered = applyLibraryOrder(s.libraries, libraryOrder) { it.id }
                    val orderedIds = ordered.map { it.id }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = MediaHubSpacing.l, vertical = MediaHubSpacing.m),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TagFolderBar(libraries = ordered)
                        ReorderableLibraryList(
                            libraries = ordered,
                            onOpen = onOpenLibrary,
                            onMove = { from, to -> onMoveLibrary(from, to, orderedIds) },
                        )
                    }
                }
            }

            is LibraryUiState.Error -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MediaHubStatus(
                        title = "媒体库暂时无法载入",
                        // 审计条目 83：按结构化错误码给出准确文案（403≠密码错误）；
                        // 本地目录授权失败保留其专属文案。
                        message = if (s.reauthorizeDirectory || s.errorCode == null) {
                            s.message
                        } else {
                            ProviderErrorText.fromCode(s.errorCode, s.httpStatus)
                        },
                        icon = Icons.Default.Refresh,
                        retryLabel = "重试",
                        onRetry = onRefresh,
                    )
                    if (s.reauthorizeDirectory && onReauthorizeDirectory != null) {
                        TextButton(onClick = onReauthorizeDirectory) { Text("重新授权目录") }
                    }
                }
            }

            is LibraryUiState.Content -> {
                if (s.items.isEmpty() && !s.isLoadingMore) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentAlignment = Alignment.Center,
                    ) {
                        MediaHubStatus(
                            title = "空目录",
                            message = "这里还没有可显示的内容",
                            icon = Icons.Default.Folder,
                        )
                    }
                } else {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize().padding(padding),
                    ) {
                        val columns = LibraryGridPolicy.columnsForWidth(maxWidth.value.toInt())
                        val gridState = rememberLazyGridState()
                        val currentContent by rememberUpdatedState(s)
                        LaunchedEffect(Unit) {
                            snapshotFlow {
                                val c = currentContent
                                val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow false
                                val totalItems = gridState.layoutInfo.totalItemsCount
                                lastVisible >= totalItems - 3 && c.hasMore && !c.isLoadingMore && c.loadMoreError == null
                            }.distinctUntilChanged().collect { shouldLoad ->
                                if (shouldLoad) onLoadMore()
                            }
                        }

                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(columns),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = MediaHubSpacing.l, vertical = MediaHubSpacing.m),
                            horizontalArrangement = Arrangement.spacedBy(MediaHubSpacing.m),
                            verticalArrangement = Arrangement.spacedBy(MediaHubSpacing.m),
                        ) {
                            if (s.canGoUp) {
                                item(span = { GridItemSpan(columns) }) {
                                    TextButton(onClick = onGoToParent, modifier = Modifier.fillMaxWidth()) {
                                        Text("⬆ 返回上级")
                                    }
                                }
                            }
                            if (shouldPreserveProviderOrder(s.sort)) {
                                gridItems(
                                    s.items,
                                    key = { it.id },
                                    span = { item ->
                                        GridItemSpan(if (item.type == MediaType.FOLDER) columns else 1)
                                    },
                                ) { item ->
                                    if (item.type == MediaType.FOLDER) {
                                        FolderRow(item = item, onClick = { onOpenFolder(item) })
                                    } else {
                                        PosterCell(
                                            item = item,
                                            mode = viewMode,
                                            landscapeWindow = landscapeWindow,
                                            onClick = { onLibraryItemClick(item, onOpenFolder, onOpenItem) },
                                        )
                                    }
                                }
                            } else {
                                val folders = s.items.filter { it.type == MediaType.FOLDER }
                                val mediaItems = s.items.filter { it.type != MediaType.FOLDER }
                                folders.forEach { folder ->
                                    item(span = { GridItemSpan(columns) }) {
                                        FolderRow(item = folder, onClick = { onOpenFolder(folder) })
                                    }
                                }
                                gridItems(mediaItems, key = { it.id }) { item ->
                                    PosterCell(
                                        item = item,
                                        mode = viewMode,
                                        landscapeWindow = landscapeWindow,
                                        onClick = { onLibraryItemClick(item, onOpenFolder, onOpenItem) },
                                    )
                                }
                            }
                            if (s.isLoadingMore) {
                                item(span = { GridItemSpan(columns) }) {
                                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(strokeWidth = 2.dp)
                                    }
                                }
                            }
                            if (s.loadMoreError != null) {
                                item(span = { GridItemSpan(columns) }) {
                                    MediaHubStatus(
                                        title = "更多内容载入失败",
                                        message = s.loadMoreError,
                                        modifier = Modifier.fillMaxWidth(),
                                        retryLabel = "加载更多",
                                        onRetry = onLoadMore,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val sortContent = state as? LibraryUiState.Content
    if (showSortSheet && sortContent != null) {
        ModalBottomSheet(onDismissRequest = { showSortSheet = false }) {
            SortSheetContent(
                current = sortContent.sort,
                fields = sortContent.sortFields,
                onSelected = onSortSelected,
            )
        }
    }

    if (showFilterSheet && filterContent != null) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            FilterSheetContent(
                current = filterContent.filter,
                fields = filterContent.filterFields,
                onSelected = onFilterSelected,
            )
        }
    }
}

/**
 * C2 排序展示策略：用户主动选择排序（非 SERVER_DEFAULT）后，Provider 返回顺序即权威顺序，
 * UI 不得按目录/媒体拆分重排（分组会覆盖服务端全局排序）；SERVER_DEFAULT 保留既有
 * "目录优先"策略。返回上级等导航控件固定顶部，不参与两种策略。
 */
internal fun shouldPreserveProviderOrder(sort: MediaSort): Boolean =
    sort.field != MediaSortField.SERVER_DEFAULT

/**
 * 年份草稿 → 新 [MediaFilter]；返回 null = 草稿未构成可提交的合法年份
 * （或与现值相同），不触发重载。空串 = 清除年份（恢复"全部"）。
 */
internal fun yearDraftToFilter(current: MediaFilter, draft: String): MediaFilter? = when {
    draft.isEmpty() -> if (current.year == null) null else current.copy(year = null)
    draft.length == 4 && draft.all(Char::isDigit) -> {
        // toIntOrNull：非法/越界四位数字（如 "0000" 违反 domain require(year>0)）不得炸 UI——
        // domain invariant 不放宽，非法草稿一律按 no-op 丢弃
        val year = draft.toIntOrNull()
        if (year == null || year <= 0 || year == current.year) null else current.copy(year = year)
    }
    else -> null
}

internal fun mediaTypeFilterLabel(value: MediaType?): String = when (value) {
    null -> "全部"
    MediaType.MOVIE -> "电影"
    MediaType.SERIES -> "剧集"
    MediaType.EPISODE -> "单集"
    else -> "全部"
}

internal fun playedFilterLabel(value: Boolean?): String = when (value) {
    null -> "全部"
    true -> "已看"
    false -> "未看"
}

internal fun favoriteFilterLabel(value: Boolean?): String = when (value) {
    null -> "全部"
    true -> "已收藏"
    false -> "未收藏"
}

/** 排序选项中文标签（用户口径）。 */
internal fun sortLabel(field: MediaSortField): String = when (field) {
    MediaSortField.SERVER_DEFAULT -> "默认"
    MediaSortField.DATE_ADDED -> "加入日期"
    MediaSortField.TITLE -> "标题"
    MediaSortField.COMMUNITY_RATING -> "公众评分"
    MediaSortField.CRITIC_RATING -> "影评人评分"
    MediaSortField.PRODUCTION_YEAR -> "出品年份"
    MediaSortField.PREMIERE_DATE -> "首映日期"
    MediaSortField.OFFICIAL_RATING -> "官方评级"
    MediaSortField.RUNTIME -> "播放时长"
    MediaSortField.BITRATE -> "比特率"
    MediaSortField.SIZE -> "大小"
    MediaSortField.RANDOM -> "随机"
}

@Composable
private fun SortSheetContent(
    current: MediaSort,
    fields: List<MediaSortField>,
    onSelected: (MediaSort) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
    ) {
        Text(
            "排序方式",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        fields.forEach { field ->
            // 无方向语义字段固定 ASC 方向值（引擎/Provider 会忽略 direction）
            SortOptionRow(
                label = sortLabel(field),
                selected = current.field == field,
                onClick = {
                    onSelected(
                        if (current.field == field && current.hasDirection) {
                            current
                        } else {
                            MediaSort(field)
                        }
                    )
                },
            )
        }

        // 升序 / 降序：仅对有方向语义的字段展示
        if (current.hasDirection) {
            Text(
                "方向",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            listOf(
                MediaHubSortDirectionOption("升序", com.mediahub.model.SortDirection.ASC),
                MediaHubSortDirectionOption("降序", com.mediahub.model.SortDirection.DESC),
            ).forEach { option ->
                SortOptionRow(
                    label = option.label,
                    selected = current.direction == option.direction,
                    onClick = { onSelected(MediaSort(current.field, option.direction)) },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private data class MediaHubSortDirectionOption(val label: String, val direction: com.mediahub.model.SortDirection)

@Composable
private fun SortOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun onLibraryItemClick(
    item: MediaItem,
    onOpenFolder: (MediaItem) -> Unit,
    onOpenItem: (MediaItem) -> Unit,
) {
    if (item.type.isContainer) {
        onOpenFolder(item)
    } else {
        onOpenItem(item)
    }
}

@Composable
private fun LibraryRow(library: MediaLibrary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    MediaHubCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = MediaHubSpacing.l, vertical = MediaHubSpacing.l),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MediaLogo(
                url = library.imageUrl,
                contentDescription = library.name,
                modifier = Modifier.size(LibraryLogoSize),
                fallbackIcon = libraryTypeIcon(library),
            )
            Text(
                library.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun libraryTypeIcon(library: MediaLibrary) = when (library.type) {
    com.mediahub.model.LibraryType.MOVIES -> Icons.Default.Movie
    com.mediahub.model.LibraryType.MUSIC -> Icons.Default.MusicNote
    else -> Icons.Default.Folder
}

/** 标签栏（条目 4）：与下方文件夹列表共用同一有序列表，拖动后自动同步。 */
@Composable
private fun TagFolderBar(libraries: List<MediaLibrary>) {
    if (libraries.size < 2) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        libraries.forEach { library ->
            MediaHubLabel(text = library.name)
        }
    }
}

/** 长按拖动排序（条目 4）：越过一个行高即与相邻项交换，顺序由调用方持久化。 */
@Composable
private fun ReorderableLibraryList(
    libraries: List<MediaLibrary>,
    onOpen: (MediaLibrary) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
) {
    val threshold = with(LocalDensity.current) { 48.dp.toPx() }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var accumulated by remember { mutableFloatStateOf(0f) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        libraries.forEach { library ->
            LibraryRow(
                library = library,
                onClick = { onOpen(library) },
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(library.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                draggedId = library.id
                                accumulated = 0f
                            },
                            onDragEnd = {
                                draggedId = null
                                accumulated = 0f
                            },
                            onDragCancel = {
                                draggedId = null
                                accumulated = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (draggedId != library.id) return@detectDragGesturesAfterLongPress
                                accumulated += dragAmount.y
                                val currentIndex = libraries.indexOfFirst { it.id == library.id }
                                if (currentIndex < 0) return@detectDragGesturesAfterLongPress
                                when {
                                    accumulated > threshold && currentIndex < libraries.lastIndex -> {
                                        accumulated = 0f
                                        onMove(currentIndex, currentIndex + 1)
                                    }
                                    accumulated < -threshold && currentIndex > 0 -> {
                                        accumulated = 0f
                                        onMove(currentIndex, currentIndex - 1)
                                    }
                                }
                            },
                        )
                    },
            )
        }
    }
}

/** 文件夹行（混排在海报墙网格中，占满整行）。 */
@Composable
private fun FolderRow(item: MediaItem, onClick: () -> Unit) {
    MediaHubCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Default.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                item.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 海报/缩略图单元格：
 * - 纵横比由 [artworkAspect] 决定（条目 13/14/17）；
 * - 标题允许换行（条目 110）；
 * - 列表模式改为左图右文的单行卡片（条目 108）。
 */
@Composable
private fun PosterCell(
    item: MediaItem,
    onClick: () -> Unit,
    mode: LibraryViewMode = LibraryViewMode.STANDARD,
    landscapeWindow: Boolean = false,
) {
    val aspect = artworkAspect(item, landscapeWindow)
    val maxLines = titleMaxLines(mode)
    if (mode == LibraryViewMode.LIST) {
        MediaHubCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = onClick,
            contentPadding = PaddingValues(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ArtworkFor(item = item, aspect = aspect, modifier = Modifier.width(96.dp))
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    } else {
        MediaHubCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = onClick,
            contentPadding = PaddingValues(bottom = 10.dp),
        ) {
            Column {
                ArtworkFor(item = item, aspect = aspect, modifier = Modifier.fillMaxWidth())
                Text(
                    item.title,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp).padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun ArtworkFor(item: MediaItem, aspect: Float, modifier: Modifier) {
    if (item.type == MediaType.EPISODE || item.type == MediaType.VIDEO) {
        ThumbImage(
            url = item.posterUrl,
            contentDescription = item.title,
            modifier = modifier,
        )
    } else {
        PosterImage(
            url = item.posterUrl ?: item.backdropUrl,
            contentDescription = item.title,
            modifier = modifier,
            aspectRatio = aspect,
        )
    }
}

/** 筛选面板（1D）：类型/年份/已看/收藏；全部字段 tri-state 首项"全部"；年份数字输入带草稿语义。 */
@Composable
private fun FilterSheetContent(
    current: MediaFilter,
    fields: List<MediaFilterField>,
    onSelected: (MediaFilter) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("筛选", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (!current.isDefault) {
                TextButton(onClick = { onSelected(MediaFilter()) }) { Text("清除全部") }
            }
        }

        if (MediaFilterField.MEDIA_TYPE in fields) {
            SheetSectionLabel("类型")
            listOf<MediaType?>(null, MediaType.MOVIE, MediaType.SERIES, MediaType.EPISODE).forEach { value ->
                FilterOptionRow(
                    label = mediaTypeFilterLabel(value),
                    selected = current.mediaType == value,
                    onClick = { onSelected(current.copy(mediaType = value)) },
                )
            }
        }

        if (MediaFilterField.YEAR in fields) {
            SheetSectionLabel("年份")
            // 外部变化（清除全部/导航重置）时草稿同步
            var yearDraft by remember(current.year) { mutableStateOf(current.year?.toString() ?: "") }
            OutlinedTextField(
                value = yearDraft,
                onValueChange = { raw ->
                    val sanitized = raw.filter(Char::isDigit).take(4)
                    yearDraft = sanitized
                    // 只有空串（清除）或恰好四位合法年份才提交；中间态只留草稿不发请求
                    yearDraftToFilter(current, sanitized)?.let(onSelected)
                },
                label = { Text("如 2024，留空 = 全部") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
        }

        if (MediaFilterField.PLAYED in fields) {
            SheetSectionLabel("已看状态")
            listOf<Boolean?>(null, true, false).forEach { value ->
                FilterOptionRow(
                    label = playedFilterLabel(value),
                    selected = current.played == value,
                    onClick = { onSelected(current.copy(played = value)) },
                )
            }
        }

        if (MediaFilterField.FAVORITE in fields) {
            SheetSectionLabel("收藏")
            listOf<Boolean?>(null, true, false).forEach { value ->
                FilterOptionRow(
                    label = favoriteFilterLabel(value),
                    selected = current.favorite == value,
                    onClick = { onSelected(current.copy(favorite = value)) },
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SheetSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun FilterOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
