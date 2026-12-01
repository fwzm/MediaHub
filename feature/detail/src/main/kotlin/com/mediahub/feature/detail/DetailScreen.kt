package com.mediahub.feature.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.mediahub.core.ui.BackdropImage
import com.mediahub.core.ui.MediaHubStatus
import com.mediahub.core.ui.PosterImage
import com.mediahub.core.ui.ThumbImage
import com.mediahub.feature.detail.match.ManualMatchBadgeViewModel
import com.mediahub.feature.detail.match.ManualMatchedBanner
import com.mediahub.feature.detail.source.shouldShowSourceSelector
import com.mediahub.feature.detail.source.sourceRows
import com.mediahub.feature.detail.source.truncationMessage
import com.mediahub.feature.detail.version.VersionSelector
import com.mediahub.model.MediaDetail
import com.mediahub.model.MediaItem
import com.mediahub.model.MediaType
import com.mediahub.model.PlaybackLaunchSnapshot
import com.mediahub.model.PlaybackProgress
import dagger.hilt.internal.GeneratedComponentManager
import kotlin.math.roundToInt

/**
 * 详情页（Phase 1B-3.1）：backdrop + 海报 + 元信息 + 简介 + 播放入口 + 演员/导演 + 制作公司。
 * 对 SERIES 类型额外展示季/集选择器（复用 browse 链，不用专用 getSeasons/getEpisodes）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailRoute(
    title: String,
    onBack: () -> Unit,
    onPlay: (serverId: String, itemId: String, snapshot: PlaybackLaunchSnapshot) -> Unit,
    onOpenItem: ((MediaItem) -> Unit)? = null,
    onSwitchSource: ((serverId: String, itemId: String, title: String) -> Unit)? = null,
    // 条目 129/133：手动匹配独立页面入口；为 null 时不显示按钮（不改变既有调用方）。
    onOpenManualMatch: ((serverId: String, itemId: String) -> Unit)? = null,
    viewModel: DetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val seriesState by viewModel.seriesState.collectAsStateWithLifecycle()
    val sourceState by viewModel.sourceState.collectAsStateWithLifecycle()
    val favoriteState by viewModel.favoriteState.collectAsStateWithLifecycle()
    val traktState by viewModel.traktState.collectAsStateWithLifecycle()
    val trackPreferences by viewModel.trackLanguagePreferences.collectAsStateWithLifecycle()
    var showTrackPreferences by remember { mutableStateOf(false) }
    val localProgress by viewModel.localProgress.collectAsStateWithLifecycle()
    val selectedVersionId by viewModel.selectedVersionId.collectAsStateWithLifecycle()

    // 条目 72：从播放器返回、页面重新可见时刷新本地续播进度。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshLocalProgress()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val displayTitle = (state as? DetailUiState.Content)?.detail?.item?.title ?: title
                    Text(
                        displayTitle,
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
                    if (onOpenManualMatch != null) {
                        IconButton(onClick = { onOpenManualMatch.invoke(viewModel.serverId, viewModel.itemId) }) {
                            Icon(Icons.Default.Search, contentDescription = "手动匹配")
                        }
                    }
                    // 音轨/字幕语言偏好（清单 6）：详情页入口，选择持久化到 DataStore
                    IconButton(onClick = { showTrackPreferences = true }) {
                        Icon(
                            Icons.Default.Language,
                            contentDescription = stringResource(R.string.detail_track_preferences_action),
                        )
                    }
                    val favorite = favoriteState
                    if (favorite != null) {
                        IconButton(
                            onClick = viewModel::toggleFavorite,
                            enabled = !favorite.isUpdating,
                        ) {
                            Icon(
                                imageVector = if (favorite.isFavorite) {
                                    Icons.Default.Favorite
                                } else {
                                    Icons.Default.FavoriteBorder
                                },
                                contentDescription = stringResource(
                                    if (favorite.isFavorite) {
                                        R.string.detail_action_unfavorite
                                    } else {
                                        R.string.detail_action_favorite
                                    },
                                ),
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        when (val s = state) {
            DetailUiState.Loading -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { MediaHubStatus(title = "正在载入详情", loading = true) }

            is DetailUiState.Error -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                MediaHubStatus(
                    title = "详情暂时无法载入",
                    message = s.message,
                    icon = Icons.Default.Refresh,
                    retryLabel = "重试",
                    onRetry = viewModel::load,
                )
            }

            is DetailUiState.Content -> Column(
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                // 收藏失败只降级为可读提示：已展示的详情与收藏状态都不翻转
                favoriteState?.error?.let { message ->
                    Text(
                        text = message,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                DetailBody(
                    detail = s.detail,
                    seriesState = seriesState,
                    modifier = Modifier.fillMaxSize().weight(1f, fill = true),
                    onPlay = { item ->
                        onPlay(
                            viewModel.serverId,
                            viewModel.itemId,
                            viewModel.launchSnapshot(item),
                        )
                    },
                    onSelectSeason = viewModel::selectSeason,
                    onRetryEpisodes = viewModel::retryEpisodes,
                    onOpenItem = onOpenItem,
                    sourceState = sourceState,
                    onSwitchSource = onSwitchSource,
                    traktState = traktState,
                    onToggleTrakt = viewModel::toggleTraktWatchlist,
                    localProgress = localProgress,
                    selectedVersionId = selectedVersionId,
                    onSelectVersion = viewModel::selectVersion,
                )
            }
        }
    }

    if (showTrackPreferences) {
        TrackLanguagePreferencesDialog(
            preferences = trackPreferences ?: TrackLanguagePreferences(),
            onDismiss = { showTrackPreferences = false },
            onSelectAudio = viewModel::updatePreferredAudioLanguage,
            onSelectSubtitle = viewModel::updatePreferredSubtitleLanguage,
        )
    }
}

/** 详情页可选语言；tag = null 表示"跟随系统"（音频）/ "不自动开启"（字幕）。 */
private data class TrackLanguageOption(val tag: String?, val labelRes: Int)

private val TRACK_LANGUAGE_OPTIONS = listOf(
    TrackLanguageOption("zh", R.string.detail_language_chinese),
    TrackLanguageOption("en", R.string.detail_language_english),
    TrackLanguageOption("ja", R.string.detail_language_japanese),
    TrackLanguageOption("ko", R.string.detail_language_korean),
)

@Composable
private fun TrackLanguagePreferencesDialog(
    preferences: TrackLanguagePreferences,
    onDismiss: () -> Unit,
    onSelectAudio: (String?) -> Unit,
    onSelectSubtitle: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.detail_track_preferences_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.detail_preferred_audio_language),
                    style = MaterialTheme.typography.titleSmall,
                )
                TrackLanguageChoice(
                    label = stringResource(R.string.detail_language_follow_system),
                    selected = preferences.preferredAudioLanguage == null,
                    onClick = { onSelectAudio(null) },
                )
                TRACK_LANGUAGE_OPTIONS.forEach { option ->
                    TrackLanguageChoice(
                        label = stringResource(option.labelRes),
                        selected = preferences.preferredAudioLanguage == option.tag,
                        onClick = { onSelectAudio(option.tag) },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.detail_preferred_subtitle_language),
                    style = MaterialTheme.typography.titleSmall,
                )
                TrackLanguageChoice(
                    label = stringResource(R.string.detail_subtitle_auto_off),
                    selected = preferences.preferredSubtitleLanguage == null,
                    onClick = { onSelectSubtitle(null) },
                )
                TRACK_LANGUAGE_OPTIONS.forEach { option ->
                    TrackLanguageChoice(
                        label = stringResource(option.labelRes),
                        selected = preferences.preferredSubtitleLanguage == option.tag,
                        onClick = { onSelectSubtitle(option.tag) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.detail_track_preferences_done))
            }
        },
    )
}

@Composable
private fun TrackLanguageChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

/** 条目 142：播出日期（本地时区，yyyy-MM-dd）。 */
private fun formatEpisodeAirDate(epochMs: Long): String {
    val date = java.time.Instant.ofEpochMilli(epochMs)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalDate()
    return java.lang.String.format(
        java.util.Locale.ROOT,
        "%04d-%02d-%02d",
        date.year,
        date.monthValue,
        date.dayOfMonth,
    )
}

@Composable
fun DetailBody(
    detail: MediaDetail,
    seriesState: SeriesBrowseState,
    modifier: Modifier = Modifier,
    onPlay: (MediaItem) -> Unit,
    onSelectSeason: (String) -> Unit = {},
    onRetryEpisodes: () -> Unit = {},
    onOpenItem: ((MediaItem) -> Unit)? = null,
    sourceState: SourceResolutionState = SourceResolutionState.Idle,
    onSwitchSource: ((serverId: String, itemId: String, title: String) -> Unit)? = null,
    traktState: TraktWatchlistUiState? = null,
    onToggleTrakt: () -> Unit = {},
    /** 条目 72：本地快照续播进度（已缓存 / 本地内容没有远端进度可显示）。 */
    localProgress: PlaybackProgress? = null,
    selectedVersionId: String? = null,
    onSelectVersion: (String) -> Unit = {},
) {
    val item = detail.item
    val posterWidth = detailPosterWidthDp(LocalConfiguration.current.screenWidthDp)
    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        // 收尾项 1：手动匹配结果跨重启回显；打开即替换到匹配到的条目。
        // 仪器测试/预览等宿主的 ViewModelStoreOwner 不是 Hilt 组件（如普通 ComponentActivity），
        // 此时不解析 ViewModel，条幅自然不显示。
        val manualMatchHostAvailable =
            LocalViewModelStoreOwner.current is GeneratedComponentManager<*>
        ManualMatchedBanner(
            onOpenTarget = { targetId, targetTitle ->
                onSwitchSource?.invoke(item.serverId, targetId, targetTitle)
            },
            viewModel = if (manualMatchHostAvailable) {
                hiltViewModel<ManualMatchBadgeViewModel>()
            } else {
                null
            },
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            BackdropImage(
                url = item.backdropUrl ?: item.posterUrl,
                contentDescription = "${item.title} 背景图",
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(0.dp)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(
                        Brush.verticalGradient(
                            0.25f to Color.Transparent,
                            0.7f to MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
                            1f to MaterialTheme.colorScheme.background,
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PosterImage(
                        url = item.posterUrl,
                        contentDescription = item.title,
                        modifier = Modifier.width(posterWidth),
                    )
                    Column(modifier = Modifier.weight(1f).padding(top = 24.dp)) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildList {
                            item.year?.let { add(it.toString()) }
                            item.runtimeMs?.let { ms ->
                                val minutes = ms / 60_000
                                if (minutes > 0) add("${minutes}分钟")
                            }
                            item.communityRating?.let { add("★ %.1f".format(it)) }
                            item.container?.uppercase()?.let { add(it) }
                        }
                        if (meta.isNotEmpty()) {
                            Text(
                                meta.joinToString("  ·  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.86f),
                                modifier = Modifier.padding(top = 8.dp),
                                maxLines = 2,
                            )
                        }
                    }
                }
                if (item.genres.isNotEmpty()) {
                    Row(
                        modifier = Modifier.padding(top = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item.genres.take(3).forEach { genre ->
                            com.mediahub.core.ui.MediaHubLabel(genre)
                        }
                    }
                }
            }
        }

        // 条目 72：服务器没有 UserData 进度时（已缓存 / 本地内容），
        // 用本地快照回显续播位置，避免播完回来仍是"立即播放"。
        val resumeProgress = localProgress?.takeIf { item.userData?.playedPercentage == null }
        Button(
            onClick = { onPlay(item) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .height(54.dp)
                .testTag(DetailTestTags.PRIMARY_PLAY_ACTION),
            shape = MaterialTheme.shapes.medium,
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = resumeProgress?.let { "继续播放 · ${formatPlaybackPosition(it.positionMs)}" }
                    ?: "立即播放",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (resumeProgress != null && resumeProgress.durationMs > 0L) {
            LinearProgressIndicator(
                progress = {
                    (resumeProgress.positionMs.toFloat() / resumeProgress.durationMs).coerceIn(0f, 1f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(3.dp),
            )
        }

        // ---- 多版本选择（同服务器 MediaSource） ----
        VersionSelector(
            versions = detail.versions,
            selectedVersionId = selectedVersionId,
            onSelectVersion = onSelectVersion,
        )

        // ---- 条目 146：Trakt 追更（仅已配置且为剧集时显示） ----
        traktState?.let { trakt ->
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                androidx.compose.material3.OutlinedButton(
                    onClick = onToggleTrakt,
                    enabled = !trakt.isUpdating,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            trakt.isUpdating -> "处理中…"
                            trakt.isTracked -> "取消追更"
                            else -> "加入追更"
                        },
                    )
                }
                trakt.error?.let { message ->
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        // ---- 1F C2：跨服务器来源选择（ADR-038） ----
        SourceSelector(
            sourceState = sourceState,
            onSwitchSource = onSwitchSource,
        )

        // ---- 版本信息（条目 48：只展示，不参与播放源选择） ----
        if (detail.versions.isNotEmpty()) {
            Text(
                "版本",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            detail.versions.forEach { version ->
                Text(
                    formatVersionLine(version),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }
        }

        // ---- 文件路径（条目 24：解码后展示，只读） ----
        decodedPathForDisplay(item.path)?.let { decoded ->
            Text(
                "文件路径",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Text(
                decoded,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        // 导演
        val directors = item.people.filter { it.role == com.mediahub.model.Person.Role.DIRECTOR }
        if (directors.isNotEmpty()) {
            Text(
                "导演：${directors.joinToString("、") { it.name }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        // 演员表（只显示 ACTOR）
        val cast = item.people.filter { it.role == com.mediahub.model.Person.Role.ACTOR }
        if (cast.isNotEmpty()) {
            Text(
                "演员",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(cast, key = { i, p -> p.id ?: "i" + i.toString() + ":" + p.role + ":" + p.name + ":" + (p.characterName ?: "") }) { _, person ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(72.dp),
                    ) {
                        PosterImage(
                            url = person.imageUrl,
                            contentDescription = person.name,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(50)),
                        )
                        Text(
                            person.name,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        person.characterName?.let { cn ->
                            Text(
                                cn,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // 制作公司
        val studioText = item.studios.joinToString(" · ")
        if (studioText.isNotBlank()) {
            Text(
                studioText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        // ---- Series 季/集浏览（1B-3.1） ----
        if (item.type == MediaType.SERIES) {
            Spacer(Modifier.height(16.dp))
            Text(
                "季",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            if (seriesState.libraryUnavailable) {
                Text(
                    "该数据源暂不支持剧集浏览",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            } else if (seriesState.seasonsLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(horizontal = 16.dp).size(24.dp),
                    strokeWidth = 2.dp,
                )
            } else if (seriesState.seasonsError != null) {
                Text(
                    seriesState.seasonsError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            } else if (seriesState.seasons.isEmpty()) {
                Text(
                    "暂无季信息",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            } else {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(seriesState.seasons, key = { it.id }) { season ->
                        val seasonLabel = season.seasonNumber?.let { n ->
                            if (n == 0) "特别篇" else "第${n}季"
                        } ?: season.title
                        val selected = season.id == seriesState.selectedSeasonId
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSeason(season.id) },
                            label = { Text(seasonLabel) },
                        )
                    }
                }
            }

            // Episode 列表
            if (seriesState.selectedSeasonId != null) {
                Spacer(Modifier.height(8.dp))
                if (seriesState.episodesLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(horizontal = 16.dp).size(24.dp),
                        strokeWidth = 2.dp,
                    )
                } else if (seriesState.episodesError != null) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            seriesState.episodesError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetryEpisodes) { Text("重试") }
                    }
                } else {
                    seriesState.episodes.forEach { ep ->
                        EpisodeRow(
                            episode = ep,
                            onClick = { onOpenItem?.invoke(ep) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        Spacer(Modifier.height(24.dp))

        item.overview?.takeIf(String::isNotBlank)?.let { overview ->
            var expanded by remember { mutableStateOf(false) }
            Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
                com.mediahub.core.ui.MediaHubSectionHeader("剧情简介", modifier = Modifier.padding(bottom = 10.dp))
                Text(
                    overview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!expanded && overview.length > 120) {
                    TextButton(onClick = { expanded = true }) { Text("展开全部") }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: MediaItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ThumbImage(
            url = episode.posterUrl,
            contentDescription = episode.title,
            modifier = Modifier
                .width(120.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(6.dp)),
        )
        Column(modifier = Modifier.weight(1f)) {
            val epLabel = buildString {
                episode.seasonNumber?.let { append("S").append(it.toString().padStart(2, '0')) }
                episode.episodeNumber?.let { append("E").append(it.toString().padStart(2, '0')) }
                if (isNotEmpty()) append("  ")
                append(episode.title)
            }
            Text(
                epLabel,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                episode.runtimeMs?.let { ms ->
                    val minutes = ms / 60_000
                    if (minutes > 0) Text(
                        "${minutes}分钟",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // 条目 142：剧集详情展示播出日期（来自 provider 的 premiereDate）。
                episode.premiereDateEpochMs?.let { ms ->
                    Text(
                        "播出 " + formatEpisodeAirDate(ms),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val pct = episode.userData?.playedPercentage
                val isPlayed = episode.playCount > 0 || (pct != null && pct >= 95.0)
                when {
                    isPlayed -> Text("已看", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    pct != null && pct > 0 -> Text("进度 " + pct.roundToInt().toString() + "%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            episode.overview?.takeIf(String::isNotBlank)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/**
 * 跨服务器来源选择（1F C2，ADR-038）：
 * 仅 resolved 且 distinct serverId ≥ 2 时出现；active 行不可再点（即当前 route）。
 * 点击不 mutate 本 ViewModel——由 NavHost 做 route replacement，Back 不回 Detail A。
 * 评审 P2-2：truncation 提示与 selector 出现条件解耦——尚未发现第二个 server
 * 时（恰是最可能漏源的场景）也必须提示。
 */
@Composable
private fun SourceSelector(
    sourceState: SourceResolutionState,
    onSwitchSource: ((serverId: String, itemId: String, title: String) -> Unit)?,
) {
    if (onSwitchSource == null) return
    val resolved = (sourceState as? SourceResolutionState.Resolved)?.resolution ?: return

    if (shouldShowSourceSelector(resolved.occurrences)) {
        Text(
            "来源",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                sourceRows(resolved.occurrences),
                key = { "${it.serverId}/${it.itemId}" },
            ) { row ->
                FilterChip(
                    selected = row.isActive,
                    enabled = !row.isActive,
                    onClick = { onSwitchSource(row.serverId, row.itemId, row.title) },
                    label = { Text(row.label) },
                )
            }
        }
    }
    truncationMessage(resolved)?.let {
        Text(
            it,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
        )
    }
}

/** 条目 72：续播位置展示（mm:ss / h:mm:ss）。 */
private fun formatPlaybackPosition(positionMs: Long): String {
    val totalSeconds = (positionMs.coerceAtLeast(0L) / 1_000L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}