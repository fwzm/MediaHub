package com.mediahub.feature.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mediahub.core.common.NavArgCodec
import com.mediahub.core.database.prefs.UserPreferencesRepository
import com.mediahub.core.database.repository.ProgressStore
import com.mediahub.core.database.repository.ServerStore
import com.mediahub.core.logging.LogTag
import com.mediahub.core.logging.Logger
import com.mediahub.core.trakt.TraktRepository
import com.mediahub.feature.detail.source.CanonicalSourceResolver
import com.mediahub.feature.detail.source.SourceResolution
import com.mediahub.feature.detail.version.shouldShowVersionPanel
import com.mediahub.metadata.MetadataDetail
import com.mediahub.metadata.MetadataEngine
import com.mediahub.metadata.match.MatchCandidate
import com.mediahub.metadata.match.MatchFailure
import com.mediahub.metadata.match.MetadataMatch
import com.mediahub.metadata.match.MetadataMatchStore
import com.mediahub.metadata.ratings.PlatformRating
import com.mediahub.model.MediaDetail
import com.mediahub.model.MediaItem
import com.mediahub.model.MediaType
import com.mediahub.model.PageRequest
import com.mediahub.model.PlaybackLaunchSnapshot
import com.mediahub.model.PlaybackProgress
import com.mediahub.model.TraktResult
import com.mediahub.provider.api.MediaProviderRegistry
import com.mediahub.provider.api.ProviderException
import com.mediahub.provider.api.ProviderHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 详情页（Phase 1B-3.1）：server → handle.detail.getItemDetail。
 * 对 SERIES 继续通过 browse 链加载季/集（复用 getItems(parentId)），
 * 不实现专用 getSeasons/getEpisodes。
 */
@HiltViewModel
class DetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val serverStore: ServerStore,
    private val registry: MediaProviderRegistry,
    private val sourceResolver: CanonicalSourceResolver,
    private val logger: Logger,
    private val metadataEngine: MetadataEngine,
    private val matchStore: MetadataMatchStore,
    private val userPreferencesRepository: UserPreferencesRepository,
    /**
     * 条目 72：本地进度回读。
     *
     * 已缓存 / 本地内容没有远端 PROGRESS 能力，播放时只有本地快照被写入；
     * 详情页若不读回来，就会永远显示"立即播放"。这里只读、不写。
     */
    private val progressStore: ProgressStore,
    /** 条目 146：null = 未接线（测试/无 Trakt 环境）；未配置凭据时按钮整体隐藏。 */
    private val traktRepository: TraktRepository? = null,
) : ViewModel() {

    val serverId: String = checkNotNull(savedStateHandle["serverId"])
    val itemId: String = NavArgCodec.decode(checkNotNull(savedStateHandle["itemId"]))

    private val _uiState = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private val _seriesState = MutableStateFlow(SeriesBrowseState())
    val seriesState: StateFlow<SeriesBrowseState> = _seriesState.asStateFlow()

    /** 条目 72：本地快照里的续播进度；null = 没有记录或本视角不适用。 */
    private val _localProgress = MutableStateFlow<PlaybackProgress?>(null)
    val localProgress: StateFlow<PlaybackProgress?> = _localProgress.asStateFlow()

    private var localProgressJob: Job? = null

    private val _sourceState = MutableStateFlow<SourceResolutionState>(SourceResolutionState.Idle)
    val sourceState: StateFlow<SourceResolutionState> = _sourceState.asStateFlow()

    /** 收藏开关（task-25 / A2）：null = 该数据源未提供收藏能力，界面不显示开关。 */
    private val _favoriteState = MutableStateFlow<FavoriteToggleState?>(null)
    val favoriteState: StateFlow<FavoriteToggleState?> = _favoriteState.asStateFlow()

    /** 条目 146：Trakt 追更状态；null = 未配置/不适用（不渲染入口）。 */
    private val _traktState = MutableStateFlow<TraktWatchlistUiState?>(null)
    val traktState: StateFlow<TraktWatchlistUiState?> = _traktState.asStateFlow()

    /** 详情页选中的媒体版本（MediaSourceId）；null = 服务端默认版本（首项）。 */
    private val _selectedVersionId = MutableStateFlow<String?>(null)
    val selectedVersionId: StateFlow<String?> = _selectedVersionId.asStateFlow()

    private var handle: ProviderHandle? = null
    private var episodeJob: Job? = null
    private var sourceJob: Job? = null
    private var matchJob: Job? = null

    /** 刮削状态：引擎未配置密钥时 available=false，UI 隐藏入口且不发起任何外部请求。 */
    private val _metadataState = MutableStateFlow(DetailMetadataState(available = metadataEngine.available))
    val metadataState: StateFlow<DetailMetadataState> = _metadataState.asStateFlow()

    /** 手动匹配弹窗状态。 */
    private val _matchState = MutableStateFlow(ManualMatchState())
    val matchState: StateFlow<ManualMatchState> = _matchState.asStateFlow()

    /** 元数据详情加载代号：用于丢弃晚到的旧响应。 */
    private var metadataLoadGeneration = 0L

    /** 首选音轨/字幕语言（清单 6）：null 字段 = 未设置，保持播放器既有默认策略。 */
    private val _trackLanguagePreferences = MutableStateFlow<TrackLanguagePreferences?>(null)
    val trackLanguagePreferences: StateFlow<TrackLanguagePreferences?> =
        _trackLanguagePreferences.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            userPreferencesRepository.flow.collect { prefs ->
                _trackLanguagePreferences.value = TrackLanguagePreferences(
                    preferredAudioLanguage = prefs.preferredAudioLanguage,
                    preferredSubtitleLanguage = prefs.preferredSubtitleLanguage,
                )
            }
        }
    }

    fun updatePreferredAudioLanguage(language: String?) {
        viewModelScope.launch {
            userPreferencesRepository.update { it.copy(preferredAudioLanguage = language) }
        }
    }

    fun updatePreferredSubtitleLanguage(language: String?) {
        viewModelScope.launch {
            userPreferencesRepository.update { it.copy(preferredSubtitleLanguage = language) }
        }
    }

    fun load() {
        _uiState.value = DetailUiState.Loading
        _favoriteState.value = null
        _metadataState.value = DetailMetadataState(available = metadataEngine.available)
        _traktState.value = null
        viewModelScope.launch {
            try {
                val server = serverStore.getServer(serverId)
                    ?: throw ProviderException.NotFound(serverId, "媒体源")
                val h = registry.create(server)
                    ?: throw ProviderException.NotYetImplemented(serverId, "该媒体源类型")
                handle = h
                val detailProvider = h.detail
                    ?: throw ProviderException.NotYetImplemented(serverId, "该数据源的详情能力尚未接入")
                val detail = detailProvider.getItemDetail(itemId)
                _uiState.value = DetailUiState.Content(detail)
                refreshLocalProgress()
                // 刷新后版本列表可能变化：旧选中 id 不在新列表里就回到服务端默认版本
                _selectedVersionId.value = _selectedVersionId.value
                    ?.takeIf { id -> detail.versions.any { it.id == id } }
                // 收藏状态取自服务器 UserData（本机无收藏表）；无 favorite 能力的源不显示开关
                if (h.favorite != null) {
                    _favoriteState.value = FavoriteToggle.fromServerState(detail.item.id, detail.item.isFavorite)
                }
                startSourceResolution(detail.item)
                restoreMetadataMatch()
                refreshTraktWatchlist(detail.item)

                // 仅 SERIES 类型加载季列表（复用 browse 链）
                if (detail.item.type == MediaType.SERIES) {
                    if (h.library != null) {
                        loadSeasons(h.library!!, detail.item.id)
                    } else {
                        _seriesState.value = SeriesBrowseState(libraryUnavailable = true)
                    }
                }
            } catch (e: Exception) {
                logger.w(LogTag.UI, "详情加载失败 serverId=$serverId itemId=$itemId", e)
                _uiState.value = DetailUiState.Error(userMessage(e))
            }
        }
    }

    /**
     * 条目 72：从本地快照回读续播进度。
     *
     * 由打开详情页时与页面 ON_RESUME 时调用（从播放器返回后必须刷新，
     * 否则详情页仍显示播放前的旧状态）。读失败只记录，不影响详情内容。
     */
    fun refreshLocalProgress() {
        localProgressJob?.cancel()
        localProgressJob = viewModelScope.launch {
            val progress = try {
                progressStore.get(serverId, itemId)
            } catch (e: Exception) {
                logger.w(LogTag.UI, "读取本地播放进度失败 serverId=$serverId itemId=$itemId", e)
                null
            }
            // 已播完（>=99%）不再提示续播：避免"继续播放"落到片尾。
            _localProgress.value = progress?.takeIf { p ->
                p.positionMs > 0L &&
                    (p.durationMs <= 0L || p.positionMs.toDouble() / p.durationMs < FINISHED_FRACTION)
            }
        }
    }

    private fun loadSeasons(library: com.mediahub.provider.api.MediaLibraryProvider, seriesId: String) {
        _seriesState.value = _seriesState.value.copy(seasonsLoading = true)
        viewModelScope.launch {
            try {
                val result = library.getItems(seriesId, PageRequest(limit = 50))
                val seasons = sortSeasons(result.items.filter { it.type == MediaType.SEASON })
                val defaultSeason = seasons.firstOrNull { (it.seasonNumber ?: 0) > 0 }
                    ?: seasons.firstOrNull()
                _seriesState.value = _seriesState.value.copy(
                    seasons = seasons,
                    seasonsLoading = false,
                    selectedSeasonId = defaultSeason?.id,
                )
                defaultSeason?.let { loadEpisodesForSeason(it.id) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _seriesState.value = _seriesState.value.copy(
                    seasonsLoading = false,
                    seasonsError = userMessage(e),
                )
            }
        }
    }

    fun selectSeason(seasonId: String) {
        if (_seriesState.value.selectedSeasonId == seasonId) return
        _seriesState.value = _seriesState.value.copy(selectedSeasonId = seasonId)
        loadEpisodesForSeason(seasonId)
    }

    /** 选择媒体版本：只接受当前详情里真实存在的 id，脏值直接忽略。 */
    fun selectVersion(versionId: String) {
        val detail = (_uiState.value as? DetailUiState.Content)?.detail ?: return
        if (detail.versions.none { it.id == versionId }) return
        _selectedVersionId.value = versionId
    }

    /**
     * 详情页 → 播放器的启动快照。版本只在“播放根条目本身 + 至少两个版本”时携带，
     * 单集播放不继承剧集/电影的版本选择。
     */
    fun launchSnapshot(item: MediaItem): PlaybackLaunchSnapshot {
        val detail = (_uiState.value as? DetailUiState.Content)?.detail
        val versionId = _selectedVersionId.value?.takeIf {
            detail != null && item.id == detail.item.id && shouldShowVersionPanel(detail.versions)
        }
        return PlaybackLaunchSnapshot(
            itemId = item.id,
            type = item.type,
            title = item.title,
            runtimeMs = item.runtimeMs,
            posterUrl = item.posterUrl,
            container = item.container,
            versionId = versionId,
        )
    }

    fun retryEpisodes() {
        _seriesState.value.selectedSeasonId?.let { loadEpisodesForSeason(it) }
    }

    private fun loadEpisodesForSeason(seasonId: String) {
        episodeJob?.cancel()
        val library = handle?.library ?: return
        _seriesState.value = _seriesState.value.copy(episodesLoading = true, episodesError = null)
        episodeJob = viewModelScope.launch {
            val requestedSeasonId = seasonId
            try {
                val result = library.getItems(seasonId, PageRequest(limit = 200))
                // 并发安全：只有当前仍选中的季才更新
                if (_seriesState.value.selectedSeasonId == requestedSeasonId) {
                    _seriesState.value = _seriesState.value.copy(
                        episodes = result.items.filter { it.type == MediaType.EPISODE },
                        episodesLoading = false,
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (_seriesState.value.selectedSeasonId == requestedSeasonId) {
                    _seriesState.value = _seriesState.value.copy(
                        episodesLoading = false,
                        episodesError = userMessage(e),
                    )
                }
            }
        }
    }

    /**
     * 切换收藏（task-25 / A2）：写端点成功后**再读回**，界面只认回读值。
     * 失败保持原状态并给出可读错误（不把图标切成相反状态）。
     */
    fun toggleFavorite() {
        val current = _favoriteState.value ?: return
        if (current.isUpdating) return
        val favoriteProvider = handle?.favorite ?: return
        val target = !current.isFavorite
        _favoriteState.value = FavoriteToggle.pending(current)
        viewModelScope.launch {
            try {
                val serverValue = favoriteProvider.setFavorite(current.itemId, target)
                _favoriteState.value = FavoriteToggle.confirmed(current, serverValue)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                logger.w(LogTag.UI, "收藏切换失败 serverId=$serverId itemId=${current.itemId}", e)
                _favoriteState.value = FavoriteToggle.failed(current, userMessage(e))
            }
        }
    }

    // ---- 手动匹配（条目 51 / 67）----

    /** 引擎未配置密钥时不开弹窗、不显示入口（降级而非崩溃）。 */
    fun openMatchDialog() {
        if (!metadataEngine.available) return
        val item = (uiState.value as? DetailUiState.Content)?.detail?.item ?: return
        _matchState.value = ManualMatchState(visible = true, query = item.title)
    }

    fun dismissMatchDialog() {
        _matchState.value = _matchState.value.copy(visible = false)
    }

    fun onMatchQueryChange(query: String) {
        _matchState.value = _matchState.value.copy(query = query)
    }

    /** 调用上一轮的 ManualMatchService（归一化 + 年份/语言排序），UI 不做任何匹配计算。 */
    fun searchMetadataMatch() {
        if (!metadataEngine.available) return
        val snapshot = _matchState.value
        if (snapshot.query.isBlank()) return
        val item = (uiState.value as? DetailUiState.Content)?.detail?.item
        matchJob?.cancel()
        _matchState.value = snapshot.copy(
            searching = true,
            error = null,
            candidates = emptyList(),
            failures = emptyList(),
            ambiguous = false,
        )
        matchJob = viewModelScope.launch {
            try {
                val outcome = metadataEngine.manualMatch.search(
                    query = snapshot.query,
                    year = item?.year,
                    preferredLanguage = null,
                )
                val error = when {
                    outcome.candidates.isNotEmpty() -> null
                    outcome.failures.isNotEmpty() -> "刮削服务请求失败"
                    else -> "未找到匹配"
                }
                _matchState.value = _matchState.value.copy(
                    searching = false,
                    candidates = outcome.candidates,
                    failures = outcome.failures,
                    ambiguous = outcome.ambiguous,
                    error = error,
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                logger.w(LogTag.UI, "手动匹配搜索失败 serverId=$serverId itemId=$itemId", e)
                _matchState.value = _matchState.value.copy(searching = false, error = "搜索失败")
            }
        }
    }

    /** 人工确认：写回匹配结果（SharedPreferences），随后加载元数据详情。 */
    fun applyMetadataMatch(candidate: MatchCandidate) {
        val result = candidate.result
        val match = MetadataMatch(
            source = result.source,
            metadataId = result.id,
            title = result.title,
            year = result.year,
            posterUrl = result.posterUrl,
            mediaType = result.mediaType,
        )
        _matchState.value = _matchState.value.copy(visible = false)
        _metadataState.value = _metadataState.value.copy(match = match)
        viewModelScope.launch {
            try {
                matchStore.put(serverId, itemId, match)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                logger.w(LogTag.UI, "匹配结果写入失败 serverId=$serverId itemId=$itemId", e)
            }
            loadMetadataDetail(match)
        }
    }

    private fun restoreMetadataMatch() {
        if (!metadataEngine.available) return
        viewModelScope.launch {
            val match = runCatching { matchStore.get(serverId, itemId) }.getOrNull() ?: return@launch
            _metadataState.value = _metadataState.value.copy(match = match)
            loadMetadataDetail(match)
        }
    }

    /** 元数据详情/评分加载失败只降级为空，不影响已打开的详情页。 */
    private fun loadMetadataDetail(match: MetadataMatch) {
        // 版本守卫：每次发起加载都推进代号；晚到的旧响应不得覆盖新匹配的详情。
        val generation = ++metadataLoadGeneration
        viewModelScope.launch {
            try {
                val provider = metadataEngine.registry.providerFor(match.source) ?: return@launch
                val metadataDetail = provider.detail(match.metadataId) ?: return@launch
                if (generation != metadataLoadGeneration) return@launch
                _metadataState.value = _metadataState.value.copy(
                    detail = metadataDetail,
                    ratingsLoading = true,
                )
                // 评分聚合：TMDB 详情自带评分 + 已配置的外部来源（单源失败由 RatingsService 隔离）
                val outcome = metadataEngine.ratings.load(metadataDetail)
                if (generation != metadataLoadGeneration) return@launch
                _metadataState.value = _metadataState.value.copy(
                    detail = metadataDetail,
                    ratings = outcome.ratings.ratings,
                    averageRating = outcome.ratings.average,
                    ratingsLoading = false,
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _metadataState.value = _metadataState.value.copy(ratingsLoading = false)
                logger.w(
                    LogTag.UI,
                    "元数据详情加载失败 source=${match.source} id=${match.metadataId}",
                    e,
                )
            }
        }
    }

    /**
     * 条目 146：仅对"已配置 Trakt 的剧集"显示追更入口。
     *
     * 状态判定优先用本地追更表（标题 + 年份匹配），不额外消耗 Trakt 请求配额。
     */
    private fun refreshTraktWatchlist(item: MediaItem) {
        val repository = traktRepository ?: return
        if (item.type != MediaType.SERIES || !repository.isConfigured) return
        viewModelScope.launch {
            val tracked = runCatching { repository.trackedShows() }.getOrNull()
                ?.firstOrNull { show ->
                    show.title.equals(item.title, ignoreCase = true) &&
                        (item.year == null || show.year == null || show.year == item.year)
                }
            _traktState.value = TraktWatchlistUiState(
                isTracked = tracked != null,
                traktId = tracked?.traktId,
            )
        }
    }

    /**
     * 条目 146：加入/取消追更。
     *
     * 加入时先搜索 Trakt show id，再写 watchlist；失败只更新错误文案，不改动本地状态。
     */
    fun toggleTraktWatchlist() {
        val repository = traktRepository ?: return
        val current = _traktState.value ?: return
        if (current.isUpdating) return
        val item = (_uiState.value as? DetailUiState.Content)?.detail?.item ?: return
        _traktState.value = current.copy(isUpdating = true, error = null)
        viewModelScope.launch {
            if (current.isTracked) {
                val result = current.traktId?.let { repository.removeFromWatchlist(it) }
                    ?: TraktResult.Success(Unit)
                _traktState.value = when (result) {
                    is TraktResult.Success -> TraktWatchlistUiState(isTracked = false)
                    is TraktResult.Failure -> current.copy(isUpdating = false, error = result.message)
                    TraktResult.NotConfigured -> current.copy(
                        isUpdating = false,
                        error = "未配置 Trakt 凭据",
                    )
                }
                return@launch
            }
            when (val found = repository.searchShow(item.title, item.year)) {
                is TraktResult.Success -> {
                    val result = repository.addToWatchlist(found.value)
                    _traktState.value = when (result) {
                        is TraktResult.Success -> TraktWatchlistUiState(
                            isTracked = true,
                            traktId = found.value.traktId,
                        )
                        is TraktResult.Failure -> current.copy(
                            isUpdating = false,
                            error = result.message,
                        )
                        TraktResult.NotConfigured -> current.copy(
                            isUpdating = false,
                            error = "未配置 Trakt 凭据",
                        )
                    }
                }
                is TraktResult.Failure -> {
                    _traktState.value = current.copy(isUpdating = false, error = found.message)
                }
                TraktResult.NotConfigured -> {
                    _traktState.value = current.copy(isUpdating = false, error = "未配置 Trakt 凭据")
                }
            }
        }
    }

    private fun userMessage(e: Exception): String = when (e) {
        // ProviderException.message 为消毒后的固定文案（A3-4），可透出；
        // 其余异常的 message 可能携带 URL/凭据等敏感文本，只给固定分类。
        is ProviderException -> e.message ?: "加载失败"
        else -> "加载失败"
    }

    /**
     * 1F C1（ADR-038）：sibling source 解析为旁路异步状态——主内容绝不等待；
     * 解析失败只在 sourceState 内表达（partial），绝不把已正常打开的 Detail
     * 变成 Error。route 销毁/切换 = viewModelScope 取消传导，全部解析终止。
     *
     * 1G-C eligibility guard（ADR-039 review 冻结）：当前 provider 的 Handle 无
     * IDENTITY_LOOKUP 能力（如 Jellyfin）时 sourceState 停在 Idle、不启动 resolver——
     * 防止单向 source switching（Jellyfin Detail 能看见 Emby sibling、反向不可达）。
     * Emby（identityLookup != null）行为不变。
     */
    private fun startSourceResolution(item: MediaItem) {
        sourceJob?.cancel()
        if (item.type != MediaType.MOVIE && item.type != MediaType.SERIES) {
            _sourceState.value = SourceResolutionState.Idle
            return
        }
        if (handle?.identityLookup == null) {
            _sourceState.value = SourceResolutionState.Idle
            return
        }
        sourceJob = viewModelScope.launch {
            _sourceState.value = SourceResolutionState.Resolving
            _sourceState.value = when (val resolution = sourceResolver.resolve(item, serverId)) {
                is SourceResolution.Idle -> SourceResolutionState.Idle
                is SourceResolution.Completed -> SourceResolutionState.Resolved(resolution)
            }
        }
    }

    companion object {
        /** 条目 72：本地进度达到该比例即视为看完，不再提示续播。 */
        private const val FINISHED_FRACTION = 0.99

        /** 季排序：普通季(1,2,3…)→Specials(seasonNumber=0)→未知(seasonNumber=null) */
        fun sortSeasons(seasons: List<MediaItem>): List<MediaItem> {
            val normal = seasons.filter { (it.seasonNumber ?: 0) > 0 }
                .sortedBy { it.seasonNumber }
            val specials = seasons.filter { (it.seasonNumber ?: -1) == 0 }
            val unknown = seasons.filter { it.seasonNumber == null }
            return normal + specials + unknown
        }
    }
}

/** 刮削状态（密钥缺失时 available=false，评分列表为空且 UI 不占位）。 */
data class DetailMetadataState(
    val available: Boolean = false,
    val match: MetadataMatch? = null,
    val detail: MetadataDetail? = null,
    val ratings: List<PlatformRating> = emptyList(),
    val averageRating: Double? = null,
    val ratingsLoading: Boolean = false,
)

/** 手动匹配弹窗状态。 */
data class ManualMatchState(
    val visible: Boolean = false,
    val query: String = "",
    val searching: Boolean = false,
    val candidates: List<MatchCandidate> = emptyList(),
    val failures: List<MatchFailure> = emptyList(),
    val ambiguous: Boolean = false,
    val error: String? = null,
)

/** 详情页可选的首选音轨/字幕语言；null = 未设置（跟随系统 / 不自动开字幕）。 */
data class TrackLanguagePreferences(
    val preferredAudioLanguage: String? = null,
    val preferredSubtitleLanguage: String? = null,
)

data class SeriesBrowseState(
    val seasons: List<MediaItem> = emptyList(),
    val selectedSeasonId: String? = null,
    val episodes: List<MediaItem> = emptyList(),
    val seasonsLoading: Boolean = false,
    val episodesLoading: Boolean = false,
    val seasonsError: String? = null,
    val episodesError: String? = null,
    val libraryUnavailable: Boolean = false,
)

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data class Content(val detail: MediaDetail) : DetailUiState
    data class Error(val message: String) : DetailUiState
}

/**
 * 1F C1：sibling source 解析状态（独立于 [DetailUiState]，
 * ADR-038：current detail load failure = fatal；sibling failure = partial only）。
 */
sealed interface SourceResolutionState {
    data object Idle : SourceResolutionState
    data object Resolving : SourceResolutionState
    data class Resolved(val resolution: SourceResolution.Completed) :
        SourceResolutionState
}