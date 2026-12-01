package com.mediahub.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import com.mediahub.core.ui.R as CoreUiR
import com.mediahub.core.ui.MediaHubDialog
import com.mediahub.core.ui.effects.PlayerVisualSettingsPanel
import com.mediahub.core.ui.effects.PlayerVisualPalette
import com.mediahub.core.ui.effects.PlayerVisualPresetMapper
import com.mediahub.core.ui.effects.PlayerVisualTestTags
import com.mediahub.core.ui.effects.playerVisualPresetName
import com.mediahub.core.ui.effects.visualPerformanceModeName
import com.mediahub.feature.settings.paired.PairedDeviceRoute
import com.mediahub.feature.settings.pairing.PairingLinkRoute
import com.mediahub.feature.settings.sync.SourceSyncImportRoute
import com.mediahub.model.PlaybackEngineMode
import com.mediahub.model.BadgePack
import com.mediahub.model.UserPreferences
import com.mediahub.model.allBadgePacks
import com.mediahub.model.deleteBadgePack
import com.mediahub.model.nextCustomBadgePackId
import com.mediahub.model.resolveBadgePackName

/** 设置：播放偏好（DataStore 持久化）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenBackup: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    onOpenTraktCalendar: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    visualPreviewRunningOverride: Boolean? = null,
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val diagnosticsState by viewModel.diagnosticsState.collectAsStateWithLifecycle()
    val historyClearState by viewModel.historyClearState.collectAsStateWithLifecycle()
    var showVisualEffectsSettings by remember { mutableStateOf(false) }
    var showSourceSyncImport by remember { mutableStateOf(false) }
    var showPairing by remember { mutableStateOf(false) }
    var showPairedDevices by remember { mutableStateOf(false) }
    var renamingBadgePack by remember { mutableStateOf<com.mediahub.model.BadgePack?>(null) }
    var badgePackNameInput by remember { mutableStateOf("") }
    var creatingBadgePack by remember { mutableStateOf(false) }
    var newBadgePackName by remember { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()

    // W6-F：导入页在本页内托管（不改 app 导航图），返回即回到设置列表。
    if (showSourceSyncImport) {
        SourceSyncImportRoute(onBack = { showSourceSyncImport = false })
        return
    }

    // W6-59：配对页同样在本页内托管，返回即回到设置列表。
    if (showPairing) {
        PairingLinkRoute(onBack = { showPairing = false })
        return
    }

    // W6-70：已配对设备页同样在本页内托管，返回即回到设置列表。
    if (showPairedDevices) {
        PairedDeviceRoute(
            onBack = { showPairedDevices = false },
            baselineStore = viewModel.syncBaselineStore,
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.settings_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingsSection(title = "同步与备份") {
                androidx.compose.material3.OutlinedButton(
                    onClick = onOpenBackup,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("同步与备份")
                }
                androidx.compose.material3.OutlinedButton(
                    onClick = { showSourceSyncImport = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync.import.entry"),
                ) {
                    Text("从文件导入来源")
                }
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { showPairing = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pairing.entry"),
            ) {
                Text("配对设备")
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { showPairedDevices = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("paired.entry"),
            ) {
                Text("已配对设备")
            }
            // W6-110：诊断日志导出 —— 内存里的日志环形缓冲写成一份文件，导出时再逐行脱敏。
            // 这里不新建 ViewModel（SettingsRoute 会在非 Hilt 的 instrumentation 测试里被直接调用）；
            // 状态与动作都来自传入的 viewModel。
            androidx.compose.material3.OutlinedButton(
                onClick = { viewModel.exportDiagnostics() },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diagnostics.export"),
            ) {
                Text(DiagnosticsExportText.BUTTON)
            }
            DiagnosticsExportText.line(diagnosticsState)?.let { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("diagnostics.result"),
                )
            }

            // 条目 122：观影统计开关。关闭后停止记录并隐藏统计入口；已有记录保留。
            SettingsSection(title = stringResource(R.string.settings_watch_stats)) {
                SettingSwitch(
                    label = stringResource(R.string.settings_watch_stats_enabled),
                    checked = prefs.watchStatsEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.update { it.copy(watchStatsEnabled = enabled) }
                    },
                )
                if (prefs.watchStatsEnabled) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = onOpenStats,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stats.entry"),
                    ) {
                        Text(stringResource(R.string.settings_watch_stats_entry))
                    }
                }
            }

            // 条目 146：Trakt 追更日历入口（未配置凭据时页面内给出明确提示）。
            SettingsSection(title = stringResource(R.string.settings_trakt)) {
                androidx.compose.material3.OutlinedButton(
                    onClick = onOpenTraktCalendar,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trakt.calendar"),
                ) {
                    Text(stringResource(R.string.settings_trakt_calendar))
                }
            }

            // 条目 63：清空本地播放记录（"继续观看"与续播位置的唯一落点）。
            // 幂等：空表也能点，结果显示真实清除条数；失败只提示，不把异常抛到界面。
            SettingsSection(title = "播放记录") {
                androidx.compose.material3.OutlinedButton(
                    onClick = { viewModel.clearPlaybackHistory() },
                    enabled = historyClearState !is PlaybackHistoryClearState.Clearing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history.clear"),
                ) {
                    Text("清除播放记录")
                }
                when (val clearState = historyClearState) {
                    is PlaybackHistoryClearState.Cleared -> Text(
                        text = "已清除 ${clearState.count} 条播放记录",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("history.clear.result"),
                    )

                    is PlaybackHistoryClearState.Failed -> Text(
                        text = "清除失败，请重试",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("history.clear.result"),
                    )

                    PlaybackHistoryClearState.Idle, PlaybackHistoryClearState.Clearing -> Unit
                }
            }

            SettingsSection(title = stringResource(R.string.settings_playback)) {
            // 播放内核（U3-A）：默认 AUTO（Media3 快速路径，失败自动切 mpv 兼容内核）
            Text(stringResource(R.string.settings_playback_engine), style = MaterialTheme.typography.bodyLarge)
            EngineModeSelector(
                mode = prefs.playbackEngineMode,
                onSelect = { mode ->
                    viewModel.update { p -> p.copy(playbackEngineMode = mode) }
                },
            )

            VisualEffectsSettingsEntry(
                prefs = prefs,
                onClick = { showVisualEffectsSettings = true },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            SettingSlider(
                label = stringResource(R.string.settings_default_speed),
                value = prefs.defaultPlaybackSpeed,
                valueText = stringResource(R.string.settings_speed_two_decimals, prefs.defaultPlaybackSpeed),
                range = 0.25f..2.0f,
                onValueChange = { newValue ->
                    viewModel.update { p -> p.copy(defaultPlaybackSpeed = newValue) }
                },
            )

            SettingSlider(
                label = stringResource(R.string.settings_subtitle_size),
                value = prefs.subtitleSizeSp.toFloat(),
                valueText = stringResource(R.string.settings_subtitle_size_value, prefs.subtitleSizeSp),
                range = 12f..32f,
                onValueChange = { newValue ->
                    viewModel.update { p -> p.copy(subtitleSizeSp = newValue.roundToInt()) }
                },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            SettingSwitch(
                label = stringResource(R.string.settings_prefer_hardware_decoding),
                checked = prefs.enableHardwareDecoding,
                onCheckedChange = { viewModel.update { p -> p.copy(enableHardwareDecoding = it) } },
            )
            SettingSwitch(
                label = stringResource(R.string.settings_prefer_direct_play),
                checked = prefs.preferDirectPlay,
                onCheckedChange = { viewModel.update { p -> p.copy(preferDirectPlay = it) } },
            )
            SettingSwitch(
                label = stringResource(R.string.settings_auto_play_next_episode),
                checked = prefs.autoPlayNextEpisode,
                onCheckedChange = { viewModel.update { p -> p.copy(autoPlayNextEpisode = it) } },
            )
            SettingSwitch(
                label = stringResource(R.string.settings_precise_resume_seek),
                checked = prefs.preciseResumeSeek,
                onCheckedChange = { viewModel.update { p -> p.copy(preciseResumeSeek = it) } },
            )
            SettingSwitch(
                label = stringResource(R.string.settings_show_media_info),
                checked = prefs.showPlayerInfoOverlay,
                onCheckedChange = { viewModel.update { p -> p.copy(showPlayerInfoOverlay = it) } },
            )
            // 条目 56：只控制控制栏按钮显隐，不改变播放/暂停逻辑本身。
            SettingSwitch(
                label = "显示播放按钮",
                checked = prefs.showPlayerPlayButton,
                onCheckedChange = { viewModel.update { p -> p.copy(showPlayerPlayButton = it) } },
            )
            // 专业/精简开关（P1）：只改播放信息面板密度，不重建播放、不改内核/画质。
            SettingSwitch(
                label = stringResource(R.string.settings_professional_info),
                checked = prefs.professionalInfo.expertMode,
                onCheckedChange = { expertMode ->
                    viewModel.update { p ->
                        p.copy(professionalInfo = p.professionalInfo.copy(expertMode = expertMode))
                    }
                },
            )
            SettingSwitch(
                label = stringResource(R.string.settings_auto_landscape),
                checked = prefs.autoLandscape,
                onCheckedChange = { viewModel.update { p -> p.copy(autoLandscape = it) } },
            )
            SettingSwitch(
                label = stringResource(R.string.settings_immersive_bars),
                checked = prefs.immersiveBars,
                onCheckedChange = { viewModel.update { p -> p.copy(immersiveBars = it) } },
            )

            }

            // 徽章包（条目 118 + 收尾项 3）：内置包可重命名不可删除；自建包可重命名可删除。
            SettingsSection(title = "徽章包") {
                allBadgePacks(prefs.customBadgePacks).forEach { pack ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Text(
                            resolveBadgePackName(pack, prefs.badgePackNames),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        if (pack.custom) {
                            TextButton(
                                onClick = {
                                    viewModel.update { current ->
                                        current.copy(
                                            customBadgePacks = deleteBadgePack(current.customBadgePacks, pack.id),
                                            badgePackNames = current.badgePackNames - pack.id,
                                        )
                                    }
                                },
                            ) { Text("删除") }
                        }
                        TextButton(
                            onClick = {
                                renamingBadgePack = pack
                                badgePackNameInput = resolveBadgePackName(pack, prefs.badgePackNames)
                            },
                        ) { Text("重命名") }
                    }
                }
                TextButton(
                    onClick = {
                        creatingBadgePack = true
                        newBadgePackName = ""
                    },
                ) { Text("新增徽章包") }
            }

            // 播放器手势（U3-B）：独立于默认倍速的 9 项手势偏好
            SettingsSection(title = stringResource(R.string.settings_player_gestures)) {
            SettingSwitch(
                label = stringResource(R.string.settings_gesture_scrub),
                checked = prefs.gestures.scrubEnabled,
                onCheckedChange = { viewModel.update { p -> p.copy(gestures = p.gestures.copy(scrubEnabled = it)) } },
            )

            SettingSwitch(
                label = stringResource(R.string.settings_gesture_double_tap_rewind),
                checked = prefs.gestures.doubleTapSeekBackwardEnabled,
                onCheckedChange = { viewModel.update { p -> p.copy(gestures = p.gestures.copy(doubleTapSeekBackwardEnabled = it)) } },
            )
            if (prefs.gestures.doubleTapSeekBackwardEnabled) {
                SettingSlider(
                    label = stringResource(R.string.settings_gesture_rewind_seconds),
                    value = prefs.gestures.doubleTapSeekBackwardSeconds.toFloat(),
                    valueText = stringResource(R.string.settings_seconds_value, prefs.gestures.doubleTapSeekBackwardSeconds),
                    range = 5f..60f,
                    onValueChange = { newValue ->
                        viewModel.update { p ->
                            p.copy(gestures = p.gestures.copy(doubleTapSeekBackwardSeconds = newValue.roundToInt()))
                        }
                    },
                )
            }

            SettingSwitch(
                label = stringResource(R.string.settings_gesture_double_tap_forward),
                checked = prefs.gestures.doubleTapSeekForwardEnabled,
                onCheckedChange = { viewModel.update { p -> p.copy(gestures = p.gestures.copy(doubleTapSeekForwardEnabled = it)) } },
            )
            if (prefs.gestures.doubleTapSeekForwardEnabled) {
                SettingSlider(
                    label = stringResource(R.string.settings_gesture_forward_seconds),
                    value = prefs.gestures.doubleTapSeekForwardSeconds.toFloat(),
                    valueText = stringResource(R.string.settings_seconds_value, prefs.gestures.doubleTapSeekForwardSeconds),
                    range = 5f..60f,
                    onValueChange = { newValue ->
                        viewModel.update { p ->
                            p.copy(gestures = p.gestures.copy(doubleTapSeekForwardSeconds = newValue.roundToInt()))
                        }
                    },
                )
            }

            SettingSwitch(
                label = stringResource(R.string.settings_gesture_double_tap_sides_overlay),
                checked = prefs.gestures.doubleTapSidesToggleOverlay,
                onCheckedChange = { viewModel.update { p -> p.copy(gestures = p.gestures.copy(doubleTapSidesToggleOverlay = it)) } },
            )
            Text(
                stringResource(R.string.settings_gesture_double_tap_sides_overlay_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SettingSwitch(
                label = stringResource(R.string.settings_gesture_long_press_speed),
                checked = prefs.gestures.longPressSpeedEnabled,
                onCheckedChange = { viewModel.update { p -> p.copy(gestures = p.gestures.copy(longPressSpeedEnabled = it)) } },
            )
            if (prefs.gestures.longPressSpeedEnabled) {
                SettingSwitch(
                    label = stringResource(R.string.settings_gesture_long_press_directional),
                    checked = prefs.gestures.longPressDirectionalEnabled,
                    onCheckedChange = { viewModel.update { p -> p.copy(gestures = p.gestures.copy(longPressDirectionalEnabled = it)) } },
                )
                SettingSlider(
                    label = stringResource(R.string.settings_gesture_default_long_press_speed),
                    value = prefs.gestures.longPressDefaultSpeed,
                    valueText = stringResource(R.string.settings_speed_one_decimal, prefs.gestures.longPressDefaultSpeed),
                    range = 1f..4f,
                    onValueChange = { newValue ->
                        viewModel.update { p -> p.copy(gestures = p.gestures.copy(longPressDefaultSpeed = newValue)) }
                    },
                )
                Text(stringResource(R.string.settings_gesture_min_speed), style = MaterialTheme.typography.bodyLarge)
                Row(modifier = Modifier.fillMaxWidth()) {
                    SpeedMinOption(
                        label = stringResource(R.string.settings_speed_one_decimal, 0.5f),
                        description = stringResource(R.string.settings_gesture_regular_slow_motion),
                        value = 0.5f,
                        current = prefs.gestures.longPressSpeedMin,
                        onSelect = { v ->
                            viewModel.update { p -> p.copy(gestures = p.gestures.copy(longPressSpeedMin = v)) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SpeedMinOption(
                        label = stringResource(R.string.settings_speed_one_decimal, 0.1f),
                        description = stringResource(R.string.settings_gesture_frame_level_slow_motion),
                        value = 0.1f,
                        current = prefs.gestures.longPressSpeedMin,
                        onSelect = { v ->
                            viewModel.update { p -> p.copy(gestures = p.gestures.copy(longPressSpeedMin = v)) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            }

            AboutSection()
        }
    }

    if (showVisualEffectsSettings) {
        val visualPreferences = prefs.playerVisualEffects.normalized()
        val visualSourcePalette = remember(visualPreferences.preset, visualPreferences.intensity) {
            PlayerVisualPresetMapper.resolve(
                preset = visualPreferences.preset,
                intensity = visualPreferences.intensity,
                targetFps = 30,
            ).palette
        }
        val visualChrome = remember(visualSourcePalette) {
            PlayerVisualPalette.from(visualSourcePalette)
        }
        ModalBottomSheet(
            onDismissRequest = { showVisualEffectsSettings = false },
            containerColor = visualChrome.surface,
            contentColor = visualChrome.onSurface,
            dragHandle = {
                BottomSheetDefaults.DragHandle(color = visualChrome.onSurfaceVariant)
            },
        ) {
            PlayerVisualSettingsPanel(
                preferences = visualPreferences,
                onPreferencesChanged = { visual ->
                    viewModel.update { current -> current.copy(playerVisualEffects = visual) }
                },
                onRestoreDefaults = viewModel::resetPlayerVisualEffects,
                audioReactiveAvailable = null,
                previewRunning = visualPreviewRunningOverride
                    ?: lifecycleState.isAtLeast(Lifecycle.State.STARTED),
            )
        }
    }

    renamingBadgePack?.let { pack ->
        MediaHubDialog(
            title = "重命名徽章包",
            onDismiss = { renamingBadgePack = null },
            content = {
                OutlinedTextField(
                    value = badgePackNameInput,
                    onValueChange = { badgePackNameInput = it },
                    singleLine = true,
                    label = { Text("显示名称") },
                )
            },
            confirmLabel = "保存",
            onConfirm = {
                val name = badgePackNameInput.trim()
                viewModel.update { current -> current.copy(badgePackNames = current.badgePackNames + (pack.id to name)) }
                renamingBadgePack = null
            },
        )
    }

    // 收尾项 3：自定义徽章包新增（id 由 nextCustomBadgePackId 保证不与已有包冲突）。
    if (creatingBadgePack) {
        MediaHubDialog(
            title = "新增徽章包",
            onDismiss = { creatingBadgePack = false },
            content = {
                OutlinedTextField(
                    value = newBadgePackName,
                    onValueChange = { newBadgePackName = it },
                    singleLine = true,
                    label = { Text("名称") },
                )
            },
            confirmLabel = "创建",
            onConfirm = {
                val name = newBadgePackName.trim()
                if (name.isNotEmpty()) {
                    viewModel.update { current ->
                        val id = nextCustomBadgePackId(allBadgePacks(current.customBadgePacks).map { pack -> pack.id })
                        current.copy(
                            customBadgePacks = current.customBadgePacks +
                                BadgePack(id = id, defaultName = name, custom = true),
                        )
                    }
                }
                creatingBadgePack = false
            },
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    com.mediahub.core.ui.MediaHubCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            com.mediahub.core.ui.MediaHubSectionHeader(title = title)
            content()
        }
    }
}

@Composable
internal fun VisualEffectsSettingsEntry(
    prefs: UserPreferences,
    onClick: () -> Unit,
) {
    val visual = prefs.playerVisualEffects
    val summary = if (!visual.enabled) {
        stringResource(CoreUiR.string.player_visual_effects_summary_off)
    } else {
        stringResource(
            CoreUiR.string.player_visual_effects_summary_format,
            playerVisualPresetName(visual.preset),
            visualPerformanceModeName(visual.performanceMode),
        )
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(PlayerVisualTestTags.SETTINGS_ENTRY),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(CoreUiR.string.player_visual_effects_title),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun EngineModeSelector(
    mode: PlaybackEngineMode,
    onSelect: (PlaybackEngineMode) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        EngineModeOption(
            stringResource(R.string.settings_engine_auto),
            stringResource(R.string.settings_engine_auto_description),
            PlaybackEngineMode.AUTO, mode, onSelect, Modifier.weight(1.2f),
        )
        EngineModeOption(
            stringResource(R.string.settings_engine_media3),
            stringResource(R.string.settings_engine_media3_description),
            PlaybackEngineMode.MEDIA3, mode, onSelect, Modifier.weight(1f),
        )
        EngineModeOption(
            stringResource(R.string.settings_engine_mpv),
            stringResource(R.string.settings_engine_mpv_description),
            PlaybackEngineMode.MPV, mode, onSelect, Modifier.weight(1f),
        )
    }
}

@Composable
private fun EngineModeOption(
    label: String,
    description: String,
    value: PlaybackEngineMode,
    current: PlaybackEngineMode,
    onSelect: (PlaybackEngineMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = if (value == current) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    androidx.compose.ui.graphics.Color.Transparent
                },
                shape = MaterialTheme.shapes.medium,
            )
            .selectable(
                selected = value == current,
                role = Role.RadioButton,
                onClick = { onSelect(value) },
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = value == current, onClick = null)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            description,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SpeedMinOption(
    label: String,
    description: String,
    value: Float,
    current: Float,
    onSelect: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .selectable(
                selected = value == current,
                role = Role.RadioButton,
                onClick = { onSelect(value) },
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = value == current, onClick = null)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            description,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingSlider(
    label: String,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(valueText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun SettingSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private const val GITHUB_REPO = "https://github.com/fwzm/MediaHub"

@Composable
private fun AboutSection() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    val versionName = remember {
        try {
            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pkgInfo.versionName ?: "0.0.0"
        } catch (_: Exception) {
            "0.0.0"
        }
    }

    com.mediahub.core.ui.MediaHubSectionHeader(title = stringResource(R.string.settings_about))

    com.mediahub.core.ui.MediaHubCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Text(
                stringResource(R.string.settings_product_name),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(R.string.settings_version, versionName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.settings_product_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(modifier = Modifier.height(12.dp))

            // GitHub 链接
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { uriHandler.openUri(GITHUB_REPO) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Column {
                        Text(
                            stringResource(R.string.settings_github),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            GITHUB_REPO,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            textDecoration = TextDecoration.Underline,
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 反馈入口
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { uriHandler.openUri("$GITHUB_REPO/issues") }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Column {
                        Text(
                            stringResource(R.string.settings_feedback),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            stringResource(R.string.settings_feedback_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
