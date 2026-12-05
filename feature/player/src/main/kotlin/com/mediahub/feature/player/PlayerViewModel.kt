package com.mediahub.feature.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mediahub.core.common.NavArgCodec
import com.mediahub.core.danmaku.DanDanPlayConfig
import com.mediahub.core.danmaku.DanmakuComment
import com.mediahub.core.danmaku.DanmakuEpisode
import com.mediahub.core.danmaku.DanmakuQuery
import com.mediahub.core.danmaku.DanmakuRepository
import com.mediahub.core.danmaku.InMemoryDanmakuCache
import com.mediahub.core.database.prefs.UserPreferencesRepository
import com.mediahub.core.database.repository.SubtitleMemoryEntry
import com.mediahub.core.database.repository.SubtitleMemoryKeys
import com.mediahub.core.database.repository.SubtitleMemoryStore
import com.mediahub.core.database.repository.WatchStatsRecorder
import com.mediahub.core.network.PlaybackNetworkTraceRegistry
import com.mediahub.core.database.repository.ProgressStore
import com.mediahub.core.database.repository.ServerStore
import com.mediahub.core.download.DownloadedMediaLocator
import com.mediahub.core.logging.LogTag
import com.mediahub.core.logging.Logger
import com.mediahub.core.ui.effects.VisualPalette
import com.mediahub.model.MediaItem
import com.mediahub.model.MediaType
import com.mediahub.model.MediaTypeGuesser
import com.mediahub.model.DanmakuPreferences
import com.mediahub.model.MediaVersion
import com.mediahub.model.PlaybackOptions
import com.mediahub.model.PlaybackSource
import com.mediahub.model.PlayerVisualEffectsPreferences
import com.mediahub.model.ProfessionalInfoPreferences
import com.mediahub.model.ResumeSeekMode
import com.mediahub.model.SubtitleStyle
import com.mediahub.model.SubtitleFormats
import com.mediahub.model.AudioTrack
import com.mediahub.model.SubtitleTrack
import com.mediahub.model.UpNextResolver
import com.mediahub.player.engine.EnginePreferenceHistory
import com.mediahub.player.engine.ExternalSubtitle
import com.mediahub.player.engine.Media3EngineCreator
import com.mediahub.player.engine.MpvEngineCreator
import com.mediahub.player.engine.PlaybackEngineCreator
import com.mediahub.player.engine.PlaybackStartupTrace
import com.mediahub.player.engine.PlaybackEnginePort
import com.mediahub.player.engine.PlaybackEvent
import com.mediahub.player.engine.PlaybackEventMessage
import com.mediahub.player.engine.PlaybackSession
import com.mediahub.player.engine.ProgressSyncCoordinator
import com.mediahub.player.engine.SubtitleCapabilities
import com.mediahub.player.compatibility.DeviceCapabilitiesProvider
import com.mediahub.player.compatibility.DevicePlaybackAssessment
import com.mediahub.player.compatibility.DevicePlaybackAssessor
import com.mediahub.player.engine.SwitchablePlaybackEngine
import com.mediahub.player.engine.TrackPreferencePolicy
import com.mediahub.player.engine.TrackSelection
import com.mediahub.player.engine.TrackSelectionResult
import com.mediahub.feature.player.danmaku.DanmakuDefaults
import com.mediahub.feature.player.danmaku.DanmakuTextError
import com.mediahub.feature.player.danmaku.DanmakuTextPolicy
import com.mediahub.feature.player.danmaku.DanmakuUiState
import com.mediahub.feature.player.danmaku.withSearchResults
import com.mediahub.feature.player.danmaku.withSnapshot
import com.mediahub.provider.api.MediaProviderRegistry
import com.mediahub.provider.api.DiscoveredSubtitle
import com.mediahub.provider.api.ProviderException
import com.mediahub.provider.api.ProviderHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.coroutineContext

/** 播放源解析状态。 */
sealed interface ResolveState {
    data object Resolving : ResolveState
    data object Ready : ResolveState
    data class Failed(val message: String) : ResolveState
}

/** 系统 UI 偏好（进入播放器时应用自动横屏/沉浸式，异步加载避免主线程读 DataStore）。 */
data class PlayerSystemUiPrefs(
    val autoLandscape: Boolean,
    val immersiveBars: Boolean,
)

/** 播放诊断信息（U4-E：Overlay 展示）。 */
data class PlaybackDiagnosticsState(
    val engine: String? = null,
    val endpointName: String? = null,
    val httpStatus: Int? = null,
    val mediaProtocol: String? = null,
    val mediaFirstByteMs: Long? = null,
    val totalTTFFMs: Long? = null,
    val bufferedMs: Long = 0,
)

/**
 * 字幕中心状态（P2 切片一：同目录发现 + 导入 + 外挂加载 + 偏移 + 匹配记忆）。
 * [manualSelection] = 用户本会话手动选过字幕；此后迟到发现与记忆回放都不得覆盖。
 */
data class SubtitleCenterState(
    val discovering: Boolean = false,
    val discovered: List<DiscoveredSubtitle> = emptyList(),
    /** SAF 导入的候选（本会话；uri 已 persist）。 */
    val imported: List<DiscoveredSubtitle> = emptyList(),
    val selectedExternalId: String? = null,
    val offsetMs: Long = 0,
    /** 如实提示（加载失败/不支持的能力），展示后由 UI 消费。 */
    val notice: String? = null,
    val manualSelection: Boolean = false,
) {
    val allExternal: List<DiscoveredSubtitle> get() = imported + discovered
}

/** 播放页组合状态（解析状态 + 引擎状态）。 */
data class PlayerCombinedState(
    val resolve: ResolveState = ResolveState.Resolving,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val mediaTitle: String? = null,
    val error: com.mediahub.core.network.PlaybackError? = null,
    /** G3：用户播放意图（缓冲时 isPlaying=false 但本字段仍为 true）。 */
    val playWhenReady: Boolean = false,
    val isEnded: Boolean = false,
    /** 视频编码尺寸（0 = 未知）；用于按真实宽高比呈现首帧（条目 137）。 */
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
)

private object SubtitleMemoryOwnership {
    private val owners = java.util.WeakHashMap<SubtitleMemoryStore, Mutex>()
    @Synchronized fun mutex(store: SubtitleMemoryStore): Mutex = owners.getOrPut(store) { Mutex() }
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val serverStore: ServerStore,
    private val progressStore: ProgressStore,
    private val subtitleMemoryStore: SubtitleMemoryStore,
    private val registry: MediaProviderRegistry,
    @Media3EngineCreator media3EngineFactory: PlaybackEngineCreator,
    @MpvEngineCreator mpvEngineFactory: PlaybackEngineCreator,
    engineHistory: EnginePreferenceHistory,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val artworkPaletteLoader: ArtworkPaletteLoader,
    private val logger: Logger,
    private val importedSubtitleResolver: ImportedSubtitleResolver? = null,
    /**
     * 设备能力采集（ADR-042）。null = 没有设备证据（单元测试 / 无 Android 运行时），
     * 此时评估一律 UNKNOWN，选路退回既有默认行为，不做任何"不支持"的推断。
     *
     * 采集结果由实现内部缓存，[DeviceCapabilitiesProvider.get] 在起播同步路径上只读缓存；
     * 冷启动的首次枚举由 app 层预热，不在播放线程上触发。
     */
    private val deviceCapabilitiesProvider: DeviceCapabilitiesProvider? = null,
    /**
     * 观影统计记录器（条目 141）。null = 未接线（单元测试 / 无统计环境），播放行为不受影响。
     */
    private val watchStatsRecorder: WatchStatsRecorder? = null,
    private val danmakuRepository: DanmakuRepository = DanmakuRepository(InMemoryDanmakuCache()),
    private val danDanPlayConfig: DanDanPlayConfig = DanDanPlayConfig(),
    /**
     * 本地下载命中器（条目 61）：已下载/已存在的内容优先走本地 `file://`，
     * 不依赖远端 resolvePlayback，断网也能播放。null = 未接入下载内核（测试/无下载能力）。
     */
    private val downloadedMediaLocator: DownloadedMediaLocator? = null,
) : ViewModel() {
    private val serverId: String = checkNotNull(savedStateHandle["serverId"])
    // itemId 经 NavArgCodec(Base64 URL_SAFE) 传输，兼容文件路径中的 '/'（见 core:common）
    // 自动连播会在同一 ViewModel 内切到下一集，故 itemId 为 var。
    private var itemId: String = NavArgCodec.decode(checkNotNull(savedStateHandle["itemId"]))
    private val itemTitle: String = savedStateHandle["title"] ?: ""
    // 播放启动快照（详情页直传，跳过重复 detail 拉取；type 非空 = 快照有效）
    // 自动连播切集前必须清空（见 advanceToNextEpisode）：否则上一集的快照会套到新一集。
    private var launchType: String = savedStateHandle["type"] ?: ""
    private var launchRuntime: String = savedStateHandle["runtime"] ?: ""
    private var launchPoster: String = savedStateHandle["poster"] ?: ""
    private var launchContainer: String = savedStateHandle["container"] ?: ""
    // 多版本闭环：详情页选中的版本随路由传入；播放器内可再切换（切集时清空）。
    private var selectedVersion: String? =
        (savedStateHandle.get<String>("version") ?: "").takeIf { it.isNotBlank() }
    private val _versions = MutableStateFlow<List<MediaVersion>>(emptyList())
    val versions: StateFlow<List<MediaVersion>> = _versions.asStateFlow()
    private val _selectedVersionId = MutableStateFlow(selectedVersion)
    val selectedVersionId: StateFlow<String?> = _selectedVersionId.asStateFlow()
    private val _versionSwitchAvailable = MutableStateFlow(false)
    /** 数据源具备详情能力时才允许在播放器内拉版本列表并切换。 */
    val versionSwitchAvailable: StateFlow<Boolean> = _versionSwitchAvailable.asStateFlow()
    private var versionsLoaded = false

    /** 启动快照携带的容器（详情页直传；可能为空串=未提供）。 */
    val launchContainerOrNull: String?
        get() = launchContainer.takeIf { it.isNotBlank() }
    /** 最新偏好缓存（modeProvider 同步读取，避免 play() 挂起读 DataStore）。 */
    private var latestPreferences: com.mediahub.model.UserPreferences = com.mediahub.model.UserPreferences()

    /**
     * 显式选轨记录（清单 78）：只记录用户手动选过的轨，换集时按语言/标题在新一集重放。
     *
     * 音轨没有"关闭"语义；字幕额外区分"用户明确关闭"，避免首选字幕语言在下一集
     * 把用户刚关掉的字幕重新打开。
     */
    private var explicitAudioChoice: TrackIdentity? = null

    private var explicitSubtitleChoice: SubtitleChoice = SubtitleChoice.Unset

    private var trackPreferenceJob: Job? = null

    private data class TrackIdentity(val language: String?, val title: String?) {
        fun matches(language: String?, title: String?): Boolean {
            val wanted = languageKey(this.language)
            if (wanted != null && wanted == languageKey(language)) return true
            return !this.title.isNullOrBlank() && this.title == title
        }
    }

    private sealed interface SubtitleChoice {
        data object Unset : SubtitleChoice
        data object Off : SubtitleChoice
        data class Selected(val identity: TrackIdentity) : SubtitleChoice
    }

    /**
     * 引擎绑定到 ViewModel 作用域，onCleared 时释放；请求头上下文 per-engine（ADR-018）。
     * U3-A：双内核门面（Media3 快速路径 / mpv 兜底），AUTO 模式下 Media3 失败自动降级。
     */
    private val switchableEngine = SwitchablePlaybackEngine(
        scope = viewModelScope,
        media3Factory = media3EngineFactory,
        mpvFactory = mpvEngineFactory,
        history = engineHistory,
        modeProvider = { latestPreferences.playbackEngineMode },
        logger = logger,
        deviceAssessmentProvider = { source ->
            val caps = deviceCapabilitiesProvider
            if (caps == null) {
                DevicePlaybackAssessment.UNKNOWN
            } else {
                DevicePlaybackAssessor.assess(source, caps.get())
            }
        },
    )
    val engine: PlaybackEnginePort = switchableEngine

    /** 正在切换兼容播放模式（UI 提示"正在切换兼容播放模式…"）。 */
    val engineSwitching: StateFlow<Boolean> get() = switchableEngine.switching

    /** 当前内核（UI 徽标/诊断）。 */
    val engineKind: StateFlow<com.mediahub.player.engine.EngineKind> get() = switchableEngine.engineKind

    /** 轨道选择被引擎拒绝时的如实提示（#80），展示后由 UI 消费。 */
    private val _trackNotice = MutableStateFlow<String?>(null)
    val trackNotice: StateFlow<String?> = _trackNotice.asStateFlow()

    fun consumeTrackNotice() {
        _trackNotice.value = null
    }


    /**
     * 用户偏好（字幕样式等，播放器 Bottom Sheet 消费；Phase 1B-2.4）。
     *
     * null 是刻意保留的“DataStore 首帧尚未到达”状态。视觉层在此期间必须保持
     * 0 fps，不能先用默认 Aurora 启动一次再被持久化的 Off 覆盖。
     */
    private val _preferences = MutableStateFlow<com.mediahub.model.UserPreferences?>(null)
    val preferences: StateFlow<com.mediahub.model.UserPreferences?> = _preferences.asStateFlow()

    private val _danmakuState = MutableStateFlow(DanmakuUiState())
    val danmakuState: StateFlow<DanmakuUiState> = _danmakuState.asStateFlow()
    private var danmakuItem: MediaItem? = null
    private var danmakuKey: String? = null
    private var danmakuJob: Job? = null
    private var localDanmakuCounter: Long = 0L
    /** 画面比例模式（条目 9）：随内容记忆，播放器内可循环切换。 */
    private val _videoAspectMode = MutableStateFlow(com.mediahub.model.VideoAspectMode.FIT)
    val videoAspectMode: StateFlow<com.mediahub.model.VideoAspectMode> = _videoAspectMode.asStateFlow()
    /** 本会话内用户手动切换过比例：迟到的偏好读取不得覆盖。 */
    private var aspectModeManual = false

    private fun currentAspectKey(): String =
        com.mediahub.model.VideoAspectMemory.key(serverId, itemId)

    private fun restoreAspectMode() {
        aspectModeManual = false
        _videoAspectMode.value =
            latestPreferences.videoAspectOverrides[currentAspectKey()]
                ?: com.mediahub.model.VideoAspectMode.FIT
    }

    /** 循环切换画面比例，并按内容记忆（下次播放同一内容时恢复）。 */
    fun cycleVideoAspectMode() {
        val next = _videoAspectMode.value.next()
        _videoAspectMode.value = next
        aspectModeManual = true
        viewModelScope.launch {
            userPreferencesRepository.update { current ->
                current.copy(
                    videoAspectOverrides = com.mediahub.model.VideoAspectMemory.remember(
                        current.videoAspectOverrides,
                        currentAspectKey(),
                        next,
                    ),
                )
            }
        }
    }

    init {
        viewModelScope.launch {
            userPreferencesRepository.flow.collect { stored ->
                latestPreferences = stored
                if (!aspectModeManual) {
                    _videoAspectMode.value =
                        stored.videoAspectOverrides[currentAspectKey()]
                            ?: com.mediahub.model.VideoAspectMode.FIT
                }
                engine.setSubtitlePresentation(stored.subtitleStyle, stored.subtitleSizeSp)
                // 条目 122：关闭观影统计后不再产生新记录（已有记录保留）。
                watchStatsRecorder?.setEnabled(stored.watchStatsEnabled)
                _preferences.value = stored
                val danmaku = stored.danmaku
                _danmakuState.update {
                    it.copy(
                        enabled = danmaku.enabled,
                        opacity = danmaku.opacity.coerceIn(DanmakuPreferences.MIN_OPACITY, 1f),
                        strokeWidthDp = danmaku.strokeWidthDp.coerceIn(
                            0f,
                            DanmakuPreferences.MAX_STROKE_WIDTH_DP,
                        ),
                        onlineEnabled = danmaku.onlineEnabled,
                    )
                }
            }
        }
    }

    /**
     * 系统 UI 偏好（自动横屏/沉浸式），初始 null（未加载），DataStore 首读完成后发出非 null。
     * 避免在 composition 主线程 runBlocking 读 DataStore（冷启动首读阻塞 UI）。
     */
    val playerSystemUiPrefs: StateFlow<PlayerSystemUiPrefs?> =
        userPreferencesRepository.flow
            .map { it.let { p -> PlayerSystemUiPrefs(p.autoLandscape, p.immersiveBars) } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun updateSubtitleStyle(transform: (SubtitleStyle) -> SubtitleStyle) {
        viewModelScope.launch {
            userPreferencesRepository.update { it.copy(subtitleStyle = transform(it.subtitleStyle)) }
        }
    }

    fun updatePlayerVisualEffects(
        transform: (PlayerVisualEffectsPreferences) -> PlayerVisualEffectsPreferences,
    ) {
        viewModelScope.launch { userPreferencesRepository.updatePlayerVisualEffects(transform) }
    }

    fun resetPlayerVisualEffects() {
        viewModelScope.launch { userPreferencesRepository.resetPlayerVisualEffects() }
    }

    // ---- 弹幕（条目 12/16/59/74/96/98/101/125）----

    fun setDanmakuEnabled(enabled: Boolean) {
        updateDanmakuPreferences { it.copy(enabled = enabled) }
        if (enabled && _danmakuState.value.comments.isEmpty()) {
            danmakuItem?.let { loadDanmaku(it, force = false) }
        }
    }

    fun setDanmakuOpacity(value: Float) {
        updateDanmakuPreferences {
            it.copy(opacity = value.coerceIn(DanmakuPreferences.MIN_OPACITY, 1f))
        }
    }

    fun setDanmakuStrokeWidth(valueDp: Float) {
        updateDanmakuPreferences {
            it.copy(strokeWidthDp = valueDp.coerceIn(0f, DanmakuPreferences.MAX_STROKE_WIDTH_DP))
        }
    }

    fun setDanmakuOnlineEnabled(enabled: Boolean) {
        updateDanmakuPreferences { it.copy(onlineEnabled = enabled) }
        danmakuItem?.let { loadDanmaku(it, force = false) }
    }

    fun refreshDanmaku() {
        danmakuItem?.let { loadDanmaku(it, force = true) }
    }

    /** 在当前播放位置发送一条本地弹幕；内容校验与清洗由 [DanmakuTextPolicy] 负责。 */
    fun sendDanmaku(raw: String) {
        val validation = DanmakuTextPolicy.validate(raw)
        if (!validation.canSend) {
            val message = when (validation.error) {
                DanmakuTextError.TOO_LONG -> "弹幕最多 ${DanmakuDefaults.MAX_TEXT_LENGTH} 个字"
                else -> "弹幕内容不能为空"
            }
            _danmakuState.update { it.copy(notice = message) }
            return
        }
        val key = danmakuKey ?: return
        localDanmakuCounter += 1
        val comment = DanmakuComment(
            id = "local-${engine.uiState.value.positionMs}-${System.currentTimeMillis()}-$localDanmakuCounter",
            timeMs = engine.uiState.value.positionMs.coerceAtLeast(0L),
            text = validation.normalized,
            colorArgb = DanmakuComment.DEFAULT_COLOR_ARGB,
            fontSizeSp = DanmakuComment.DEFAULT_FONT_SIZE_SP,
            source = DanmakuComment.SOURCE_LOCAL,
        )
        viewModelScope.launch {
            val snapshot = danmakuRepository.addLocalComment(key, comment)
            if (danmakuKey == key) {
                _danmakuState.update { it.copy(comments = snapshot.comments, notice = null) }
            }
        }
    }

    fun searchDanmaku(keyword: String) {
        val item = danmakuItem ?: return
        if (keyword.isBlank()) return
        _danmakuState.update {
            it.copy(searching = true, searchQuery = keyword, notice = null, searchResults = emptyList())
        }
        viewModelScope.launch {
            val result = danmakuRepository.searchEpisodes(danmakuQuery(item, force = false), keyword)
            _danmakuState.update { it.withSearchResults(result.episodes, result.error) }
        }
    }

    fun selectDanmakuEpisode(episode: DanmakuEpisode) {
        val item = danmakuItem ?: return
        val key = danmakuKey ?: return
        danmakuJob?.cancel()
        _danmakuState.update {
            it.copy(loading = true, searching = false, notice = null, searchResults = emptyList())
        }
        danmakuJob = viewModelScope.launch {
            val snapshot = danmakuRepository.loadEpisode(
                query = danmakuQuery(item, force = false),
                episodeId = episode.id,
            )
            if (danmakuKey != key) return@launch
            _danmakuState.update { it.withSnapshot(snapshot) }
        }
    }

    private fun updateDanmakuPreferences(transform: (DanmakuPreferences) -> DanmakuPreferences) {
        val updated = transform(latestPreferences.danmaku)
        latestPreferences = latestPreferences.copy(danmaku = updated)
        _danmakuState.update { state ->
            state.copy(
                enabled = updated.enabled,
                opacity = updated.opacity.coerceIn(DanmakuPreferences.MIN_OPACITY, 1f),
                strokeWidthDp = updated.strokeWidthDp.coerceIn(
                    0f,
                    DanmakuPreferences.MAX_STROKE_WIDTH_DP,
                ),
                onlineEnabled = updated.onlineEnabled,
            )
        }
        viewModelScope.launch {
            userPreferencesRepository.update { it.copy(danmaku = updated) }
        }
    }

    private fun invalidateDanmakuSession() {
        danmakuJob?.cancel()
        danmakuJob = null
        danmakuItem = null
        danmakuKey = null
        _danmakuState.update {
            it.copy(
                comments = emptyList(),
                loading = false,
                fromCache = false,
                sourceLabel = null,
                notice = null,
                searchResults = emptyList(),
            )
        }
    }

    private fun startDanmaku(item: MediaItem) {
        danmakuItem = item
        danmakuKey = "$serverId:${item.id}"
        _danmakuState.update {
            it.copy(
                comments = emptyList(),
                loading = false,
                fromCache = false,
                sourceLabel = null,
                notice = null,
                searchResults = emptyList(),
            )
        }
        loadDanmaku(item, force = false)
    }

    private fun loadDanmaku(item: MediaItem, force: Boolean) {
        val key = "$serverId:${item.id}"
        danmakuJob?.cancel()
        _danmakuState.update { it.copy(loading = true, notice = null) }
        danmakuJob = viewModelScope.launch {
            val snapshot = danmakuRepository.load(danmakuQuery(item, force))
            if (danmakuKey != key) return@launch
            _danmakuState.update { it.withSnapshot(snapshot) }
        }
    }

    private fun danmakuQuery(item: MediaItem, force: Boolean): DanmakuQuery = DanmakuQuery(
        itemKey = "$serverId:${item.id}",
        seriesTitle = item.title,
        episodeTitle = item.title,
        durationMs = item.runtimeMs,
        onlineEnabled = latestPreferences.danmaku.onlineEnabled,
        danDanPlay = danDanPlayConfig,
        forceRefresh = force,
    )

    // ---- 字幕中心（P2 切片一：发现/导入/外挂加载/偏移/匹配记忆） ----

    private val _subtitleCenter = MutableStateFlow(SubtitleCenterState())
    val subtitleCenter: StateFlow<SubtitleCenterState> = _subtitleCenter.asStateFlow()

    /** 当前视频版本指纹（匹配记忆键）；resolve 成功后可用。 */
    private var versionKey: String? = null
    private var subtitleCenterJob: kotlinx.coroutines.Job? = null
    private var subtitleOperationJob: Job? = null
    private val subtitleOperationGeneration = java.util.concurrent.atomic.AtomicLong(0)
    // Different navigation VMs sharing one repository must observe the same accepted writes.
    private val subtitleMemoryMutex = SubtitleMemoryOwnership.mutex(subtitleMemoryStore)
    private val subtitleMemoryWrites = mutableSetOf<Job>()

    /**
     * 播放会话代（A4 字幕操作归属）：每次 [startSubtitleCenter]（即每次 resolve
     * 成功进入新播放会话）推进。字幕中心全部异步步骤（记忆读取、资源准备、
     * 引擎提交、UI 更新、持久化）绑定发起时的代——**旧会话的迟到任务不得
     * 修改新会话状态或覆盖更新的用户选择**（B 审查竞争 finding 的整链修复：
     * 不止单点 manualSelection 二次检查）。
     */
    private val subtitleSessionGeneration = java.util.concurrent.atomic.AtomicLong(0)

    private fun isSubtitleSessionCurrent(generation: Long): Boolean =
        !stopped && subtitleSessionGeneration.get() == generation

    private fun isSubtitleOperationCurrent(generation: Long, operation: Long): Boolean =
        isSubtitleSessionCurrent(generation) && subtitleOperationGeneration.get() == operation

    private fun invalidateSubtitleSession() {
        subtitleSessionGeneration.incrementAndGet()
        subtitleOperationGeneration.incrementAndGet()
        subtitleCenterJob?.cancel()
        subtitleOperationJob?.cancel()
        subtitleCenterJob = null
        subtitleOperationJob = null
        versionKey = null
        _subtitleCenter.value = SubtitleCenterState()
    }

    private fun beginManualSubtitleOperation(): Long {
        val operation = subtitleOperationGeneration.incrementAndGet()
        subtitleOperationJob?.cancel()
        subtitleOperationJob = null
        _subtitleCenter.update { it.copy(manualSelection = true, notice = null) }
        return operation
    }

    /**
     * resolve 成功后启动：同目录发现 →（未手动选择时）回放匹配记忆。
     * 记忆键 = serverId+itemId+sizeBytes（或路径指纹）——不同视频/版本互不共享。
     */
    private fun startSubtitleCenter(item: MediaItem, source: PlaybackSource) {
        invalidateSubtitleSession()
        val key = SubtitleMemoryKeys.forItem(item)
        versionKey = key
        val generation = subtitleSessionGeneration.incrementAndGet()
        subtitleCenterJob = viewModelScope.launch {
            val discovery = handle?.subtitleDiscovery
            _subtitleCenter.update { it.copy(discovering = discovery != null) }
            val serverSubtitles = source.externalSubtitles.mapNotNull { track ->
                if (!track.isExternal) return@mapNotNull null
                val uri = track.url ?: return@mapNotNull null
                val extension = track.format?.lowercase() ?: return@mapNotNull null
                if (com.mediahub.model.SubtitleFormats.mimeTypeOf(extension) == null) return@mapNotNull null
                DiscoveredSubtitle(
                    id = uri, uri = uri,
                    name = track.title?.takeIf(String::isNotBlank) ?: track.language ?: "Subtitle ${track.index}",
                    fileName = "subtitle-${track.index}.$extension", extension = extension, language = track.language,
                )
            }
            val directorySubtitles = runCatching { discovery?.discoverSubtitles(item) ?: emptyList() }
                .onFailure { if (it is CancellationException) throw it }
                .onFailure { logger.w(LogTag.PLAYER, "字幕发现失败 itemId=${item.id}", it) }
                .getOrDefault(emptyList())
            val found = (serverSubtitles + directorySubtitles).distinctBy { it.uri }
            if (!isSubtitleSessionCurrent(generation)) return@launch
            _subtitleCenter.update { it.copy(discovering = false, discovered = found) }
            // 迟到发现保护（双重）：会话代已变 → 整个回放链作废；
            // 用户已手动选择 → 不覆盖（手动优先）。
            if (!isSubtitleSessionCurrent(generation)) return@launch
            if (_subtitleCenter.value.manualSelection) return@launch
            val operation = subtitleOperationGeneration.get()
            subtitleOperationJob = coroutineContext[Job]
            val memory = subtitleMemoryMutex.withLock { subtitleMemoryStore.recall(key) } ?: return@launch
            // recall 挂起窗口（记忆读取是迟到竞争的主要交错点）：恢复后必须再校验
            if (!isSubtitleOperationCurrent(generation, operation)) return@launch
            if (_subtitleCenter.value.manualSelection) return@launch
            if (memory.serverId != serverId) return@launch
            if (memory.offsetMs != 0L && engine.setSubtitleOffset(memory.offsetMs) &&
                isSubtitleSessionCurrent(generation)
            ) {
                _subtitleCenter.update { it.copy(offsetMs = engine.subtitleOffsetMs) }
            }
            val id = memory.subtitleId ?: return@launch
            val target = found.find { it.id == id } ?: importedSubtitleResolver?.resolve(id)
            if (!isSubtitleOperationCurrent(generation, operation)) return@launch
            if (target == null) {
                if (id.startsWith("content://")) _subtitleCenter.update { it.copy(notice = "已记忆字幕不可读取，请重新导入") }
                return@launch
            }
            if (target !in found) _subtitleCenter.update { it.copy(imported = it.imported + target) }
            applyExternalSubtitle(target, remember = false, generation = generation, operation = operation)
        }
    }

    /** 外挂字幕候选点击：真实加载到当前内核；成功才记忆（手动选择标记 + 匹配记忆写入）。 */
    fun selectExternalSubtitle(subtitle: DiscoveredSubtitle) {
        if (stopped) return
        val generation = subtitleSessionGeneration.get()
        val operation = beginManualSubtitleOperation()
        subtitleOperationJob = viewModelScope.launch {
            applyExternalSubtitle(subtitle, remember = true, generation = generation, operation = operation)
        }
    }

    /**
     * 专业/精简切换（设置页或播放面板内快速切换）：只改信息面板密度，
     * 不重建播放、不切换内核、不改画质。
     */
    fun updateProfessionalInfo(
        transform: (ProfessionalInfoPreferences) -> ProfessionalInfoPreferences,
    ) {
        viewModelScope.launch {
            userPreferencesRepository.update {
                it.copy(professionalInfo = transform(it.professionalInfo))
            }
        }
    }

    /**
     * 音轨手动选择（清单 6/78）：立即生效并记录身份，供下一集自动继承；
     * 引擎拒绝时如实提示，不静默丢弃（#80）。
     */
    fun onAudioTrackSelected(track: AudioTrack) {
        if (stopped) return
        val selection = PlayerTrackSelection.addressOf(engine.uiState.value, track, engine.kind) ?: return
        if (!engine.isTrackSelectionCurrent(selection)) return
        val result = engine.selectAudioTrack(selection)
        if (result != TrackSelectionResult.APPLIED) {
            _trackNotice.value = trackNoticeFor(result, "音频")
        } else {
            explicitAudioChoice = TrackIdentity(track.language, track.title)
        }
    }

    /**
     * 内嵌字幕轨手动选择：标记本会话手动优先，迟到的发现/记忆不再覆盖。
     *
     * null = 用户明确关闭字幕；该意图同样会被下一集继承（不会被首选字幕语言重新打开）。
     */
    fun onEmbeddedSubtitleSelected(selection: TrackSelection?) {
        if (stopped) return
        if (!engine.isTrackSelectionCurrent(selection)) {
            _trackNotice.value = trackNoticeFor(TrackSelectionResult.STALE, "字幕")
            return
        }
        // 先交给引擎；被拒绝时不得把本会话标记为“手动优先”（#80）。
        val result = engine.selectSubtitleTrack(selection)
        if (result != TrackSelectionResult.APPLIED) {
            _trackNotice.value = trackNoticeFor(result, "字幕")
            return
        }
        beginManualSubtitleOperation()
        _subtitleCenter.update { it.copy(selectedExternalId = null) }
        persistMemory(subtitleId = null)
        if (selection == null) explicitSubtitleChoice = SubtitleChoice.Off
    }

    /**
     * 字幕行手动选择（清单 6/78）：立即生效，并把轨道身份记下来供下一集继承。
     *
     * null = 关闭字幕。
     */
    fun onSubtitleTrackSelected(track: SubtitleTrack?) {
        if (stopped) return
        val selection = PlayerTrackSelection.addressOf(engine.uiState.value, track, engine.kind)
        if (track != null && selection == null) return
        onEmbeddedSubtitleSelected(selection)
        if (track != null) {
            explicitSubtitleChoice = SubtitleChoice.Selected(TrackIdentity(track.language, track.title))
        }
    }

    /** 会话音频语言：用户首选优先；未设置时沿用系统 Locale 顺序（既有行为）。 */
    private fun sessionAudioLanguages(): List<String> {
        val preferred = latestPreferences.preferredAudioLanguage?.takeIf { it.isNotBlank() }
        return TrackPreferencePolicy.audioLanguages(
            preferred?.let { listOf(it) } ?: TrackPreferencePolicy.systemLanguageTags(),
        )
    }

    /** 会话字幕语言：未设置首选字幕语言时保持空列表（不自动开启字幕）。 */
    private fun sessionTextLanguages(): List<String> =
        TrackPreferencePolicy.textLanguages(latestPreferences.preferredSubtitleLanguage)

    /**
     * 新一集轨道就绪后重放用户意图（清单 78/82）：
     * 1. 显式选中的音轨/字幕轨优先继承；
     * 2. 显式关闭字幕保持关闭；
     * 3. 否则按首选字幕语言选匹配轨，匹配不到不做任何事（不自动开启）。
     */
    private fun scheduleTrackPreferenceApply(generation: Long) {
        trackPreferenceJob?.cancel()
        val hasAudioChoice = explicitAudioChoice != null
        val hasSubtitleChoice = explicitSubtitleChoice != SubtitleChoice.Unset
        val hasPreferredSubtitle = !latestPreferences.preferredSubtitleLanguage.isNullOrBlank()
        if (!hasAudioChoice && !hasSubtitleChoice && !hasPreferredSubtitle) return
        trackPreferenceJob = viewModelScope.launch {
            val state = withTimeoutOrNull(TRACK_PREFERENCE_TIMEOUT_MS) {
                engine.uiState.first { it.audioTracks.isNotEmpty() || it.subtitleTracks.isNotEmpty() }
            } ?: return@launch
            if (stopped || resolveGeneration.get() != generation) return@launch
            applyTrackPreferences(state)
        }
    }

    private fun applyTrackPreferences(state: com.mediahub.player.engine.PlaybackUiState) {
        explicitAudioChoice?.let { identity ->
            state.audioTracks.firstOrNull { identity.matches(it.language, it.title) }
                ?.let { PlayerTrackSelection.addressOf(state, it, engine.kind) }
                ?.let(engine::selectAudioTrack)
        }
        when (val choice = explicitSubtitleChoice) {
            SubtitleChoice.Unset -> {
                val preferred = latestPreferences.preferredSubtitleLanguage
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::languageKey) ?: return
                state.subtitleTracks
                    .firstOrNull { languageKey(it.language) == preferred }
                    ?.let { PlayerTrackSelection.addressOf(state, it, engine.kind) }
                    ?.let(engine::selectSubtitleTrack)
            }

            SubtitleChoice.Off -> engine.selectSubtitleTrack(null)

            is SubtitleChoice.Selected -> state.subtitleTracks
                .firstOrNull { choice.identity.matches(it.language, it.title) }
                ?.let { PlayerTrackSelection.addressOf(state, it, engine.kind) }
                ?.let(engine::selectSubtitleTrack)
        }
    }

    private fun trackNoticeFor(result: TrackSelectionResult, kind: String): String = when (result) {
        TrackSelectionResult.APPLIED -> ""
        TrackSelectionResult.STALE -> "${kind}列表已更新，请重新选择"
        TrackSelectionResult.TRACKS_UNAVAILABLE -> "暂时读不到${kind}轨道，请稍后重试"
        TrackSelectionResult.NO_RENDERER -> "当前内核不支持${kind}轨道切换"
        TrackSelectionResult.TRACK_UNAVAILABLE -> "该${kind}轨道当前不可用"
        TrackSelectionResult.ENGINE_NOT_READY -> "播放器尚未就绪"
    }

    /**
     * SAF 导入回传：入口 + 持久化收到的 uri（真实 ACTION_OPEN_DOCUMENT）。
     * 扩展名不支持时如实提示，不伪造候选。
     */
    fun importSubtitle(displayName: String, uri: String) {
        if (stopped) return
        val extension = displayName.substringAfterLast('.', "").lowercase()
        if (extension !in SubtitleFormats.EXTENSIONS) {
            _subtitleCenter.update {
                it.copy(notice = "不支持的字幕格式：${displayName.substringAfterLast('.', "?")}")
            }
            return
        }
        val candidate = DiscoveredSubtitle(
            id = uri,
            name = displayName.substringBeforeLast('.').ifBlank { displayName },
            fileName = displayName,
            extension = extension,
            language = SubtitleFormats.languageFromFileName(displayName),
            uri = uri,
        )
        _subtitleCenter.update {
            if (it.allExternal.any { c -> c.id == candidate.id }) it
            else it.copy(imported = it.imported + candidate)
        }
    }

    fun onSubtitleImportPermissionFailed() {
        if (stopped) return
        _subtitleCenter.update { it.copy(notice = "无法保留字幕读取权限，请重新导入") }
    }

    fun consumeSubtitleNotice() {
        _subtitleCenter.update { it.copy(notice = null) }
    }

    /** 偏移调整（仅 mpv 内核真实生效；Media3 无公开偏移 API，引擎层如实拒绝）。 */
    fun setSubtitleOffset(offsetMs: Long) {
        if (stopped) return
        beginManualSubtitleOperation()
        if (!engine.setSubtitleOffset(offsetMs)) {
            _subtitleCenter.update { it.copy(notice = "当前内核不支持字幕偏移") }
            return
        }
        _subtitleCenter.update { it.copy(offsetMs = engine.subtitleOffsetMs) }
        persistMemory()
    }

    private suspend fun applyExternalSubtitle(
        subtitle: DiscoveredSubtitle,
        remember: Boolean,
        generation: Long = subtitleSessionGeneration.get(),
        operation: Long = subtitleOperationGeneration.get(),
    ): Boolean {
        if (!isSubtitleOperationCurrent(generation, operation)) return false
        if (!engine.subtitleCapabilities.externalLoad) {
            _subtitleCenter.update { it.copy(notice = "当前内核不支持外挂字幕") }
            return false
        }
        val mimeType = subtitle.mimeType
            ?: run {
                _subtitleCenter.update { it.copy(notice = "不支持的字幕格式：.${subtitle.extension}") }
                return false
            }
        val accepted = engine.loadExternalSubtitle(
            ExternalSubtitle(
                id = subtitle.id,
                name = subtitle.name,
                uri = subtitle.uri,
                mimeType = mimeType,
                language = subtitle.language,
            ),
        )
        // 引擎提交完成即可被新会话的 rebuild/stop 重置；此后每一步（UI 更新、
        // 记忆持久化）都必须仍属于发起会话——旧会话迟到结果不得改动新状态。
        if (!isSubtitleOperationCurrent(generation, operation)) return false
        coroutineContext.ensureActive()
        if (!accepted) {
            _subtitleCenter.update { it.copy(notice = "字幕加载失败：${subtitle.fileName}") }
            return false
        }
        _subtitleCenter.update { it.copy(selectedExternalId = subtitle.id) }
        if (remember) persistMemory(subtitle.id, generation, operation)
        return true
    }

    /** 写入匹配记忆：字幕标识 + 偏移。无任何可记内容时删除记忆。 */
    private fun persistMemory(
        subtitleId: String? = _subtitleCenter.value.selectedExternalId,
        generation: Long = subtitleSessionGeneration.get(),
        operation: Long = subtitleOperationGeneration.get(),
    ) {
        if (!isSubtitleOperationCurrent(generation, operation)) return
        val key = versionKey ?: return
        val offset = _subtitleCenter.value.offsetMs
        val write = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            // An accepted user mutation is finite database work. Do not drop it when the
            // navigation scope closes while an earlier write is finishing.
            withContext(NonCancellable) { subtitleMemoryMutex.withLock {
                // This intent was accepted while current. Preserve its queue order across retry:
                // a delayed remember must be followed by an already accepted Off/forget, and
                // the next recall must wait for both. Session invalidation blocks new intents.
                if (subtitleId == null && offset == 0L) {
                    subtitleMemoryStore.forget(key)
                    return@withLock
                }
                subtitleMemoryStore.remember(
                    SubtitleMemoryEntry(
                        versionKey = key,
                        serverId = serverId,
                        subtitleId = subtitleId,
                        offsetMs = offset,
                        updatedAtEpochMs = 0, // 仓库侧补齐时间戳
                    ),
                )
            } }
        }
        subtitleMemoryWrites.add(write)
        write.invokeOnCompletion { subtitleMemoryWrites.remove(write) }
    }

    private val _resolveState = MutableStateFlow<ResolveState>(ResolveState.Resolving)
    val resolveState: StateFlow<ResolveState> = _resolveState.asStateFlow()

    /**
     * 本次 resolve 到的播放源（源参数面板数据源，PlaybackInfo 语义）。
     * null=尚未解析成功；重试解析时先清空，面板相应字段回落为"未知"。
     */
    private val _playbackSource = MutableStateFlow<PlaybackSource?>(null)
    val playbackSource: StateFlow<PlaybackSource?> = _playbackSource.asStateFlow()

    /** 服务器显示名 + 图标（Overlay 展示，Item 8）。 */
    private val _serverDisplayName = MutableStateFlow<String?>(null)
    val serverDisplayName: StateFlow<String?> = _serverDisplayName.asStateFlow()
    private val _serverIcon = MutableStateFlow<String?>(null)
    val serverIcon: StateFlow<String?> = _serverIcon.asStateFlow()

    private val _artworkPalette = MutableStateFlow<VisualPalette?>(null)
    val artworkPalette: StateFlow<VisualPalette?> = _artworkPalette.asStateFlow()
    private var artworkUrl: String? = null

    /** 播放诊断信息（U4-E：Overlay 展示引擎/协议/首包/缓冲）。 */
    val diagnostics: StateFlow<PlaybackDiagnosticsState?> = combine(
        engineKind,
        engine.uiState,
        _serverDisplayName,
    ) { kind, ui, serverName ->
        val trace = currentTrace
        PlaybackDiagnosticsState(
            engine = kind.name,
            endpointName = serverName,
            httpStatus = trace?.metadata("mediaCode")?.toIntOrNull(),
            mediaProtocol = trace?.metadata("mediaProtocol"),
            mediaFirstByteMs = trace?.milestoneElapsedMs(PlaybackStartupTrace.Milestone.MEDIA_FIRST_BYTE),
            totalTTFFMs = trace?.milestoneElapsedMs(PlaybackStartupTrace.Milestone.FIRST_FRAME_RENDERED),
            bufferedMs = ui.durationMs.takeIf { it > 0 }?.let { dur ->
                (ui.positionMs + 30_000L).coerceAtMost(dur) - ui.positionMs
            } ?: 0L,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 当前 Provider 句柄（能力组合，ADR-014）；resolve 成功后可用。 */
    private var handle: ProviderHandle? = null

    /**
     * 进度同步管线（ADR-017）：本地快照 5s 采样、远端上报按 Provider 间隔、
     * 关键事件（Pause/Seek/Ended）立即同步、退出时 final flush。
     * 不再每秒写库 + 上报。
     */
    private val syncCoordinator = ProgressSyncCoordinator(
        scope = viewModelScope,
        localSave = { progressStore.save(it) },
        remoteReport = { progress ->
            handle?.progress?.let { runCatching { it.reportProgress(progress) } }
        },
        // 最终退出走 Provider 的 final 操作（如 Jellyfin /Sessions/Playing/Stopped），
        // 与普通 remote throttle 分流（ADR-039 review hardening）
        remoteFinalReport = { progress ->
            handle?.progress?.let { runCatching { it.reportFinalProgress(progress) } }
        },
    )
    private var syncStarted = false
    private var stopped = false
    private val stopCompleted = CompletableDeferred<Unit>()
    private var currentTrace: PlaybackStartupTrace? = null
    private var resolveJob: Job? = null
    private val resolveGeneration = java.util.concurrent.atomic.AtomicLong(0)

    /** 当前实际在播的条目（连播要读它的季/集身份）；engine.play 前刷新。 */
    private var currentItem: MediaItem? = null
    /** 连播进行中（避免 Ended 重复触发）。 */
    private var autoplayInFlight = false
    /** 连播切换失败过一次就整轮停住：不重试、不连环跳集。 */
    private var autoplayBlocked = false
    private var autoplayJob: Job? = null    /** 已经为哪个条目安排过连播（同一集重复 Ended 不连跳两集）。 */
    private var autoplayHandledItemId: String? = null
    /** 观影统计采样任务（条目 141）；null 表示未接线。 */
    private var watchStatsJob: Job? = null
    private var eventsTapStarted = false
    /** engine.events 是单消费者 Channel：先 tap 一次，再分发给同步管线与连播逻辑。 */
    private val playbackEventBus = MutableSharedFlow<PlaybackEventMessage>(extraBufferCapacity = 32)
    /** 播完且没有续播时发出的自动退出请求（#46），UI 收到后走既有 exitPlayer 路径。 */
    private val _completionExit = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val completionExit: SharedFlow<Unit> = _completionExit

    val uiState: StateFlow<PlayerCombinedState> =
        combine(engine.uiState, _resolveState) { player, resolve ->
            // 条目 21：换源/换集会先进入 Resolving，再等新源解析完成才 engine.play。
            // 这段窗口里引擎仍是上一个会话，必须清零进度/缓冲/时长/播放意图，
            // 否则进度条会停在旧位置，看起来像新视频从旧时间继续。
            val ready = resolve is ResolveState.Ready
            PlayerCombinedState(
                resolve = resolve,
                isPlaying = ready && player.isPlaying,
                isBuffering = ready && player.isBuffering,
                positionMs = if (ready) player.positionMs else 0L,
                durationMs = if (ready) player.durationMs else 0L,
                speed = player.speed,
                mediaTitle = player.mediaTitle,
                error = player.error,
                playWhenReady = ready && player.playWhenReady,
                isEnded = ready && player.isEnded,
                videoWidth = player.videoWidth,
                videoHeight = player.videoHeight,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerCombinedState())

    init {
        resolve()
    }

    /** 解析播放源并起播：server → handle → detail → resolvePlayback。 */
    fun resolve() {
        resolveInternal(autoplay = false)
    }

    /**
     * 拉取当前媒体的版本列表（懒加载，只在用户打开版本面板时触发）。
     * 失败只记日志，不改变正在进行的播放。
     */
    fun loadVersions() {
        if (versionsLoaded) return
        val detail = handle?.detail ?: return
        versionsLoaded = true
        viewModelScope.launch {
            try {
                val loaded = detail.getItemDetail(itemId).versions
                if (loaded.isNotEmpty()) {
                    _versions.value = loaded
                    // 路由带来的版本若已不存在（服务端增删版本），回落到服务端默认源
                    if (selectedVersion != null && loaded.none { it.id == selectedVersion }) {
                        selectedVersion = null
                        _selectedVersionId.value = null
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                versionsLoaded = false
                logger.w(LogTag.PLAYER, "加载版本列表失败 itemId=$itemId", e)
            }
        }
    }

    /** 播放器内切换版本：重新解析并起播指定 MediaSourceId 对应的源。 */
    fun switchVersion(versionId: String) {
        if (stopped || versionId == selectedVersion) return
        if (_versions.value.none { it.id == versionId }) return
        selectedVersion = versionId
        _selectedVersionId.value = versionId
        resolveInternal(autoplay = false)
    }

    /**
     * [resolve] 的实现。autoplay=true 表示本次解析由「播完自动连播」触发：
     * 失败时永久停住本轮播放（autoplayBlocked），不重试也不连环跳集。
     */
    private fun resolveInternal(autoplay: Boolean) {
        if (stopped) return
        restoreAspectMode()
        resolveJob?.cancel()
        val generation = resolveGeneration.incrementAndGet()
        invalidateSubtitleSession()
        invalidateDanmakuSession()
        resolveJob = viewModelScope.launch {
            _resolveState.value = ResolveState.Resolving
            _playbackSource.value = null
            val trace = PlaybackStartupTrace(
                traceId = PlaybackStartupTrace.newTraceId(),
                serverId = serverId,
                itemId = itemId,
                requestedEngineMode = latestPreferences.playbackEngineMode.name,
            )
            currentTrace = trace
            PlaybackNetworkTraceRegistry.set(trace.asSink())
            trace.record(PlaybackStartupTrace.Milestone.PLAY_REQUESTED)
            try {
                val server = serverStore.getServer(serverId)
                    ?: throw ProviderException.NotFound(serverId, "媒体源")
                coroutineContext.ensureActive()
                if (stopped || resolveGeneration.get() != generation) return@launch
                _serverDisplayName.value = server.displayName
                _serverIcon.value = server.icon
                // 条目 61：本地已下载内容优先，直接播放 file:// 源（离线可用）。
                val localSource = downloadedMediaLocator?.resolveLocalPlayback(serverId, itemId)
                val providerHandle = registry.create(server)
                    ?: if (localSource == null) {
                        throw ProviderException.NotYetImplemented(serverId, "该媒体源类型")
                    } else {
                        null
                    }
                handle = providerHandle
                // 下载内核（#110）把 providerHandle 变成可空（有本地已下载源时 registry 可返回 null），
                // 版本切换能力只在拿到 provider 详情时才存在，故必须走安全调用。
                _versionSwitchAvailable.value = providerHandle?.detail != null

                val detailProvider = providerHandle?.detail
                val playbackProvider = providerHandle?.playback
                if (localSource == null && playbackProvider == null) {
                    throw ProviderException.NotYetImplemented(serverId, "该数据源的播放能力尚未接入")
                }

                // review P2-5：browse-only 数据源（如本地文件树）无详情能力时，
                // 按 itemId 重建条目并推断媒体类型（避免退化为 OTHER 污染"继续观看"元数据）。
                // Player Startup 优化：详情页已传快照（type 非空）时跳过 detail 拉取。
                val item = if (launchType.isNotBlank() || localSource != null) {
                    MediaItem(
                        serverId = serverId,
                        id = itemId,
                        type = runCatching { MediaType.valueOf(launchType) }
                            .getOrElse { MediaTypeGuesser.forPath(itemId) },
                        title = itemTitle.ifBlank { itemId.substringAfterLast('/') },
                        runtimeMs = launchRuntime.toLongOrNull(),
                        posterUrl = launchPoster.ifBlank { null },
                        container = launchContainer.ifBlank { localSource?.container ?: "" }.ifBlank { null },
                    )
                } else {
                    val detailItem = withResolveRetry(autoplay) {
                        detailProvider?.getItemDetail(itemId)?.item
                    }
                    detailItem ?: MediaItem(
                        serverId = serverId,
                        id = itemId,
                        type = MediaTypeGuesser.forPath(itemId),
                        title = itemTitle.ifBlank { itemId.substringAfterLast('/') },
                        path = itemId,
                    )
                }
                trace.record(PlaybackStartupTrace.Milestone.DETAIL_SNAPSHOT_READY)
                coroutineContext.ensureActive()
                if (stopped || resolveGeneration.get() != generation) return@launch
                updateArtworkPalette(item.posterUrl ?: item.backdropUrl)
                val resume = progressStore.getResume(serverId, itemId)
                coroutineContext.ensureActive()
                if (stopped || resolveGeneration.get() != generation) return@launch
                val source = localSource ?: withResolveRetry(autoplay) {
                    playbackProvider!!.resolvePlayback(
                        item,
                        PlaybackOptions(
                            startPositionMs = resume,
                            enableDirectPlay = true,
                            versionId = selectedVersion,
                        ),
                    )
                }
                coroutineContext.ensureActive()
                if (stopped || resolveGeneration.get() != generation) return@launch
                trace.record(PlaybackStartupTrace.Milestone.SOURCE_RESOLVED)
                _playbackSource.value = source
                logger.i(LogTag.PLAYER, "StartupTrace " + trace.summary())
                currentItem = item
                engine.setSubtitlePresentation(latestPreferences.subtitleStyle, latestPreferences.subtitleSizeSp)
                engine.play(
                    PlaybackSession(
                        serverId = serverId,
                        itemId = itemId,
                        itemTitle = item.title.ifBlank { itemTitle },
                        source = source,
                        resumePositionMs = resume,
                        itemType = item.type,
                        posterUrl = item.posterUrl,
                        trace = trace,
                        preferredAudioLanguages = sessionAudioLanguages(),
                        preferredTextLanguages = sessionTextLanguages(),
                        resumeSeekMode = if (latestPreferences.preciseResumeSeek) {
                            ResumeSeekMode.EXACT
                        } else {
                            ResumeSeekMode.KEYFRAME
                        },
                    )
                )
                scheduleTrackPreferenceApply(generation)

                if (!syncStarted) {
                    // engine.events 只允许被订阅一次：先 tap，再由 playbackEventBus 分发。
                    syncCoordinator.start(
                        progress = engine.progress,
                        events = playbackEventBus,
                        remoteIntervalMs = providerHandle?.progress?.remoteReportIntervalMs
                            ?: 10_000L,
                    )
                    startEventsTap()
                    syncStarted = true
                }
                // 字幕中心：同目录发现 + 匹配记忆回放（异步，不阻塞 Ready）。
                startSubtitleCenter(item, source)
                // 弹幕：本地优先、在线可选，异步加载，不阻塞 Ready。
                startDanmaku(item)
                if (!autoplay) autoplayBlocked = false
                _resolveState.value = ResolveState.Ready
                startWatchStats()
                if (currentTrace === trace) PlaybackNetworkTraceRegistry.set(null)
            } catch (e: CancellationException) {
                if (currentTrace === trace) PlaybackNetworkTraceRegistry.set(null)
                throw e
            } catch (e: Exception) {
                if (autoplay) autoplayBlocked = true
                if (stopped || resolveGeneration.get() != generation) return@launch
                trace.record(PlaybackStartupTrace.Milestone.FAILED)
                trace.putMetadata("failedStage", "SOURCE_RESOLVED")
                logger.w(LogTag.PLAYER, "StartupTrace " + trace.summary())
                PlaybackNetworkTraceRegistry.set(null)
                logger.w(LogTag.PLAYER, "播放解析失败 serverId=$serverId itemId=$itemId", e)
                _resolveState.value = ResolveState.Failed(userMessage(e))
            }
        }
    }

    /**
     * 播放解析的瞬时错误重试：只对网络类/服务端临时错误重试一次。
     *
     * 连播（autoplay=true）不重试：连播切换失败过一次就整轮停住，避免失败后连环跳集。
     * 重试延迟可取消：用户退出或发起新一轮 resolve 时旧任务随协程取消。
     */
    private suspend fun <T> withResolveRetry(autoplay: Boolean, block: suspend () -> T): T {
        if (autoplay) return block()
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!PlaybackResolveRetryPolicy.shouldRetry(e, attempt)) throw e
                attempt++
                logger.w(
                    LogTag.PLAYER,
                    "播放解析瞬时失败，${PlaybackResolveRetryPolicy.RETRY_DELAY_MS}ms 后重试（第 $attempt 次）",
                    e,
                )
                delay(PlaybackResolveRetryPolicy.RETRY_DELAY_MS)
            }
        }
    }

    /**
     * 只订阅一次 [PlaybackEnginePort.events]，再分发到 [playbackEventBus]。
     *
     * SwitchablePlaybackEngine 的 events 是 Channel.receiveAsFlow()（单消费者）：
     * 连播逻辑若直接再 collect 一次，ProgressSyncCoordinator 会丢事件（Pause/Seek/Ended 的 flush）。
     */
    private fun startEventsTap() {
        if (eventsTapStarted) return
        eventsTapStarted = true
        viewModelScope.launch {
            engine.events.collect { event ->
                playbackEventBus.emit(event)
                if (event.kind == PlaybackEvent.Ended) {
                    val owner = event.progress
                    if (owner == null || (owner.serverId == serverId && owner.itemId == currentItem?.id)) {
                        onPlaybackEnded()
                    }
                }
            }
        }
    }

    /**
     * 播放结束：能连播就安排下一集；确实没有下一集时，按完成策略在宽限期后请求自动退出。
     *
     * 关掉 autoPlayNextEpisode、不是剧集、拿不到 seriesId、或已经是末集，都归入 NO_NEXT；
     * 同一集重复 Ended 只处理一次；切换失败过一次就整轮停住（autoplayBlocked），避免失败后连环跳集。
     * 退出信号仍由 UI 走既有 exitPlayer -> stopAndFlush 路径（ADR-023），不绕过 final flush。
     */
    private fun onPlaybackEnded() {
        if (stopped || autoplayBlocked || autoplayInFlight) return
        val played = currentItem ?: return
        if (played.id == autoplayHandledItemId) return
        autoplayHandledItemId = played.id
        autoplayInFlight = true
        autoplayJob = viewModelScope.launch {
            try {
                val outcome = if (latestPreferences.autoPlayNextEpisode && played.type == MediaType.EPISODE) {
                    advanceToNextEpisode(played)
                } else {
                    AdvanceOutcome.NO_NEXT
                }
                if (outcome == AdvanceOutcome.NO_NEXT) requestAutoExit(played)
            } finally {
                autoplayInFlight = false
            }
        }
    }

    /**
     * 取下一集并复用既有加载路径重播：同季优先，本季播完则跨季取下一季第一集。
     *
     * 不新写一套播放流程：改 itemId、清空启动快照后直接走 [resolveInternal]，
     * 由它完成 detail → resume → resolvePlayback → engine.play → 字幕中心。
     */
    private suspend fun advanceToNextEpisode(finished: MediaItem): AdvanceOutcome {
        val library = handle?.library ?: return AdvanceOutcome.NO_NEXT
        // 详情页直传的启动快照只有 type/title，缺 seriesId/seasonId/集号：
        // 缺了这层元数据跨季判断无从下手（连播会静默失效），先补一次 detail。
        val played = hydrateEpisodeMetadata(finished)
        val seriesId = played.seriesId?.takeIf { it.isNotBlank() } ?: return AdvanceOutcome.NO_NEXT
        val seasons = runCatching { library.getSeasons(seriesId) }.getOrNull().orEmpty()
        val currentSeasonEpisodes = played.seasonId
            ?.let { seasonId -> runCatching { library.getEpisodes(seasonId) }.getOrNull() }
            .orEmpty()
        var nextEpisodeId = UpNextResolver.nextInSeason(
            episodes = currentSeasonEpisodes,
            currentEpisodeId = played.id,
            currentEpisodeNumber = played.episodeNumber,
        )?.id
        if (nextEpisodeId == null) {
            for (season in UpNextResolver.followingSeasons(seasons, played.seasonId, played.seasonNumber)) {
                val episodes = runCatching { library.getEpisodes(season.id) }.getOrNull().orEmpty()
                val first = UpNextResolver.firstEpisode(episodes) ?: continue
                nextEpisodeId = first.id
                break
            }
        }
        val targetId = nextEpisodeId ?: return AdvanceOutcome.NO_NEXT
        if (stopped) return AdvanceOutcome.FAILED
        logger.i(LogTag.PLAYER, "自动连播 serverId=$serverId from=$itemId to=$targetId")
        // 条目 141：换集前先结算上一集的观影会话，避免串集/少算。
        watchStatsRecorder?.finish()
        itemId = targetId
        // 启动快照属于上一集：不清空会把上一集的 type/runtime/poster/container 套到新一集。
        launchType = ""
        launchRuntime = ""
        launchPoster = ""
        launchContainer = ""
        // 版本属于上一集：不清空会把上一集的 MediaSourceId 套到新一集（服务端会拒绝）。
        selectedVersion = null
        _selectedVersionId.value = null
        _versions.value = emptyList()
        versionsLoaded = false
        resolveInternal(autoplay = true)
        return AdvanceOutcome.STARTED
    }

    /** 连播尝试的结果：只有确实没有下一集时才允许走「播放完成自动退出」。 */
    private enum class AdvanceOutcome { STARTED, NO_NEXT, FAILED }

    /**
     * 播放完成自动退出（审计 #46）：先留宽限期让用户重播/返回，超时且仍未退出才发出信号。
     *
     * 音频/直播不参与（见 [PlaybackCompletionPolicy]）：音频保留队列语义，直播没有自然结尾。
     * 显式退出走 stopAndFlush 已取消本协程，因此 stopped 判定只是兜底。
     */
    private suspend fun requestAutoExit(played: MediaItem) {
        if (!PlaybackCompletionPolicy.shouldAutoExit(played.type)) return
        delay(PlaybackCompletionPolicy.AUTO_EXIT_GRACE_MS)
        if (stopped) return
        logger.i(LogTag.PLAYER, "播放完成自动退出 serverId=$serverId itemId=${played.id}")
        _completionExit.tryEmit(Unit)
    }

    /** 用 detail 补齐快照缺的季/集元数据（已有 seriesId+seasonId 时零额外请求）。 */
    private suspend fun hydrateEpisodeMetadata(item: MediaItem): MediaItem {
        if (!item.seriesId.isNullOrBlank() && !item.seasonId.isNullOrBlank()) return item
        val detail = handle?.detail ?: return item
        return runCatching { detail.getItemDetail(item.id).item }
            .getOrNull()
            ?.takeIf { it.type == MediaType.EPISODE }
            ?: item
    }

    private fun updateArtworkPalette(url: String?) {
        artworkUrl = url
        if (url.isNullOrBlank()) {
            _artworkPalette.value = null
            return
        }
        val expectedUrl = url
        viewModelScope.launch {
            val palette = artworkPaletteLoader.load(
                artworkKey = "$serverId:$itemId:$expectedUrl",
                url = expectedUrl,
            )
            // Keep the previous resolved palette while a replacement loads or fails. This avoids
            // a preset -> artwork -> preset flash during retries and rejects late results.
            if (artworkUrl == expectedUrl && palette != null) _artworkPalette.value = palette
        }
    }

    /**
     * 显式退出状态机（ADR-023）：保证退出时本地快照与远端上报不丢。
     *
     * 顺序：暂停读取 position（engine.stop，发出 Stopped）→ 生成最终进度 →
     * 停止协调器（禁止 final 之后的新 remote work）→ final flush
     * （远端 final 上报短超时，不阻塞退出；Jellyfin 走 /Sessions/Playing/Stopped）→
     * 释放播放器。幂等：可被返回按钮与 onDispose 兜底重复调用。
     */
    /**
     * 条目 141：把引擎播放采样喂给观影统计记录器，并周期落盘。
     *
     * 只在进入 Ready 后启动（拿到真实 title/duration）；引擎 uiState 是 StateFlow，
     * 启动即读到当前值。周期 checkpoint 使用同一会话 id Upsert，不会产生重复记录。
     */
    private fun startWatchStats() {
        val recorder = watchStatsRecorder ?: return
        if (watchStatsJob != null) return
        watchStatsJob = viewModelScope.launch {
            launch {
                engine.uiState.collect { ui ->
                    recorder.onSample(
                        serverId = serverId,
                        itemId = itemId,
                        itemTitle = currentItem?.title ?: itemTitle,
                        itemType = (currentItem?.type ?: MediaType.OTHER).name,
                        positionMs = ui.positionMs,
                        durationMs = ui.durationMs,
                        // 缓冲期间不计入观看时长（isPlaying 可能因缓冲短暂为 false）。
                        isPlaying = ui.isPlaying && !ui.isBuffering,
                        speed = ui.speed,
                    )
                }
            }
            launch {
                while (true) {
                    delay(30_000L)
                    recorder.checkpoint()
                }
            }
        }
    }

    suspend fun stopAndFlush() {
        if (stopped) { stopCompleted.await(); return }
        stopped = true
        resolveGeneration.incrementAndGet()
        resolveJob?.cancel()
        autoplayJob?.cancel()
        trackPreferenceJob?.cancel()
        invalidateSubtitleSession()
        withContext(NonCancellable + Dispatchers.Main.immediate) {
            try {
                val finalProgress = engine.stop()
                // 条目 141：用引擎最终快照收尾观影会话（更新 positionEnd/完成态），再落盘。
                watchStatsRecorder?.let { recorder ->
                    val ui = engine.uiState.value
                    recorder.onSample(
                        serverId = serverId,
                        itemId = itemId,
                        itemTitle = currentItem?.title ?: itemTitle,
                        itemType = (currentItem?.type ?: MediaType.OTHER).name,
                        positionMs = finalProgress?.positionMs ?: ui.positionMs,
                        durationMs = finalProgress?.durationMs ?: ui.durationMs,
                        isPlaying = false,
                        speed = ui.speed,
                    )
                    recorder.finish()
                }
                // Stop periodic work before draining accepted local writes and the bounded
                // final report. Navigation cancellation must not strand the native engine.
                syncCoordinator.stop()
                subtitleMemoryWrites.toList().forEach { it.join() }
                syncCoordinator.flushFinal(finalProgress)
            } finally {
                syncCoordinator.stop()
                try { engine.release() } finally { stopCompleted.complete(Unit) }
            }
        }
    }

    /** 异步兜底入口（PlayerScreen onDispose 使用；返回按钮走 [stopAndFlush] 同步流程）。 */
    fun stopAndFlushAsync() {
        viewModelScope.launch { stopAndFlush() }
    }

    private fun userMessage(e: Exception): String = when (e) {
        is ProviderException -> e.message ?: "播放失败"
        else -> "播放失败，请重试"
    }

    override fun onCleared() {
        resolveGeneration.incrementAndGet()
        resolveJob?.cancel()
        autoplayJob?.cancel()
        watchStatsJob?.cancel()
        // 周期 checkpoint 已落盘；此处只清理未结算的内存累加，避免下一会话串数据。
        watchStatsRecorder?.reset()
        trackPreferenceJob?.cancel()
        invalidateSubtitleSession()
        // 兜底：若未走 stopAndFlush（如进程销毁/异常路径），确保停止采样并释放资源。
        if (!stopped) {
            stopped = true
            try { engine.stop(); syncCoordinator.stop() }
            finally { try { engine.release() } finally { stopCompleted.complete(Unit) } }
        }
        super.onCleared()
    }
}

/** 等待新一集轨道发现的上限；超时表示容器没有可恢复的轨道，放弃本次重放。 */
private const val TRACK_PREFERENCE_TIMEOUT_MS = 10_000L

/** 语言标签收敛到语言子标签，并统一常见 ISO 639-2 三字码，便于跨引擎比较。 */
private fun languageKey(tag: String?): String? {
    val key = tag?.substringBefore('-')?.trim()?.lowercase() ?: return null
    return when (key) {
        "zho", "chi" -> "zh"
        "eng" -> "en"
        "jpn" -> "ja"
        "kor" -> "ko"
        else -> key.ifEmpty { null }
    }
}
