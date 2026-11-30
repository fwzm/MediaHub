package com.mediahub.player.engine

import android.view.Surface
import androidx.media3.common.text.CueGroup
import com.mediahub.core.logging.LogTag
import com.mediahub.core.logging.Logger
import com.mediahub.core.network.PlaybackError
import com.mediahub.model.PlaybackEngineMode
import com.mediahub.model.PlaybackProgress
import com.mediahub.model.PlaybackSource
import com.mediahub.player.compatibility.DevicePlaybackAssessment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/**
 * 双内核引擎门面（U3-A）：对外是单个 [PlaybackEnginePort]，内部按
 * [PlaybackEngineSelector] 选 Media3 / mpv，并在 AUTO 模式下对 Media3 的
 * 失败（Source/解码器错误、有轨无声）自动降级 mpv——保存当前位置后同位置重播。
 *
 * UI / ViewModel / ProgressSyncCoordinator 只订阅本门面的流，引擎切换对它们透明：
 * - uiState / progress / events / subtitleCues / downloadSpeedBps / audioBands 均由当前内部引擎转发；
 * - 引擎切换后转发协程重启，订阅方无需重订。
 *
 * 降级触发条件（仅 AUTO + 当前 Media3 + 本会话未降级过）：
 * - 播放错误属于 mpv 可能救回的类型（解码器 / 不支持编码 / 解析未知错误）；
 *   网络类（超时/DNS/TLS/HTTP 4xx/DRM）不降级——mpv 用同一网络栈救不回。
 * - 有音轨但持续无音频输出信号（audioFormatMime 一直为 null，经宽限期确认）。
 *
 * 降级时把签名写入 [EnginePreferenceHistory]，后续同签名直接选 mpv。
 */
class SwitchablePlaybackEngine(
    private val scope: CoroutineScope,
    private val media3Factory: PlaybackEngineCreator,
    private val mpvFactory: PlaybackEngineCreator,
    private val history: EnginePreferenceHistory,
    private val modeProvider: () -> PlaybackEngineMode,
    private val logger: Logger,
    /** 无声判据宽限期（ms）：音轨就绪后等待 audioFormatMime 出现的时间。 */
    private val audioSilentGraceMs: Long = 2_000L,
    /**
     * 设备能力评估（ADR-042）：把"设备能不能解这个流"作为**可执行的选路证据**。
     *
     * 实现必须是同步、无 I/O 的（只读设备能力缓存快照）——本回调在 play() 的同步路径上
     * 调用，不得引入网络或磁盘访问；抛出的任何异常等价于 UNKNOWN，绝不阻断播放。
     */
    private val deviceAssessmentProvider: (PlaybackSource) -> DevicePlaybackAssessment =
        { DevicePlaybackAssessment.UNKNOWN },
) : PlaybackEnginePort {

    private val _engineKind = MutableStateFlow(EngineKind.MEDIA3)
    /** 当前内部引擎种类（UI 可展示）。 */
    val engineKind: StateFlow<EngineKind> = _engineKind.asStateFlow()

    private val _switching = MutableStateFlow(false)
    /** 正在切换兼容播放模式（UI 顶部提示）。 */
    val switching: StateFlow<Boolean> = _switching.asStateFlow()

    private val _uiState = MutableStateFlow(PlaybackUiState())
    override val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val _progress = MutableSharedFlow<PlaybackProgress>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val progress: SharedFlow<PlaybackProgress> = _progress.asSharedFlow()

    private val _events = Channel<PlaybackEventMessage>(Channel.UNLIMITED)
    override val events: Flow<PlaybackEventMessage> = _events.receiveAsFlow()

    private val _subtitleCues = MutableStateFlow<CueGroup?>(null)
    override val subtitleCues: StateFlow<CueGroup?> = _subtitleCues.asStateFlow()

    private val _downloadSpeedBps = MutableStateFlow(0L)
    override val downloadSpeedBps: StateFlow<Long> = _downloadSpeedBps.asStateFlow()

    private val _cacheReadSpeedBps = MutableStateFlow(0L)
    override val cacheReadSpeedBps: StateFlow<Long> = _cacheReadSpeedBps.asStateFlow()

    private val _isReadingFromCache = MutableStateFlow(false)
    override val isReadingFromCache: StateFlow<Boolean> = _isReadingFromCache.asStateFlow()

    private val _audioBands = MutableStateFlow<AudioBandLevels?>(null)
    override val audioBands: StateFlow<AudioBandLevels?> = _audioBands.asStateFlow()

    private val stateLock = Any()
    private var current: PlaybackEnginePort? = null
    private var forwardJob: Job? = null
    private var audioForwardJob: Job? = null
    private var media3WatchJob: Job? = null
    private var fallbackJob: Job? = null
    private var session: PlaybackSession? = null
    private var sessionGeneration = 0L
    private var subtitleOperation = 0L
    private var attachedSurface: Surface? = null
    private var fellBackThisSession = false
    /** 本 session 是否已经为重绑 Surface 尝试过一次（缺陷 47，防止无限重试）。 */
    private var surfaceRecoveryAttempted = false
    private var released = false
    private var requestedPlayWhenReady: Boolean? = null // stateLock; retained across replacement gap
    /** UI 的采样需求意图；引擎切换后必须原样重施给新引擎。 */
    private var audioSpectrumEnabled = false
    private var subtitleStyle = com.mediahub.model.SubtitleStyle()
    private var subtitleSizeSp = 18

    override val kind: EngineKind
        get() = current?.kind ?: EngineKind.MEDIA3

    override fun attachSurface(surface: Surface?) {
        attachedSurface = surface
        current?.attachSurface(surface)
    }

    override fun play(session: PlaybackSession) {
        val generation = synchronized(stateLock) {
            if (released) return
            // A pending fallback belongs to the previous session. Cancel it and invalidate its
            // generation before selecting/starting the new engine.
            fallbackJob?.cancel()
            surfaceRecoveryAttempted = false
            fallbackJob = null
            sessionGeneration += 1
            this.session = session
            requestedPlayWhenReady = session.startPaused?.not()
            fellBackThisSession = false
            // 新会话不携带上一会话的字幕状态（匹配记忆由 ViewModel 层重放）。
            subtitleOperation++
            activeExternalSubtitle = null
            activeSubtitleOffsetMs = 0L
            _switching.value = false
            sessionGeneration
        }
        session.trace?.record(PlaybackStartupTrace.Milestone.ENGINE_SELECTION_STARTED)
        val mode = modeProvider()
        // ADR-042：设备证据评估为同步纯计算（读缓存快照）。异常 → UNKNOWN，不阻断播放。
        val deviceAssessment = runCatching { deviceAssessmentProvider(session.source) }
            .getOrDefault(DevicePlaybackAssessment.UNKNOWN)
        val selection = PlaybackEngineSelector.select(
            source = session.source,
            mode = mode,
            mpvPreferredSignatures = history.mpvPreferredSignatures(),
            device = deviceAssessment,
        )
        logger.i(LogTag.PLAYER, "引擎选择 kind=${selection.kind} mode=$mode reason=${selection.reason}")
        session.trace?.let { t ->
            t.record(PlaybackStartupTrace.Milestone.ENGINE_SELECTED)
            t.putMetadata("engine", selection.kind.name)
            t.putMetadata("signature", CompatibilitySignature.from(session.source).key)
            t.putMetadata("selectorReason", selection.reason)
            deviceAssessment.traceMetadata().forEach { (key, value) -> t.putMetadata(key, value) }
        }
        startEngine(selection.kind, session, generation)
    }

    override fun togglePlayPause() {
        val engine = synchronized(stateLock) {
            if (released || session == null) return
            val active = current
            if (active == null) {
                val play = !(requestedPlayWhenReady ?: _uiState.value.playWhenReady)
                requestedPlayWhenReady = play
                _uiState.value = _uiState.value.copy(playWhenReady = play)
            } else requestedPlayWhenReady = null
            active
        }
        engine?.togglePlayPause()
        synchronized(stateLock) {
            if (!released && current === engine && engine != null) requestedPlayWhenReady = engine.uiState.value.playWhenReady
        }
    }

    override fun setPlayWhenReady(play: Boolean) {
        val engine = synchronized(stateLock) {
            if (released || session == null) return
            requestedPlayWhenReady = play
            _uiState.value = _uiState.value.copy(playWhenReady = play)
            current
        }
        engine?.setPlayWhenReady(play)
    }

    override fun seekTo(positionMs: Long, mode: SeekMode) {
        current?.seekTo(positionMs, mode)
    }

    override fun setSpeed(speed: Float) {
        current?.setSpeed(speed)
    }

    override fun selectAudioTrack(selection: TrackSelection?): TrackSelectionResult {
        val engine = synchronized(stateLock) { if (released) return TrackSelectionResult.ENGINE_NOT_READY; current }
            ?: return TrackSelectionResult.ENGINE_NOT_READY
        if (!engine.isTrackSelectionCurrent(selection)) return TrackSelectionResult.STALE
        if (!synchronized(stateLock) { !released && current === engine }) {
            return TrackSelectionResult.STALE
        }
        return engine.selectAudioTrack(selection)
    }

    override fun isTrackSelectionCurrent(selection: TrackSelection?): Boolean {
        val engine = synchronized(stateLock) { if (released) return false; current }
        // Off is valid during a replacement gap and must still cancel pending subtitles.
        if (selection == null) return true
        return engine?.isTrackSelectionCurrent(selection) == true &&
            synchronized(stateLock) { !released && current === engine }
    }

    override fun setSubtitlePresentation(style: com.mediahub.model.SubtitleStyle, sizeSp: Int) {
        val engine = synchronized(stateLock) {
            if (released) return
            subtitleStyle = style
            subtitleSizeSp = sizeSp
            current
        }
        engine?.setSubtitlePresentation(style, sizeSp)
    }

    override fun selectSubtitleTrack(selection: TrackSelection?): TrackSelectionResult {
        val expected = synchronized(stateLock) { if (released) return TrackSelectionResult.ENGINE_NOT_READY; current }
            ?: return TrackSelectionResult.ENGINE_NOT_READY
        if (selection != null && !expected.isTrackSelectionCurrent(selection)) {
            return TrackSelectionResult.STALE
        }
        return synchronized(stateLock) {
            if (released || (selection != null && current !== expected)) {
                return TrackSelectionResult.STALE
            }
            subtitleOperation++
            activeExternalSubtitle = null
            expected.selectSubtitleTrack(selection)
        }
    }

    /** 外挂字幕能力 = 当前引擎的能力如实上报；无引擎时双双不支持。 */
    override val subtitleCapabilities: SubtitleCapabilities
        get() = current?.subtitleCapabilities ?: SubtitleCapabilities(externalLoad = false, offsetAdjust = false)

    override val subtitleOffsetMs: Long
        get() = current?.subtitleOffsetMs ?: 0L

    override suspend fun loadExternalSubtitle(subtitle: ExternalSubtitle): Boolean {
        val engine: PlaybackEnginePort
        val expectedSession: PlaybackSession
        val generation: Long
        val operation: Long
        synchronized(stateLock) {
            if (released) return false
            engine = current ?: return false
            expectedSession = session ?: return false
            generation = sessionGeneration
            operation = ++subtitleOperation
        }
        val accepted = engine.loadExternalSubtitle(subtitle)
        return synchronized(stateLock) {
            if (!accepted || subtitleOperation != operation || !isCurrentSessionLocked(expectedSession, generation, engine)) return@synchronized false
            activeExternalSubtitle = subtitle
            true
        }
    }

    override fun setSubtitleOffset(offsetMs: Long): Boolean {
        val engine: PlaybackEnginePort
        val generation: Long
        synchronized(stateLock) {
            if (released || session == null) return false
            engine = current ?: return false
            generation = sessionGeneration
        }
        val accepted = engine.setSubtitleOffset(offsetMs)
        return synchronized(stateLock) {
            if (!accepted || current !== engine || sessionGeneration != generation || released || session == null) return@synchronized false
            activeSubtitleOffsetMs = engine.subtitleOffsetMs
            true
        }
    }

    private var activeExternalSubtitle: ExternalSubtitle? = null
    private var activeSubtitleOffsetMs = 0L

    /**
     * 引擎切换（AUTO 降级 mpv）后，把字幕会话状态原样重施（与倍速/频谱同一纪律）：
     * - 已加载的外挂字幕 → 新引擎重载；mpv sub-add 失败时如实放弃（不阻塞降级流程）；
     * - 偏移 → 新引擎支持才重放。
     */
    private suspend fun reapplySubtitleState(
        engine: PlaybackEnginePort,
        expectedSession: PlaybackSession,
        generation: Long,
        operation: Long,
        subtitle: ExternalSubtitle?,
        offset: Long,
    ) {
        fun currentIntent() = synchronized(stateLock) {
            subtitleOperation == operation && isCurrentSessionLocked(expectedSession, generation, engine)
        }
        if (!currentIntent()) return
        if (subtitle != null) engine.loadExternalSubtitle(subtitle)
        if (!currentIntent()) return
        if (offset != 0L) engine.setSubtitleOffset(offset)
    }

    override fun setAudioSpectrumEnabled(enabled: Boolean) {
        if (released) return
        audioSpectrumEnabled = enabled
        val engine = current
        if (!enabled) {
            audioForwardJob?.cancel()
            audioForwardJob = null
            _audioBands.value = null
            engine?.setAudioSpectrumEnabled(false)
            return
        }
        engine?.let {
            it.setAudioSpectrumEnabled(true)
            startAudioBandForwarding(it)
        }
    }

    override fun retryAudioSpectrumCapture() {
        if (audioSpectrumEnabled) current?.retryAudioSpectrumCapture()
    }

    override fun stop(): PlaybackProgress? {
        val engine = synchronized(stateLock) {
            invalidatePendingFallbackLocked()
            media3WatchJob?.cancel()
            media3WatchJob = null
            session = null
            subtitleOperation++
            activeExternalSubtitle = null
            activeSubtitleOffsetMs = 0L
            current
        }
        val finalProgress = engine?.stop()
        synchronized(stateLock) {
            audioForwardJob?.cancel()
            audioForwardJob = null
        }
        _audioBands.value = null
        return finalProgress
    }

    override fun release() {
        val engine = synchronized(stateLock) {
            if (released) return
            released = true
            invalidatePendingFallbackLocked()
            forwardJob?.cancel()
            audioForwardJob?.cancel()
            media3WatchJob?.cancel()
            session = null
            subtitleOperation++
            activeExternalSubtitle = null
            activeSubtitleOffsetMs = 0L
            val old = current
            current = null
            old
        }
        engine?.release()
        _audioBands.value = null
    }

    // ---- 内部 ----

    private fun startEngine(
        kind: EngineKind,
        session: PlaybackSession,
        expectedGeneration: Long,
        expectedSession: PlaybackSession = session,
    ) {
        var started: PlaybackEnginePort? = null
        synchronized(stateLock) {
            if (!isCurrentSessionLocked(expectedSession, expectedGeneration)) return

            // 新媒体会话必须释放旧引擎（连同其 Visualizer/audio session），再建立新转发链。
            current?.let { previous ->
                forwardJob?.cancel()
                audioForwardJob?.cancel()
                media3WatchJob?.cancel()
                current = null
                previous.stop()
                previous.release()
            }
            val engine = (if (kind == EngineKind.MPV) mpvFactory else media3Factory).create(scope)
            started = engine
            current = engine
            _engineKind.value = kind
            // 切引擎后清空旧错误/轨道状态，避免 Media3 的错误残留显示在 mpv 上
            _uiState.value = PlaybackUiState(durationMs = session.source.durationMs ?: 0, mediaTitle = session.itemTitle)
            _audioBands.value = null
            forwardJob?.cancel()
            forwardJob = scope.launch {
                launch { engine.uiState.collect { _uiState.value = it } }
                launch { engine.progress.collect { _progress.tryEmit(it) } }
                launch { engine.events.collect { _events.trySend(it) } }
                launch { engine.subtitleCues.collect { _subtitleCues.value = it } }
                launch { engine.downloadSpeedBps.collect { _downloadSpeedBps.value = it } }
                launch { engine.cacheReadSpeedBps.collect { _cacheReadSpeedBps.value = it } }
                launch { engine.isReadingFromCache.collect { _isReadingFromCache.value = it } }
            }
            audioForwardJob?.cancel()
            audioForwardJob = null
            engine.setAudioSpectrumEnabled(audioSpectrumEnabled)
            engine.setSubtitlePresentation(subtitleStyle, subtitleSizeSp)
            if (audioSpectrumEnabled) startAudioBandForwarding(engine)
            if (kind == EngineKind.MEDIA3) {
                media3WatchJob = scope.launch { watchMedia3Failure(engine) }
            } else {
                media3WatchJob = null
            }
            attachedSurface?.let { engine.attachSurface(it) }
            engine.play(requestedPlayWhenReady?.let { session.copy(startPaused = !it) } ?: session)
        }
        // 降级切换后的字幕会话状态重施（外挂字幕重载/偏移重放）；异步，不阻塞起播。
        started?.let { engine ->
            synchronized(stateLock) {
                if (!isCurrentSessionLocked(expectedSession, expectedGeneration, engine)) return@let
                val operation = subtitleOperation
                val subtitle = activeExternalSubtitle
                val offset = activeSubtitleOffsetMs
                scope.launch { reapplySubtitleState(engine, expectedSession, expectedGeneration, operation, subtitle, offset) }
            }
        }
    }

    private fun startAudioBandForwarding(engine: PlaybackEnginePort) {
        audioForwardJob?.cancel()
        _audioBands.value = null
        audioForwardJob = scope.launch {
            engine.audioBands.collect { levels ->
                if (current === engine && audioSpectrumEnabled && !released) {
                    _audioBands.value = levels
                }
            }
        }
    }

    /** 仅监听"由本 engine 实例引发的"失败；引擎切换后旧实例的流不再触发降级。 */
    private suspend fun watchMedia3Failure(engine: PlaybackEnginePort) = coroutineScope {
        // 错误与无声监听同属一个可取消 job；session 切换、stop、release 时一起退出。
        launch {
            engine.uiState.collect { state ->
                if (current !== engine || released || fellBackThisSession) return@collect
                if (modeProvider() != PlaybackEngineMode.AUTO) return@collect
                val error = state.error ?: return@collect
                // 缺陷 47：共享纹理/表面创建失败先尝试重绑 Surface（摘除→重挂→原位重播），
                // 仍失败才降级 mpv；重绑只做一次，避免错误流抖动造成无限循环。
                if (error.code == PlaybackError.Code.SURFACE_ERROR && trySurfaceRecovery(engine)) {
                    return@collect
                }
                if (error.code in FALLBACK_ERROR_CODES) {
                    fallbackToMpv(engine, "播放错误 ${error.code.name}")
                }
            }
        }
        launch {
            val audioSilent = engine.uiState.map {
                it.audioTracks.isNotEmpty() && it.audioFormatMime == null && it.isPlaying && !it.isBuffering
            }
            audioSilent.collectLatest { silent ->
                if (!silent || released || fellBackThisSession || current !== engine) return@collectLatest
                if (modeProvider() != PlaybackEngineMode.AUTO) return@collectLatest
                delay(audioSilentGraceMs)
                if (released || fellBackThisSession || current !== engine) return@collectLatest
                val state = engine.uiState.value
                val stillSilent = state.audioTracks.isNotEmpty() &&
                    state.audioFormatMime == null && state.isPlaying && !state.isBuffering
                if (stillSilent) {
                    fallbackToMpv(
                        engine,
                        "有音轨但无音频输出（${state.audioTracks.firstOrNull()?.codec ?: "?"}）",
                    )
                }
            }
        }
    }

    /**
     * 摘除并重挂当前 Surface，然后在原位置恢复播放意图（缺陷 47）。
     * 返回 true 表示已发起恢复；false 表示没有 Surface 或本 session 已尝试过。
     */
    private fun trySurfaceRecovery(engine: PlaybackEnginePort): Boolean {
        val surface = synchronized(stateLock) {
            if (surfaceRecoveryAttempted || released || current !== engine) return false
            val s = attachedSurface ?: return false
            surfaceRecoveryAttempted = true
            s
        }
        val position = engine.uiState.value.positionMs
        val play = engine.uiState.value.playWhenReady
        scope.launch {
            engine.attachSurface(null)
            delay(SURFACE_REATTACH_DELAY_MS)
            if (released || current !== engine) return@launch
            engine.attachSurface(surface)
            engine.seekTo(position, SeekMode.COMMIT)
            engine.setPlayWhenReady(play)
        }
        return true
    }

    private fun fallbackToMpv(failedEngine: PlaybackEnginePort, reason: String) {
        val fallbackGeneration: Long
        val s: PlaybackSession
        synchronized(stateLock) {
            if (fellBackThisSession || released || current !== failedEngine) return
            s = session ?: return
            fallbackGeneration = sessionGeneration
            fellBackThisSession = true
            fallbackJob?.cancel()
        }
        _switching.value = true
        val launched = scope.launch {
            try {
                if (!isCurrentSession(s, fallbackGeneration, failedEngine)) return@launch
                history.recordMedia3Failure(CompatibilitySignature.from(s.source).key)
                if (!isCurrentSession(s, fallbackGeneration, failedEngine)) return@launch
                // 保存当前位置（先取 stop() 返回值，兜底 uiState）
                // G3：**必须在 stop() 之前**读取暂停意图 —— stop() 会把引擎状态重置为
                // 「已停止」，之后再读就永远是"未在播放"，降级会把暂停的会话重新播起来。
                val wasPaused = synchronized(stateLock) {
                    requestedPlayWhenReady?.not() ?: failedEngine.uiState.value.playWhenReady.not()
                }
                val position = failedEngine.stop()?.positionMs
                    ?: _uiState.value.positionMs
                if (!isCurrentSession(s, fallbackGeneration, failedEngine)) {
                    failedEngine.release()
                    return@launch
                }
                synchronized(stateLock) {
                    if (!isCurrentSessionLocked(s, fallbackGeneration, failedEngine)) {
                        failedEngine.release()
                        return@launch
                    }
                    forwardJob?.cancel()
                    audioForwardJob?.cancel()
                    media3WatchJob?.cancel()
                    current = null
                }
                _audioBands.value = null
                failedEngine.release()
                logger.i(
                    LogTag.PLAYER,
                    "自动降级 mpv reason=$reason resumeMs=$position signature=${CompatibilitySignature.from(s.source).key}",
                )
                startEngine(
                    EngineKind.MPV,
                    s.copy(
                        startPositionMs = position.takeIf { it > 0 },
                        // G3：把暂停意图带给新引擎；不这么做，暂停中的会话会在降级后被重新起播。
                        startPaused = wasPaused,
                    ),
                    fallbackGeneration,
                    expectedSession = s,
                )
            } finally {
                synchronized(stateLock) {
                    if (sessionGeneration == fallbackGeneration) {
                        _switching.value = false
                        if (fallbackJob === coroutineContext[Job]) fallbackJob = null
                    }
                }
            }
        }
        synchronized(stateLock) {
            // The generation may have been invalidated before launch was installed (e.g. a fast
            // stop/replay on another dispatcher); cancel in that case instead of retaining it.
            if (sessionGeneration == fallbackGeneration && !released) {
                fallbackJob = launched
            } else {
                launched.cancel()
            }
        }
    }

    private fun invalidatePendingFallbackLocked() {
        fallbackJob?.cancel()
        fallbackJob = null
        sessionGeneration += 1
        fellBackThisSession = false
        _switching.value = false
    }

    private fun isCurrentSession(
        expectedSession: PlaybackSession,
        expectedGeneration: Long,
        expectedEngine: PlaybackEnginePort? = null,
    ): Boolean = synchronized(stateLock) {
        isCurrentSessionLocked(expectedSession, expectedGeneration, expectedEngine)
    }

    private fun isCurrentSessionLocked(
        expectedSession: PlaybackSession,
        expectedGeneration: Long,
        expectedEngine: PlaybackEnginePort? = null,
    ): Boolean = !released &&
        sessionGeneration == expectedGeneration &&
        session === expectedSession &&
        (expectedEngine == null || current === expectedEngine)

    companion object {
        const val SURFACE_REATTACH_DELAY_MS = 120L
        /**
         * mpv 可能救回的错误类型；网络/鉴权/DRM/HTTP 4xx/5xx 不降级——
         * mpv 走同一网络栈与同一份请求头/凭据，403/404/429/5xx 换内核救不回，
         * 只会把"权限或地址错误"掩盖成"兼容性失败"。
         */
        internal val FALLBACK_ERROR_CODES = setOf(
            PlaybackError.Code.DECODER_ERROR,
            PlaybackError.Code.UNSUPPORTED_CODEC,
            PlaybackError.Code.SURFACE_ERROR,
            PlaybackError.Code.UNKNOWN,
        )
    }
}
