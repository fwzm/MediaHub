package com.mediahub.feature.player

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.view.WindowManager
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.mediahub.model.AudioTrack
import com.mediahub.model.PlayerVisualPreset
import com.mediahub.model.SubtitleStyle
import com.mediahub.model.UserPreferences
import com.mediahub.model.VideoAspectMode
import com.mediahub.model.SubtitleTrack
import com.mediahub.feature.player.gesture.GestureSeekPreview
import com.mediahub.feature.player.gesture.GestureSpeedPreview
import com.mediahub.feature.player.gesture.PlayerGestureController
import com.mediahub.feature.player.gesture.GestureLevelPreview
import com.mediahub.feature.player.gesture.PlayerChromeInsets
import com.mediahub.feature.player.gesture.PlayerGestureLayer
import com.mediahub.feature.player.gesture.PlayerInsetPolicy
import com.mediahub.feature.player.gesture.PlayerLevelKind
import com.mediahub.feature.player.pip.PictureInPictureController
import com.mediahub.feature.player.pip.PictureInPicturePolicy
import com.mediahub.feature.player.pip.PictureInPictureSession
import com.mediahub.feature.player.pip.PictureInPictureSessionEntryPoint
import com.mediahub.feature.player.pip.PipCommand
import com.mediahub.core.ui.effects.PlayerVisualOverlay
import com.mediahub.core.ui.effects.PlayerVisualMaskConfig
import com.mediahub.core.ui.effects.PlayerVisualTestTags
import com.mediahub.core.ui.effects.PlayerVisualChromeBackground
import com.mediahub.core.ui.effects.PlayerVisualRenderRequest
import com.mediahub.core.ui.effects.PlayerVisualRuntimePolicy
import com.mediahub.core.ui.effects.PlayerVisualTheme
import com.mediahub.core.ui.effects.RendererBackend
import com.mediahub.core.ui.effects.RendererBackendSelector
import com.mediahub.core.ui.effects.SpectrumFrame
import com.mediahub.core.ui.effects.SpectrumProvider
import com.mediahub.core.ui.effects.FlowGlowClock
import com.mediahub.core.ui.effects.rememberFlowGlowClock
import com.mediahub.core.ui.effects.rememberPowerSaveMode
import com.mediahub.core.ui.effects.rememberReduceMotion
import com.mediahub.core.ui.theme.mediaHubSemanticColors
import com.mediahub.feature.player.danmaku.DanmakuCountBadge
import com.mediahub.feature.player.danmaku.DanmakuOverlay
import com.mediahub.feature.player.danmaku.DanmakuSheet
import com.mediahub.player.engine.AudioBandLevels
import com.mediahub.player.engine.EngineKind
import com.mediahub.player.engine.SeekMode
import com.mediahub.player.engine.TrackSelection
import dagger.hilt.android.EntryPointAccessors
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** 播放页：PlayerView + 自定义控制层。 */
@Composable
fun PlayerRoute(
    onBack: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resolve by viewModel.resolveState.collectAsStateWithLifecycle()
    val engineState by viewModel.engine.uiState.collectAsStateWithLifecycle()
    val engineSwitching by viewModel.engineSwitching.collectAsStateWithLifecycle()
    val storedPreferences by viewModel.preferences.collectAsStateWithLifecycle()
    val preferences = storedPreferences ?: UserPreferences()
    val serverDisplayName by viewModel.serverDisplayName.collectAsStateWithLifecycle()
    val serverIcon by viewModel.serverIcon.collectAsStateWithLifecycle()
    val downloadSpeedBps by viewModel.engine.downloadSpeedBps.collectAsStateWithLifecycle()
    val cacheReadSpeedBps by viewModel.engine.cacheReadSpeedBps.collectAsStateWithLifecycle()
    val isReadingFromCache by viewModel.engine.isReadingFromCache.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val subtitleCues by viewModel.engine.subtitleCues.collectAsStateWithLifecycle()
    val artworkPalette by viewModel.artworkPalette.collectAsStateWithLifecycle()
    val engineKind by viewModel.engineKind.collectAsStateWithLifecycle()
    val subtitleCenter by viewModel.subtitleCenter.collectAsStateWithLifecycle()
    val danmakuState by viewModel.danmakuState.collectAsStateWithLifecycle()
    val playbackSource by viewModel.playbackSource.collectAsStateWithLifecycle()
    val videoAspectMode by viewModel.videoAspectMode.collectAsStateWithLifecycle()
    val audioSpectrumBridge = rememberAudioSpectrumBridge(viewModel.engine.audioBands)

    // 兜底（系统返回手势/组合销毁）：异步 final flush；正常返回按钮走同步 stopAndFlush（ADR-023）。
    DisposableEffect(Unit) {
        onDispose { viewModel.stopAndFlushAsync() }
    }

    // 自动横屏 + 沉浸式系统栏（Phase Player UX）：进入保存原方向并应用，退出恢复。
    // 偏好异步加载（null=未加载），加载完成后 apply，避免主线程 runBlocking 读 DataStore。
    val context = LocalContext.current
    // 画中画（条目 30 / 31 / 113 / 123）：播放页只写入进程内会话，
    // 真正的进入与窗口动作由 MainActivity 与 PiP 广播接收器消费。
    val pipSession = remember(context) {
        val application = context.applicationContext
        // 仪器测试等宿主没有安装 Hilt 组件（Application 不是 GeneratedComponent）；
        // 此时退化为页面私有的空会话，PiP 仅在该宿主内不可用，播放本身不受影响。
        runCatching {
            EntryPointAccessors.fromApplication(
                application,
                PictureInPictureSessionEntryPoint::class.java,
            ).pictureInPictureSession()
        }.getOrElse { PictureInPictureSession() }
    }
    val pipSupported = remember(context) {
        PictureInPicturePolicy.isSupported(
            sdkInt = Build.VERSION.SDK_INT,
            hasSystemFeature = context.packageManager
                .hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE),
        )
    }
    val pipSessionState by pipSession.state.collectAsStateWithLifecycle()
    val inPictureInPicture = pipSessionState.inPictureInPicture
    DisposableEffect(pipSession) {
        onDispose { pipSession.clearPlayer() }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val lifecycleStarted = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val handleMediaAction by rememberUpdatedState<(MediaKeyAction) -> Unit> { action ->
        when (action) {
            MediaKeyAction.TOGGLE -> viewModel.engine.togglePlayPause()
            MediaKeyAction.PLAY -> viewModel.engine.setPlayWhenReady(true)
            MediaKeyAction.PAUSE -> viewModel.engine.setPlayWhenReady(false)
        }
    }
    val mediaSession = remember(context, viewModel.engine) {
        ForegroundMediaSessionController(AndroidForegroundMediaSessionPort(context)) { handleMediaAction(it) }
    }
    DisposableEffect(mediaSession, lifecycleOwner) {
        // A stopped window may defer Compose frames. Deactivate synchronously instead of
        // waiting for currentStateAsState to trigger a recomposition in that window.
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_STOP -> {
                    val latest = viewModel.engine.uiState.value
                    mediaSession.update(latest, latest.mediaTitle,
                        lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                            viewModel.resolveState.value is ResolveState.Ready)
                }
                Lifecycle.Event.ON_DESTROY -> mediaSession.close()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mediaSession.close()
        }
    }
    SideEffect {
        mediaSession.update(engineState, engineState.mediaTitle,
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && resolve is ResolveState.Ready)
    }
    val powerSaveMode = rememberPowerSaveMode(context)
    val reduceMotion = rememberReduceMotion(context)
    var recordAudioPermissionGranted by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var recordAudioPermissionRequested by rememberSaveable { mutableStateOf(false) }
    var recordAudioPermissionRequestArmed by rememberSaveable { mutableStateOf(false) }
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        recordAudioPermissionGranted = granted
    }
    LaunchedEffect(lifecycleState) {
        recordAudioPermissionGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }
    val activity = remember(context) { context.findActivity() }
    // 会话快照：MainActivity 据此决定后台是否自动进入 PiP，并据此刷新窗口标题/动作。
    // playWhenReady 代表播放意图（G3），缓冲瞬间的 isPlaying=false 不应关闭自动进入。
    LaunchedEffect(pipSession, engineState, state, resolve, storedPreferences) {
        pipSession.update { previous ->
            previous.copy(
                playerActive = true,
                autoPictureInPicture = storedPreferences?.autoPictureInPicture
                    ?: previous.autoPictureInPicture,
                isPlaying = engineState.playWhenReady && !engineState.isEnded,
                resolveReady = resolve is ResolveState.Ready,
                title = engineState.mediaTitle ?: state.mediaTitle,
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                // 切集瞬间新引擎还没报出尺寸：沿用上一集比例，避免 PiP 窗口先跳成 16:9 再跳回，
                // 这也会让字幕在切集瞬间发生一次可见位移（条目 137）。
                videoWidth = engineState.videoWidth.takeIf { it > 0 } ?: previous.videoWidth,
                videoHeight = engineState.videoHeight.takeIf { it > 0 } ?: previous.videoHeight,
            )
        }
    }
    val enterPictureInPicture: (() -> Unit)? = if (pipSupported) {
        {
            activity?.let { PictureInPictureController(it).enter(pipSession.state.value) }
        }
    } else {
        null
    }
    // 条目 123：PiP 窗口按钮经广播回到进程后，由这里翻译成真实播放操作。
    val latestPipPlayback by rememberUpdatedState(state)
    DisposableEffect(pipSession, viewModel.engine) {
        pipSession.setCommandHandler { command ->
            when (command) {
                PipCommand.REWIND, PipCommand.FORWARD -> {
                    val current = latestPipPlayback
                    PictureInPicturePolicy
                        .seekTargetMs(current.positionMs, current.durationMs, command)
                        ?.let { viewModel.engine.seekTo(it, SeekMode.COMMIT) }
                }

                PipCommand.TOGGLE_PLAY_PAUSE -> viewModel.engine.togglePlayPause()
            }
        }
        onDispose { pipSession.setCommandHandler(null) }
    }
    val requestRecordAudioAccess: () -> Unit = {
        when {
            recordAudioPermissionGranted -> viewModel.engine.retryAudioSpectrumCapture()
            recordAudioPermissionRequested || context.isRecordAudioPermanentlyDenied(activity) -> {
                context.openApplicationPermissionSettings()
            }
            else -> recordAudioPermissionRequestArmed = true
        }
    }
    val sysUiPrefs by viewModel.playerSystemUiPrefs.collectAsStateWithLifecycle()
    val versionSwitchAvailable by viewModel.versionSwitchAvailable.collectAsStateWithLifecycle()
    val versions by viewModel.versions.collectAsStateWithLifecycle()
    val selectedVersionId by viewModel.selectedVersionId.collectAsStateWithLifecycle()
    val sysUiController = remember(activity) { activity?.let { PlayerSystemUiController(it) } }
    LaunchedEffect(sysUiController, sysUiPrefs) {
        val prefs = sysUiPrefs ?: return@LaunchedEffect
        sysUiController?.enterPlayback(prefs.autoLandscape, prefs.immersiveBars)
    }
    DisposableEffect(sysUiController) {
        onDispose { sysUiController?.exitPlayback() }
    }

    // 条目 104：播放中保持屏幕常亮；暂停、解析失败或退出播放页时恢复系统锁屏行为。
    val keepScreenOn = KeepScreenOnPolicy.shouldKeepScreenOn(resolve, state.playWhenReady)
    DisposableEffect(activity, keepScreenOn) {
        val window = activity?.window
        if (keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (keepScreenOn) window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showVersionDialog by remember { mutableStateOf(false) }
    // 版本列表懒加载：打开面板时才向数据源要详情，避免拖慢起播。
    LaunchedEffect(showVersionDialog) {
        if (showVersionDialog) viewModel.loadVersions()
    }
    var showVisualEffectsSettings by remember { mutableStateOf(false) }
    var showInfoPanel by remember { mutableStateOf(false) }
    var showDanmakuPanel by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // 字幕中心（P2 切片一）：SAF 导入入口（真实 ACTION_OPEN_DOCUMENT）。
    // 回传即 persist uri（读权限），显示名经 contentResolver 查询后交给 ViewModel 入候选。
    val subtitleImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }.onFailure {
            viewModel.onSubtitleImportPermissionFailed()
            return@rememberLauncherForActivityResult
        }
        val displayName = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
        viewModel.importSubtitle(displayName ?: uri.lastPathSegment ?: "subtitle", uri.toString())
    }

    // Overlay：点击切换显示 / 播放中 3s 自动隐藏（Item 6）
    var controlsVisible by remember { mutableStateOf(true) }
    LaunchedEffect(controlsVisible, state.isPlaying) {
        if (controlsVisible && state.isPlaying) {
            delay(OVERLAY_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }

    // 手势层（U3-B）：统一手势状态机驱动 Overlay / 双击矩阵 / scrub / 连续快退 / 长按倍速。
    // 闭包经属性代理读取最新 state/preferences（remember 不需要 keys）。
    val gestureController = remember {
        val engine = viewModel.engine
        PlayerGestureController(
            gestures = { preferences.gestures },
            positionMs = { state.positionMs },
            durationMs = { state.durationMs },
            currentSpeed = { state.speed },
            actions = object : PlayerGestureController.Actions {
                override fun onOverlayToggle() {
                    controlsVisible = !controlsVisible
                }

                override fun onPlayPauseToggle() {
                    engine.togglePlayPause()
                }

                override fun onPreviewSeek(positionMs: Long) {
                    engine.seekTo(positionMs, SeekMode.PREVIEW)
                }

                override fun onCommitSeek(positionMs: Long) {
                    engine.seekTo(positionMs, SeekMode.COMMIT)
                }

                override fun onSpeedChange(speed: Float) {
                    engine.setSpeed(speed)
                }
            },
        )
    }
    val scrubPreview by gestureController.scrubPreview.collectAsStateWithLifecycle()
    val speedPreview by gestureController.speedPreview.collectAsStateWithLifecycle()
    val levelPreview by gestureController.levelPreview.collectAsStateWithLifecycle()
    // 缺陷 33：双指缩放倍率（只作用于视频/字幕层，不影响手势与控制层）。
    val zoom by gestureController.zoom.collectAsStateWithLifecycle()

    // 缺陷 32：控制层安全区。沉浸式隐藏状态栏后 statusBars 可能为 0，
    // 但刘海/挖孔仍然存在，必须与 displayCutout 取最大值。
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val statusBarPadding = WindowInsets.statusBars.asPaddingValues()
    val cutoutPadding = WindowInsets.displayCutout.asPaddingValues()
    val navigationBarPadding = WindowInsets.navigationBars.asPaddingValues()
    val systemGesturePadding = WindowInsets.systemGestures.asPaddingValues()
    val chromeInsets = PlayerInsetPolicy.resolve(
        statusBarTopDp = statusBarPadding.calculateTopPadding().value,
        cutoutTopDp = cutoutPadding.calculateTopPadding().value,
        cutoutLeftDp = cutoutPadding.calculateLeftPadding(layoutDirection).value,
        cutoutRightDp = cutoutPadding.calculateRightPadding(layoutDirection).value,
        navigationBarBottomDp = navigationBarPadding.calculateBottomPadding().value,
        systemGestureBottomDp = systemGesturePadding.calculateBottomPadding().value,
    )
    // 缺陷 41：底部系统手势区（上滑返回桌面）必须让给系统。
    val bottomSystemInsetPx = with(density) {
        systemGesturePadding.calculateBottomPadding().toPx()
    }
    var forceVisualFallback by remember(viewModel) {
        mutableStateOf(Build.VERSION.SDK_INT < RendererBackendSelector.RUNTIME_SHADER_MIN_API)
    }
    var rendererBackend by remember(viewModel) {
        mutableStateOf(
            if (forceVisualFallback) RendererBackend.FALLBACK_GRADIENT else RendererBackend.NONE,
        )
    }
    val rendererPreferences = PlaybackVisualStateResolver.preferencesForRenderer(storedPreferences)
    val audioSpectrum = if (audioSpectrumBridge.available) SpectrumFrame.Zero else null
    val visualState = PlaybackVisualStateResolver.resolve(
        preferences = rendererPreferences,
        artworkPalette = artworkPalette,
        audioSpectrum = audioSpectrum,
        lifecycleStarted = lifecycleStarted,
        controlsVisible = controlsVisible || showVisualEffectsSettings || showInfoPanel,
        userInteracting = showVisualEffectsSettings || showInfoPanel ||
            scrubPreview != null || speedPreview != null || levelPreview != null,
        powerSave = powerSaveMode,
        reduceMotion = reduceMotion,
        rendererBackend = rendererBackend,
    )
    val spectrumProvider = audioSpectrumBridge.provider
    val sharedVisualClock = rememberFlowGlowClock(
        fps = visualState.renderRequest.frameDecision.targetFps.coerceAtLeast(1),
        running = PlayerVisualRuntimePolicy.shouldRunSharedClock(
            requestedRunning = visualState.renderRequest.frameDecision.running,
            forceFallback = forceVisualFallback,
        ),
    )
    val reportVisualBackend: (RendererBackend) -> Unit = { backend ->
        val nextForceFallback = PlayerVisualRuntimePolicy.latchForceFallback(
            currentForceFallback = forceVisualFallback,
            reportedBackend = backend,
        )
        forceVisualFallback = nextForceFallback
        rendererBackend = when {
            !visualState.renderRequest.frameDecision.running -> RendererBackend.NONE
            nextForceFallback -> RendererBackend.FALLBACK_GRADIENT
            else -> backend
        }
    }

    // 竖向亮度/音量状态（U3-C）
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    fun readVolumeFraction(): Float {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }
    DisposableEffect(Unit) {
        val originalBrightness = activity?.window?.attributes?.screenBrightness
        onDispose {
            activity?.window?.let { w ->
                w.attributes = w.attributes.apply { 
                    screenBrightness = originalBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE 
                }
            }
        }
    }

    // 竖向亮度/音量实时应用（U3-C.1：拖动过程中即时生效，非松手才 apply）
    LaunchedEffect(levelPreview) {
        val preview = levelPreview ?: return@LaunchedEffect
        when (preview.kind) {
            PlayerLevelKind.BRIGHTNESS -> {
                activity?.window?.attributes = activity?.window?.attributes?.apply { 
                    screenBrightness = preview.fraction 
                }
            }
            PlayerLevelKind.VOLUME -> {
                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (preview.fraction * max).roundToInt(), 0)
            }
        }
    }

    // 设备电量（Item 10）：进入即读，每 60s 刷新
    var batteryLevel by remember { mutableStateOf(readBatteryLevel(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            batteryLevel = readBatteryLevel(context)
        }
    }

    // 返回按钮：先完成进度 final flush（含远端短超时），再返回（ADR-023）
    val exitPlayer: () -> Unit = {
        scope.launch {
            viewModel.stopAndFlush()
            onBack()
        }
    }

    // review P2-8：系统 Back / predictive back 也必须经过 awaited stopAndFlush（不能绕过 final flush）
    // 画中画窗口内系统接管返回手势（用于展开/关闭窗口），不能再走退出播放器。
    BackHandler(enabled = !inPictureInPicture) {
        exitPlayer()
    }

    // 审计 #46：电影/末集/无连播播完后自动退出；宽限期由 ViewModel 计时，这里收到信号即走同一条退出路径。
    LaunchedEffect(viewModel) {
        viewModel.completionExit.collect { exitPlayer() }
    }

    PlayerVisualTheme(palette = visualState.chromePalette) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                // Directly focused keys share the same commands as the system media session.
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) {
                        false
                    } else {
                        val action = MediaKeyMapper.actionFor(event.nativeKeyEvent.keyCode)
                        if (action == null) {
                            false
                        } else {
                            if (event.nativeKeyEvent.repeatCount == 0) handleMediaAction(action)
                            true
                        }
                    }
                },
        ) {
        // 视频渲染 Surface（Media3/mpv 统一走 attachSurface）+ 字幕 overlay。
        // 条目 9/137：按视频真实宽高比布局，首帧不拉伸；字幕层与视频同尺寸，
        // Media3 的「视高比例」字号才与 mpv 的 720p 基准一致。
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        ) {
            val contentSize = VideoContentSizing.size(
                mode = videoAspectMode,
                containerWidth = maxWidth.value,
                containerHeight = maxHeight.value,
                videoWidth = state.videoWidth,
                videoHeight = state.videoHeight,
            )
            val frameModifier = if (videoAspectMode == VideoAspectMode.CROP) {
                Modifier.requiredSize(contentSize.width.dp, contentSize.height.dp)
            } else {
                Modifier.size(contentSize.width.dp, contentSize.height.dp)
            }
            Box(modifier = Modifier.align(Alignment.Center).then(frameModifier)) {
                AndroidView(
                    factory = { context ->
                        SurfaceView(context).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) {
                                    viewModel.engine.attachSurface(holder.surface)
                                }

                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                                override fun surfaceDestroyed(holder: SurfaceHolder) {
                                    viewModel.engine.attachSurface(null)
                                }
                            })
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                        }
                    },
                    update = { view ->
                        // 缺陷 33：缩放直接作用在 SurfaceView 上（graphicsLayer 无法变换独立 Surface）。
                        view.scaleX = zoom
                        view.scaleY = zoom
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // 字幕 overlay（Media3 独立 SubtitleView；mpv 内部 libass 渲染，subtitleCues=null 时不显示）
                AndroidView(
                    factory = { context ->
                        SubtitleView(context).apply {
                            applySubtitleStyle(this, preferences)
                        }
                    },
                    update = { view ->
                        applySubtitleStyle(view, preferences)
                        view.setCues(subtitleCues?.cues)
                        view.scaleX = zoom
                        view.scaleY = zoom
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // 只画左右窄边与底部 controls chrome；中心视频和字幕安全区没有 shader 像素。
        PlayerVisualOverlay(
            request = visualState.renderRequest,
            modifier = Modifier.fillMaxSize(),
            spectrum = spectrumProvider,
            progressProvider = {
                if (state.durationMs > 0L) {
                    (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
            },
            includeBottomChrome = false,
            clock = sharedVisualClock,
            forceFallback = forceVisualFallback,
            onBackendChanged = reportVisualBackend,
        )

        // 弹幕层（条目 12/74/96/125）：视频之上、OSD 与手势层之下；字幕已随视频容器一起缩放渲染。
        // 布局引擎在画面内预留顶部 18% 与底部 30%，因此不会遮挡标题/字幕/控制层。
        if (danmakuState.enabled && danmakuState.comments.isNotEmpty()) {
            val danmakuPosition by rememberUpdatedState(state.positionMs)
            DanmakuOverlay(
                comments = danmakuState.comments,
                positionMs = { danmakuPosition },
                playing = state.isPlaying,
                opacity = danmakuState.opacity,
                strokeWidthDp = danmakuState.strokeWidthDp,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 手势层（U3-B）：单击 Overlay / 双击矩阵 / 水平 scrub / 双击按住快退 / 长按倍速
        // 画中画窗口内不铺手势层，避免与系统窗口拖动/点击冲突，字幕与视频保持原比例。
        if (!inPictureInPicture) {
            PlayerGestureLayer(
                controller = gestureController,
                modifier = Modifier.fillMaxSize(),
                onBrightness = {
                    val b = activity?.window?.attributes?.screenBrightness ?: -1f
                    if (b >= 0f) b else readSystemBrightness(context)
                },
                onVolume = { readVolumeFraction() },
                bottomSystemInsetPx = bottomSystemInsetPx,
            )
        }

        // 手势预览指示（U3-B）：scrub / 连续快退 / 长按倍速
        scrubPreview?.let { GestureSeekIndicator(it, Modifier.align(Alignment.Center)) }
        speedPreview?.let { GestureSpeedIndicator(it, Modifier.align(Alignment.Center)) }
        levelPreview?.let { preview ->
            val alignment = if (preview.kind == PlayerLevelKind.BRIGHTNESS) Alignment.CenterStart else Alignment.CenterEnd
            GestureLevelIndicator(preview, Modifier.align(alignment))
        }

        // 引擎自动降级提示（U3-A：Media3 失败 → mpv 同位置重播）
        if (engineSwitching) {
            Text(
                stringResource(R.string.player_switching_engine),
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        when (resolve) {
            ResolveState.Resolving -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                )
            }

            is ResolveState.Failed -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        (resolve as ResolveState.Failed).message,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                    Row(modifier = Modifier.padding(top = 16.dp)) {
                        TextButton(onClick = viewModel::resolve) {
                            Text(stringResource(R.string.player_retry), color = Color.White)
                        }
                        TextButton(onClick = exitPlayer) {
                            Text(stringResource(R.string.player_back), color = Color.White)
                        }
                    }
                }
            }

            ResolveState.Ready -> {
                // 画中画里使用系统窗口自带的播放控制，不再叠加全屏控制层。
                if (controlsVisible && !inPictureInPicture) {
                    PlayerControls(
                        modifier = Modifier.matchParentSize(),
                        state = state,
                        serverDisplayName = serverDisplayName,
                        serverIcon = serverIcon,
                        downloadSpeedBps = downloadSpeedBps,
                        cacheReadSpeedBps = cacheReadSpeedBps,
                        isReadingFromCache = isReadingFromCache,
                        batteryLevel = batteryLevel,
                        diagnostics = diagnostics,
                        showDiagnostics = PlayerDiagnosticsVisibility.shouldShow(
                            showPlayerInfoOverlay = preferences.showPlayerInfoOverlay,
                            hasDiagnostics = diagnostics?.engine != null,
                        ),
                        visualRequest = visualState.renderRequest,
                        visualSpectrum = spectrumProvider,
                        visualClock = sharedVisualClock,
                        forceVisualFallback = forceVisualFallback,
                        onVisualBackendChanged = reportVisualBackend,
                        subtitleSelected = engineState.selectedSubtitle != null || subtitleCenter.selectedExternalId != null,
                        danmakuCount = danmakuState.count,
                        zoom = zoom,
                        chromeInsets = chromeInsets,
                        onResetZoom = gestureController::resetZoom,
                        onBack = exitPlayer,
                        onTogglePlayPause = viewModel.engine::togglePlayPause,
                        onSeek = { viewModel.engine.seekTo(it) },
                        onCycleSpeed = {
                            val next = SPEEDS[(SPEEDS.indexOf(state.speed) + 1).let { if (it >= SPEEDS.size) 0 else it }]
                            viewModel.engine.setSpeed(next)
                        },
                        videoAspectMode = videoAspectMode,
                        onCycleAspectMode = viewModel::cycleVideoAspectMode,
                        onShowVisualEffects = { showVisualEffectsSettings = true },
                        onShowInfo = { showInfoPanel = true },
                        onShowAudio = { showAudioDialog = true },
                        onShowSubtitle = { showSubtitleDialog = true },
                        onShowDanmaku = { showDanmakuPanel = true },
                        onShowVersion = { showVersionDialog = true },
                        versionSwitchingEnabled = versionSwitchAvailable,
                        onEnterPictureInPicture = enterPictureInPicture,
                    )
                }

                // 有画面但无音频输出 → 显式提示，不再"安静地没有声音"（Phase 1B-2.4）。
                // Only confirmed output failures warn. Missing metadata is UNKNOWN,
                // and an encoded AC3 input alone says nothing about decoded PCM output.
                val audioUnsupported = engineState.shouldWarnAboutAudioOutput()
                // 播放期错误（Source error 等）：resolve 已成功但引擎报错，显式展示（Phase 1B-2.4）
                state.error?.let { e ->
                    Text(
                        stringResource(
                            R.string.player_playback_failed,
                            e.message ?: stringResource(R.string.player_unknown_error),
                        ),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                if (audioUnsupported) {
                    val codec = engineState.audioTracks.firstNotNullOfOrNull { prettyCodecName(it.codec) }
                    Text(
                        if (codec != null) {
                            stringResource(R.string.player_audio_unsupported_codec, codec)
                        } else {
                            stringResource(R.string.player_audio_unsupported)
                        },
                        color = MaterialTheme.mediaHubSemanticColors.warning,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 64.dp)
                            .padding(horizontal = 24.dp)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
        }
    }
    val audioPermissionDecision = AudioSpectrumPermissionPolicy.resolve(
        AudioSpectrumPermissionInputs(
            preferences = storedPreferences?.playerVisualEffects,
            resolveReady = resolve is ResolveState.Ready,
            engineKind = engineKind,
            rendererBackend = rendererBackend,
            lifecycleStarted = lifecycleStarted,
            consumerVisible = controlsVisible || showVisualEffectsSettings || showInfoPanel,
            permissionGranted = recordAudioPermissionGranted,
            explicitRequestArmed = recordAudioPermissionRequestArmed,
            requestAttemptedThisRoute = recordAudioPermissionRequested,
        ),
    )
    val audioPreferenceWantsSpectrum = storedPreferences?.playerVisualEffects?.normalized()?.let { visual ->
        visual.enabled &&
            visual.preset == PlayerVisualPreset.SPECTRUM &&
            visual.audioReactive &&
            visual.intensity > 0f
    } == true
    LaunchedEffect(audioPreferenceWantsSpectrum) {
        if (!audioPreferenceWantsSpectrum) recordAudioPermissionRequestArmed = false
    }
    LaunchedEffect(audioPermissionDecision) {
        when {
            audioPermissionDecision.requestPermission -> {
                recordAudioPermissionRequested = true
                recordAudioPermissionRequestArmed = false
                context.markRecordAudioPermissionRequested()
                viewModel.engine.setAudioSpectrumEnabled(false)
                recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
            else -> viewModel.engine.setAudioSpectrumEnabled(audioPermissionDecision.captureEnabled)
        }
    }
    DisposableEffect(viewModel.engine) {
        onDispose { viewModel.engine.setAudioSpectrumEnabled(false) }
    }

    var audioSpectrumStartupTimedOut by remember { mutableStateOf(false) }
    LaunchedEffect(audioPermissionDecision.captureEnabled, audioSpectrumBridge.available) {
        audioSpectrumStartupTimedOut = false
        if (audioPermissionDecision.captureEnabled && !audioSpectrumBridge.available) {
            delay(AUDIO_SPECTRUM_START_TIMEOUT_MS)
            if (audioPermissionDecision.captureEnabled && !audioSpectrumBridge.available) {
                audioSpectrumStartupTimedOut = true
            }
        }
    }
    val audioReactiveAvailable: Boolean? = when {
        !audioPreferenceWantsSpectrum -> null
        audioSpectrumBridge.available -> true
        !recordAudioPermissionGranted -> false
        engineKind == EngineKind.MPV -> false
        rendererBackend == RendererBackend.FALLBACK_GRADIENT -> false
        audioSpectrumStartupTimedOut -> false
        else -> null
    }
    val showAudioAccessAction = audioPreferenceWantsSpectrum &&
        resolve is ResolveState.Ready &&
        engineKind == EngineKind.MEDIA3 &&
        rendererBackend == RendererBackend.RUNTIME_SHADER &&
        lifecycleStarted &&
        (controlsVisible || showVisualEffectsSettings || showInfoPanel) &&
        (!recordAudioPermissionGranted || audioSpectrumStartupTimedOut)

    if (showVisualEffectsSettings) {
        PlayerVisualEffectsSheet(
            preferences = preferences.playerVisualEffects,
            previewPalette = visualState.sourcePalette,
            spectrum = spectrumProvider,
            audioReactiveAvailable = audioReactiveAvailable,
            showAudioAccessAction = showAudioAccessAction,
            audioAccessActionIsRetry = recordAudioPermissionGranted,
            lifecycleStarted = lifecycleStarted,
            onPreferencesChanged = { next ->
                val previous = preferences.playerVisualEffects.normalized()
                val normalizedNext = next.normalized()
                val explicitlyEnabledSpectrum = normalizedNext.enabled &&
                    normalizedNext.preset == PlayerVisualPreset.SPECTRUM &&
                    normalizedNext.audioReactive &&
                    (!previous.enabled ||
                        previous.preset != PlayerVisualPreset.SPECTRUM ||
                        !previous.audioReactive)
                if (explicitlyEnabledSpectrum) requestRecordAudioAccess()
                viewModel.updatePlayerVisualEffects { next }
            },
            onRequestAudioAccess = requestRecordAudioAccess,
            onRestoreDefaults = viewModel::resetPlayerVisualEffects,
            onDismiss = { showVisualEffectsSettings = false },
        )
    }

    if (showInfoPanel) {
        PlayerVisualTheme(palette = visualState.chromePalette) {
            PlayerInfoPanelSheet(
                inputs = PlayerInfoPanelInputs(
                    source = playbackSource,
                    launchContainer = viewModel.launchContainerOrNull,
                    preferences = preferences,
                    engineKind = engineKind,
                    uiState = engineState,
                ),
                onExpertModeChange = { expertMode ->
                    viewModel.updateProfessionalInfo { it.copy(expertMode = expertMode) }
                },
                onDismiss = { showInfoPanel = false },
            )
        }
    }

    if (showAudioDialog) {
        val selectionSnapshot = engineState
        val selectionKind = engineKind
        PlayerVisualTheme(palette = visualState.chromePalette) {
            AudioTrackSheet(
                tracks = selectionSnapshot.audioTracks,
                onDismiss = { showAudioDialog = false },
                onSelect = { track: AudioTrack ->
                    viewModel.onAudioTrackSelected(track)
                    showAudioDialog = false
                },
            )
        }
    }
    if (showSubtitleDialog) {
        val selectionSnapshot = engineState
        PlayerVisualTheme(palette = visualState.chromePalette) {
            SubtitleSheet(
                tracks = selectionSnapshot.subtitleTracks,
                style = preferences.subtitleStyle,
                subtitleCenter = subtitleCenter,
                externalLoadSupported = viewModel.engine.subtitleCapabilities.externalLoad,
                offsetSupported = viewModel.engine.subtitleCapabilities.offsetAdjust,
                onDismiss = { showSubtitleDialog = false },
                onSelect = { track: SubtitleTrack? ->
                    viewModel.onSubtitleTrackSelected(track)
                },
                onStyleChange = { newStyle -> viewModel.updateSubtitleStyle { newStyle } },
                onSelectExternal = viewModel::selectExternalSubtitle,
                onImportClick = { subtitleImportLauncher.launch(arrayOf("text/*", "application/x-subrip")) },
                onOffsetChange = viewModel::setSubtitleOffset,
            )
        }
    }
    if (showDanmakuPanel) {
        PlayerVisualTheme(palette = visualState.chromePalette) {
            DanmakuSheet(
                state = danmakuState,
                onEnabledChange = viewModel::setDanmakuEnabled,
                onOnlineEnabledChange = viewModel::setDanmakuOnlineEnabled,
                onOpacityChange = viewModel::setDanmakuOpacity,
                onStrokeWidthChange = viewModel::setDanmakuStrokeWidth,
                onSearch = viewModel::searchDanmaku,
                onEpisodeSelected = viewModel::selectDanmakuEpisode,
                onSend = viewModel::sendDanmaku,
                onRefresh = viewModel::refreshDanmaku,
                onDismiss = { showDanmakuPanel = false },
            )
        }
    }
    if (showVersionDialog) {
        PlayerVisualTheme(palette = visualState.chromePalette) {
            VersionSheet(
                versions = versions,
                selectedId = selectedVersionId,
                onDismiss = { showVersionDialog = false },
                onSelect = { versionId ->
                    showVersionDialog = false
                    viewModel.switchVersion(versionId)
                },
            )
        }
    }
}

private fun AudioBandLevels.toSpectrumFrame(): SpectrumFrame = SpectrumFrame(
    bass = bass,
    mid = mid,
    treble = treble,
    amplitude = amplitude,
)

/**
 * 字幕样式应用到 Media3 SubtitleView（默认白字 + 全透明背景 + 黑描边，ADR-032）。
 * 字号用视高比例：默认 18sp 档位 ≈ 0.0533 视高，textScale 相对该基准缩放。
 */
private fun applySubtitleStyle(subtitleView: androidx.media3.ui.SubtitleView?, prefs: UserPreferences) {
    subtitleView ?: return
    val style = prefs.subtitleStyle
    val edgeType = when (style.edgeType) {
        SubtitleStyle.EDGE_TYPE_OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        SubtitleStyle.EDGE_TYPE_DROP_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        else -> CaptionStyleCompat.EDGE_TYPE_NONE
    }
    subtitleView.setStyle(
        CaptionStyleCompat(
            style.textColor,
            style.backgroundColor,
            android.graphics.Color.TRANSPARENT,
            edgeType,
            style.edgeColor,
            null,
        ),
    )
    // 字号 = 基础视高比例 ×（设置页 18sp 基准档位）×（播放器 Bottom Sheet 缩放）
    val baseScale = (prefs.subtitleSizeSp / 18f).coerceIn(0.5f, 3f)
    subtitleView.setFractionalTextSize(BASE_SUBTITLE_FRACTION * baseScale * style.textScale)
    subtitleView.setBottomPaddingFraction(style.bottomPaddingFraction)
    subtitleView.setApplyEmbeddedStyles(style.applyEmbeddedStyles)
}

private val BASE_SUBTITLE_FRACTION = SubtitleStyle.BASE_FONT_FRACTION_OF_VIDEO_HEIGHT

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PlayerControls(
    modifier: Modifier = Modifier,
    state: PlayerCombinedState,
    serverDisplayName: String?,
    serverIcon: String?,
    downloadSpeedBps: Long,
    cacheReadSpeedBps: Long,
    isReadingFromCache: Boolean,
    batteryLevel: Int?,
    diagnostics: PlaybackDiagnosticsState?,
    showDiagnostics: Boolean,
    visualRequest: PlayerVisualRenderRequest,
    visualSpectrum: SpectrumProvider,
    visualClock: FlowGlowClock,
    forceVisualFallback: Boolean,
    onVisualBackendChanged: (RendererBackend) -> Unit,
    subtitleSelected: Boolean,
    danmakuCount: Int,
    zoom: Float = 1f,
    chromeInsets: PlayerChromeInsets = PlayerChromeInsets(0f, 0f, 0f, 0f),
    onResetZoom: () -> Unit = {},
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    videoAspectMode: VideoAspectMode,
    onCycleAspectMode: () -> Unit,
    onShowVisualEffects: () -> Unit,
    onShowInfo: () -> Unit,
    onShowAudio: () -> Unit,
    onShowSubtitle: () -> Unit,
    onShowDanmaku: () -> Unit,
    onShowVersion: () -> Unit = {},
    versionSwitchingEnabled: Boolean = false,
    onEnterPictureInPicture: (() -> Unit)? = null,
) {
    val seekBarColors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        activeTickColor = MaterialTheme.colorScheme.onPrimary,
        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
        inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant,
        disabledThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
        disabledActiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
        disabledActiveTickColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.38f),
        disabledInactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
        disabledInactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
    )
    val showBufferingIndicator by produceState(
        initialValue = false,
        state.isBuffering,
        isReadingFromCache,
    ) {
        value = false
        if (state.isBuffering) {
            delay(BufferingIndicatorPolicy.GRACE_MS)
            value = BufferingIndicatorPolicy.shouldShow(
                isBuffering = state.isBuffering,
                isReadingFromCache = isReadingFromCache,
                bufferingAgeMs = BufferingIndicatorPolicy.GRACE_MS,
            )
        }
    }
    BoxWithConstraints(modifier = modifier.testTag(PlayerVisualTestTags.PLAYER_CONTROLS)) {
        // Use the full player height, not the tall controls content, to protect subtitle pixels.
        val maxAmbientHeight = maxHeight * (1f - PlayerVisualMaskConfig().bottomStart)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                .padding(
                    start = chromeInsets.leftDp.dp,
                    top = chromeInsets.topDp.dp,
                    end = chromeInsets.rightDp.dp,
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.player_close),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = state.mediaTitle ?: "",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                onEnterPictureInPicture?.let { onEnterPip ->
                    IconButton(onClick = onEnterPip) {
                        Icon(
                            Icons.Default.PictureInPicture,
                            contentDescription = stringResource(R.string.player_enter_pip),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            // Keep the title readable on narrow/portrait screens; actions may wrap instead
            // of consuming all of the title's weighted row width.
            androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
            ) {
                // 条目 101：控制层上的弹幕数量徽标，点击进入弹幕面板。
                DanmakuCountBadge(
                    count = danmakuCount,
                    onClick = onShowDanmaku,
                    modifier = Modifier.padding(top = 4.dp, end = 4.dp),
                )
                PlayerVisualEffectsEntry(onClick = onShowVisualEffects)
                TextButton(onClick = onShowInfo) {
                    Text(stringResource(R.string.player_info_entry), color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onShowAudio) {
                    Text(stringResource(R.string.player_audio_tracks), color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onShowSubtitle) {
                    Text(stringResource(R.string.player_subtitles), color = MaterialTheme.colorScheme.primary)
                }
                if (versionSwitchingEnabled) {
                    TextButton(onClick = onShowVersion) {
                        Text(stringResource(R.string.player_versions), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (serverDisplayName != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 4.dp),
                ) {
                    if (!serverIcon.isNullOrBlank()) {
                        Text(
                            text = serverIcon,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = serverDisplayName,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                    )
                }
            }
            // 播放诊断（U4-E）：引擎/协议/首包/缓冲。
            // 审计 P5：默认隐藏，只有设置里打开「播放器显示媒体信息浮层」才出现。
            val diagnosticsState = diagnostics
            if (showDiagnostics && diagnosticsState != null && diagnosticsState.engine != null) {
                val d = diagnosticsState
                val diagParts = buildList {
                    d.engine?.let { add(it) }
                    d.mediaProtocol?.let { add(it) }
                    d.httpStatus?.let { add(stringResource(R.string.player_diagnostic_http, it)) }
                    d.mediaFirstByteMs?.let { add(stringResource(R.string.player_diagnostic_first_byte, it)) }
                    if (d.bufferedMs > 0) {
                        add(stringResource(R.string.player_diagnostic_buffered, d.bufferedMs / 1000))
                    }
                }
                if (diagParts.isNotEmpty()) {
                    Text(
                        text = diagParts.joinToString(" · "),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
        ) {
            PlayerVisualChromeBackground(
                request = visualRequest,
                maxAmbientHeight = maxAmbientHeight,
                spectrum = visualSpectrum,
                clock = visualClock,
                forceFallback = forceVisualFallback,
                onBackendChanged = onVisualBackendChanged,
                progressProvider = {
                    if (state.durationMs > 0L) {
                        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                scrimColor = MaterialTheme.colorScheme.surface,
                scrimTopAlpha = when {
                    !visualRequest.frameDecision.running -> 0.72f
                    subtitleSelected -> 0.48f
                    else -> 0.30f
                },
                scrimBottomAlpha = when {
                    !visualRequest.frameDecision.running -> 0.84f
                    subtitleSelected -> 0.78f
                    else -> 0.66f
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = chromeInsets.leftDp.dp,
                            bottom = chromeInsets.bottomDp.dp,
                            end = chromeInsets.rightDp.dp,
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatSpeed(downloadSpeedBps, cacheReadSpeedBps),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        batteryLevel?.let {
                            Text(
                                text = stringResource(R.string.player_battery, it),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    // SEEK-A：进度条已抽成生产组件 PlayerSeekBar（本文件下方定义）。
                    // 抽取的唯一目的是让「拖动 → 提交」契约能被**真实组件**测试验证，
                    // 而不是在测试里复制一份 Slider 只验证框架行为（PR #53 的教训）。
                    PlayerSeekBar(
                        positionMs = state.positionMs,
                        durationMs = state.durationMs,
                        onSeek = onSeek,
                        colors = seekBarColors,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            if (state.durationMs > 0) {
                                stringResource(
                                    R.string.player_time_progress,
                                    formatTime(state.positionMs),
                                    formatTime(state.durationMs),
                                )
                            } else {
                                stringResource(
                                    R.string.player_time_progress_unknown,
                                    formatTime(state.positionMs),
                                )
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (showBufferingIndicator) {
                                CircularProgressIndicator(
                                    modifier = Modifier.padding(end = 12.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.dp,
                                )
                            }
                            // G3：图标必须跟随「播放意图」而不是「实际是否在出帧」。
                            // 缓冲/音频焦点被抑制时 isPlaying=false 但用户并未暂停；
                            // 若按 isPlaying 显示，图标会闪成「播放」，用户点它反而变成继续播放。
                            val showPauseIcon = state.playWhenReady && !state.isEnded
                            FilledIconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier.size(48.dp),
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Icon(
                                    if (showPauseIcon) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = stringResource(
                                        if (showPauseIcon) R.string.player_pause else R.string.player_play,
                                    ),
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            TextButton(onClick = onCycleSpeed) {
                                Text(
                                    stringResource(R.string.player_playback_speed, state.speed),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            // 缺陷 33：缩放后提供显式的"还原画面"入口。
                            if (zoom > 1.001f) {
                                TextButton(onClick = onResetZoom) {
                                    Text(
                                        stringResource(R.string.player_zoom_reset),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            // 条目 9：画面比例循环切换，并按内容记忆。
                            TextButton(onClick = onCycleAspectMode) {
                                Text(
                                    stringResource(videoAspectMode.labelRes()),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 手势 seek 预览指示（scrub / 连续快退共用，U3-B）：
 * 居中显示 delta（带符号）与目标时间，松手后消失。
 */
/**
 * 播放进度条（SEEK-A 抽取的**生产组件**）。
 *
 * 为什么单独存在：Compose 的 `Slider` 在 uiautomator 里不是 `android.widget.SeekBar`，
 * 用 adb 定位不到，所以 Seek 长期处于 `NOT_RUN`。而「在测试里复制一份 Slider」
 * 只能验证 Compose 框架行为 —— PR #53 的 4 个测试正是如此：把生产 `onValueChange`
 * 改成「变更即提交」后它们仍然 4/0 全绿（变异存活）。把进度条抽成可独立组合的
 * **生产**组件后，测试可以直接组合它并断言「拖动期间 0 次提交、松手恰好 1 次提交」。
 *
 * 契约（由 `PlayerSeekBarContractTest` 固定，并做 MUT-1/MUT-2 变异验证）：
 * 1. 拖动中（onValueChange）**只更新本地预览**，绝不调用 [onSeek]；
 * 2. 松手（onValueChangeFinished）**恰好一次**调用 [onSeek]，目标 = 最后一次预览值；
 * 3. [durationMs] <= 0 时禁用且不可提交（绝不拿 1ms 画满条、绝不伪造可 Seek）。
 *
 * 行为与原内联实现逐字节等价（同一 Slider 参数、同一 preview→commit 顺序）。
 */
@Composable
internal fun PlayerSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    colors: SliderColors,
    modifier: Modifier = Modifier,
) {
    if (durationMs > 0) {
        var sliderScrubValue by remember { mutableStateOf<Float?>(null) }
        Slider(
            modifier = modifier.testTag(PlayerVisualTestTags.PLAYER_PROGRESS),
            value = sliderScrubValue
                ?: positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
            onValueChange = { sliderScrubValue = it },
            onValueChangeFinished = {
                sliderScrubValue?.let { onSeek(it.roundToLong()) }
                sliderScrubValue = null
            },
            valueRange = 0f..durationMs.toFloat(),
            colors = colors,
        )
    } else {
        // 时长未知（无临时时长且 Media3 timeline 未就绪）：禁用进度条，绝不拿 1ms 画满条
        Slider(
            modifier = modifier.testTag(PlayerVisualTestTags.PLAYER_PROGRESS),
            value = 0f,
            onValueChange = {},
            valueRange = 0f..1f,
            enabled = false,
            colors = colors,
        )
    }
}

@Composable
private fun GestureSeekIndicator(preview: GestureSeekPreview, modifier: Modifier = Modifier) {
    val sign = if (preview.deltaMs >= 0) "+" else "-"
    val absSeconds = kotlin.math.abs(preview.deltaMs) / 1000
    val deltaText = "$sign%d:%02d".format(absSeconds / 60, absSeconds % 60)
    Text(
        text = stringResource(R.string.player_gesture_seek, deltaText, formatTime(preview.targetPositionMs)),
        color = Color.White,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

/** 长按临时倍速/rewind 指示（U3-B revision）：居中显示当前档位。 */
@Composable
private fun GestureSpeedIndicator(preview: GestureSpeedPreview, modifier: Modifier = Modifier) {
    val text = stringResource(
        if (preview.isRewind) R.string.player_gesture_rewinding else R.string.player_gesture_speed,
        preview.speed,
    )
    Text(
        text = text,
        color = Color.White,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

/** 竖向亮度/音量指示器（U3-C）：窄长圆角胶囊，半透明黑底。 */
@Composable
private fun GestureLevelIndicator(preview: GestureLevelPreview, modifier: Modifier = Modifier) {
    val icon = if (preview.kind == PlayerLevelKind.BRIGHTNESS) Icons.Default.LightMode else Icons.Default.VolumeUp
    Column(
        modifier = modifier
            .padding(horizontal = 32.dp)
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
            .padding(horizontal = 14.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            icon,
            contentDescription = stringResource(
                if (preview.kind == PlayerLevelKind.BRIGHTNESS) R.string.player_brightness else R.string.player_volume,
            ),
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(140.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.25f)),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(preview.fraction.coerceIn(0.02f, 1f))
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White),
            )
        }
        Text(
            stringResource(R.string.player_level_percent, (preview.fraction * 100).roundToInt()),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** 读取系统亮度（Android 12+ 优先 display info，fallback Settings.System），返回 0..1。 */
private fun readSystemBrightness(context: Context): Float {
    return try {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
    } catch (_: Exception) {
        0.5f
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun formatSpeed(bytesPerSecond: Long, cacheReadBps: Long = 0L): String {
    if (bytesPerSecond <= 0) {
        // 条目 19：缓存命中 seek 时网络速度为 0，但内容来自本地缓存，不应显示「未知」。
        return if (cacheReadBps > 0) {
            stringResource(R.string.player_download_speed_cache)
        } else {
            stringResource(R.string.player_download_speed_unknown)
        }
    }
    val kb = bytesPerSecond / 1024.0
    return if (kb < 1024) {
        stringResource(R.string.player_download_speed_kb, kb)
    } else {
        stringResource(R.string.player_download_speed_mb, kb / 1024.0)
    }
}

private fun VideoAspectMode.labelRes(): Int = when (this) {
    VideoAspectMode.FIT -> R.string.player_aspect_fit
    VideoAspectMode.CROP -> R.string.player_aspect_crop
    VideoAspectMode.RATIO_16_9 -> R.string.player_aspect_16_9
    VideoAspectMode.RATIO_4_3 -> R.string.player_aspect_4_3
}

private fun readBatteryLevel(context: Context): Int? {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return null
    val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    return level.takeIf { it in 0..100 }
}

private data class PlayerAudioSpectrumBridge(
    val provider: SpectrumProvider,
    val available: Boolean,
)

/**
 * Keeps high-rate FFT updates out of PlayerRoute's Compose state. The renderer samples the stable
 * provider from its draw pass; composition only observes the low-frequency null/non-null boundary.
 */
@Composable
private fun rememberAudioSpectrumBridge(
    audioBands: StateFlow<AudioBandLevels?>,
): PlayerAudioSpectrumBridge {
    val latestFrame = remember(audioBands) {
        AtomicReference(audioBands.value?.toSpectrumFrame())
    }
    var available by remember(audioBands) { mutableStateOf(audioBands.value != null) }
    LaunchedEffect(audioBands) {
        audioBands.collect { levels ->
            latestFrame.set(levels?.toSpectrumFrame())
            val nextAvailable = levels != null
            if (available != nextAvailable) available = nextAvailable
        }
    }
    val provider = remember(audioBands) {
        SpectrumProvider.alreadySmoothed { latestFrame.get() ?: SpectrumFrame.Zero }
    }
    return PlayerAudioSpectrumBridge(provider = provider, available = available)
}

private fun Context.isRecordAudioPermanentlyDenied(activity: Activity?): Boolean {
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    ) {
        return false
    }
    val wasRequested = getSharedPreferences(PERMISSION_HISTORY_PREFERENCES, Context.MODE_PRIVATE)
        .getBoolean(RECORD_AUDIO_REQUESTED_KEY, false)
    return wasRequested && activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.RECORD_AUDIO,
        )
}

private fun Context.markRecordAudioPermissionRequested() {
    getSharedPreferences(PERMISSION_HISTORY_PREFERENCES, Context.MODE_PRIVATE)
        .edit { putBoolean(RECORD_AUDIO_REQUESTED_KEY, true) }
}

private fun Context.openApplicationPermissionSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
}

private const val OVERLAY_AUTO_HIDE_MS = 3_000L
private const val AUDIO_SPECTRUM_START_TIMEOUT_MS = 1_500L
private const val PERMISSION_HISTORY_PREFERENCES = "player_visual_permission_history"
private const val RECORD_AUDIO_REQUESTED_KEY = "record_audio_requested"
