package com.mediahub.feature.player

import android.Manifest
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mediahub.core.common.NavArgCodec
import com.mediahub.core.database.prefs.UserPreferencesRepository
import com.mediahub.core.database.prefs.UserPreferencesStore
import com.mediahub.core.database.repository.ProgressStore
import com.mediahub.core.database.repository.ServerStore
import com.mediahub.core.logging.LogTag
import com.mediahub.core.logging.Logger
import com.mediahub.core.ui.effects.PlayerVisualTestTags
import com.mediahub.core.ui.effects.PlayerVisualSemantics
import com.mediahub.core.ui.effects.PlayerVisualMaskConfig
import com.mediahub.model.MediaDetail
import com.mediahub.model.MediaItem
import com.mediahub.model.MediaServer
import com.mediahub.model.MediaType
import com.mediahub.model.PlaybackOptions
import com.mediahub.model.PlaybackProgress
import com.mediahub.model.PlaybackSource
import com.mediahub.model.PlayerVisualEffectsPreferences
import com.mediahub.model.PlayerVisualPreset
import com.mediahub.model.ServerType
import com.mediahub.model.UserPreferences
import com.mediahub.player.engine.EngineKind
import com.mediahub.player.engine.InMemoryEnginePreferenceHistory
import com.mediahub.player.engine.PlaybackEngineCreator
import com.mediahub.player.engine.PlaybackEnginePort
import com.mediahub.player.engine.PlaybackEvent
import com.mediahub.player.engine.PlaybackSession
import com.mediahub.player.engine.PlaybackUiState
import com.mediahub.player.engine.SeekMode
import com.mediahub.player.engine.TrackSelection
import com.mediahub.player.engine.TrackSelectionResult
import com.mediahub.provider.api.ConnectionStatus
import com.mediahub.provider.api.MediaDetailProvider
import com.mediahub.provider.api.MediaPlaybackProvider
import com.mediahub.provider.api.MediaProvider
import com.mediahub.provider.api.MediaProviderRegistry
import com.mediahub.provider.api.ProviderCapability
import com.mediahub.provider.api.ProviderCategory
import com.mediahub.provider.api.ProviderDescriptor
import com.mediahub.provider.api.ProviderHandle
import com.mediahub.provider.api.ProviderStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerRouteVisualEffectsTest {
    @get:Rule
    val composeRule = createComposeRule()
    private val routeVisible = mutableStateOf(false)
    private val viewModelStores = mutableListOf<ViewModelStore>()
    private var originalPreferences: UserPreferences? = null
    private var preferencesStore: UserPreferencesStore? = null
    private var lastEngine: FakeEngine? = null
    private var mediaKeyAudioOutput: AudioTrack? = null

    @Test
    fun productionGroupedTrackRowsUseExactSnapshotAddresses() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "com.mediahub.feature.player.test")
        val preferences = UserPreferencesStore(context)
        preferencesStore = preferences
        originalPreferences = runBlocking { preferences.flow.first() }
        runBlocking { preferences.update { UserPreferences(autoLandscape = false, immersiveBars = false,
            playerVisualEffects = PlayerVisualEffectsPreferences.Default.copy(enabled = false)) } }
        val vm = createViewModel(preferences)
        routeVisible.value = true
        composeRule.setContent { MaterialTheme { if (routeVisible.value) PlayerRoute(onBack = {}, viewModel = vm) } }
        composeRule.waitUntil(10_000) { vm.resolveState.value is ResolveState.Ready }
        val engine = checkNotNull(lastEngine)
        composeRule.runOnIdle {
            engine.uiState.value = engine.uiState.value.copy(
                audioTracks = listOf(com.mediahub.model.AudioTrack(0, title = "audio-first"),
                    com.mediahub.model.AudioTrack(1, title = "audio-second")),
                subtitleTracks = listOf(com.mediahub.model.SubtitleTrack(0, title = "text-first"),
                    com.mediahub.model.SubtitleTrack(1, title = "text-second")),
                trackRowMap = com.mediahub.player.engine.TrackRowMap(
                    audio = mapOf(0 to TrackSelection(0, 0, 777L), 1 to TrackSelection(0, 1, 777L)),
                    subtitle = mapOf(0 to TrackSelection(0, 0, 777L), 1 to TrackSelection(0, 1, 777L)),
                    snapshotToken = 777L))
        }
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_audio_tracks_description)).performClick()
        composeRule.onNodeWithText("audio-second", substring = true).performClick()
        composeRule.runOnIdle { assertEquals(TrackSelection(0, 1, 777L), engine.audioSelection) }
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_subtitles_description)).performClick()
        composeRule.onNodeWithText("text-second", substring = true).performClick()
        composeRule.runOnIdle { assertEquals(TrackSelection(0, 1, 777L), engine.subtitleSelection) }
        assertEquals(1, engine.playCount)
    }

    @Test
    fun productionSystemMediaKeysPausePlayAndToggleExactlyOnce() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        check(context.packageName == "com.mediahub.feature.player.test")
        val preferences = UserPreferencesStore(context)
        preferencesStore = preferences
        originalPreferences = runBlocking { preferences.flow.first() }
        runBlocking { preferences.update { UserPreferences(autoLandscape = false, immersiveBars = false,
            playerVisualEffects = PlayerVisualEffectsPreferences.Default.copy(enabled = false)) } }
        val vm = createViewModel(preferences, playOnStart = true)
        val routeOwner = object : androidx.lifecycle.LifecycleOwner {
            val registry = androidx.lifecycle.LifecycleRegistry(this)
            override val lifecycle: androidx.lifecycle.Lifecycle get() = registry
        }
        instrumentation.runOnMainSync {
            routeOwner.registry.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        }
        routeVisible.value = true
        composeRule.setContent { MaterialTheme {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.lifecycle.compose.LocalLifecycleOwner provides routeOwner,
            ) { if (routeVisible.value) PlayerRoute(onBack = {}, viewModel = vm) }
        } }
        composeRule.waitUntil(10_000) { vm.resolveState.value is ResolveState.Ready && vm.uiState.value.playWhenReady }
        composeRule.waitForIdle()
        val engine = checkNotNull(lastEngine)
        fun sendKey(key: String) {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.uiAutomation.executeShellCommand("input keyevent $key"),
            ).use { it.readBytes() }
            instrumentation.waitForIdleSync()
        }
        // A real STARTED audio UID is how Android selects the addressed media session.
        // FakeEngine state alone never registers audio playback with the system service.
        val output = startControlledMediaOutput()
        assertEquals(AudioTrack.PLAYSTATE_PLAYING, output.playState)
        var ownSessionPresent = false
        var addressed = false
        try {
            composeRule.waitUntil(10_000) {
                val dump = android.os.ParcelFileDescriptor.AutoCloseInputStream(
                    instrumentation.uiAutomation.executeShellCommand("dumpsys media_session"),
                ).bufferedReader().use { it.readText() }
                val owner = context.packageName + "/MediaHub.Foreground"
                ownSessionPresent = dump.contains(owner)
                addressed = dump.lineSequence().any {
                    it.trim().startsWith("Media button session is ") && it.contains(owner)
                }
                addressed
            }
        } finally {
            Log.i("SystemMediaKeyTest", "ownSession=$ownSessionPresent addressed=$addressed audioState=${output.playState}")
        }
        sendKey("KEYCODE_MEDIA_PAUSE")
        composeRule.waitUntil(10_000) { !vm.uiState.value.playWhenReady }
        val pausedPosition = vm.uiState.value.positionMs
        val pausedCount = engine.toggleCount
        sendKey("KEYCODE_MEDIA_PAUSE")
        composeRule.runOnIdle { engine.advanceBy(5_000L) }
        assertEquals(pausedPosition, engine.uiState.value.positionMs)
        assertEquals("Explicit Pause is idempotent", pausedCount, engine.toggleCount)
        composeRule.mainClock.autoAdvance = false
        instrumentation.runOnMainSync {
            routeOwner.registry.currentState = androidx.lifecycle.Lifecycle.State.CREATED
        }
        sendKey("KEYCODE_MEDIA_PLAY")
        assertFalse("ON_STOP must reject commands without waiting for another Compose frame", engine.uiState.value.playWhenReady)
        assertEquals(pausedCount, engine.toggleCount)
        instrumentation.runOnMainSync {
            routeOwner.registry.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        sendKey("KEYCODE_MEDIA_PLAY")
        composeRule.waitUntil(10_000) { vm.uiState.value.playWhenReady }
        composeRule.runOnIdle { engine.advanceBy(5_000L) }
        assertEquals(pausedPosition + 5_000L, engine.uiState.value.positionMs)
        val playingCount = engine.toggleCount
        sendKey("KEYCODE_MEDIA_PLAY")
        assertEquals("Explicit Play is idempotent", playingCount, engine.toggleCount)
        sendKey("KEYCODE_MEDIA_PLAY_PAUSE")
        composeRule.waitUntil(10_000) { !vm.uiState.value.playWhenReady }
        assertEquals("Down/up must produce one toggle", playingCount + 1, engine.toggleCount)
        composeRule.runOnIdle { routeVisible.value = false }
        composeRule.waitForIdle()
        sendKey("KEYCODE_MEDIA_PLAY")
        assertEquals("Disposed route cannot receive media commands", playingCount + 1, engine.toggleCount)
        assertEquals(1, engine.playCount)
    }

    @Test
    fun productionPauseSeekAndResumeControlsPreserveControlledProgress() {
        Log.i("PlayerControlTest", "start controlled playback route")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "com.mediahub.feature.player.test")
        val preferences = UserPreferencesStore(context)
        preferencesStore = preferences
        originalPreferences = runBlocking { preferences.flow.first() }
        runBlocking { preferences.update { UserPreferences(autoLandscape = false, immersiveBars = false,
            playerVisualEffects = PlayerVisualEffectsPreferences.Default.copy(enabled = false)) } }
        val vm = createViewModel(preferences, playOnStart = true)
        routeVisible.value = true
        composeRule.setContent { MaterialTheme { if (routeVisible.value) PlayerRoute(onBack = {}, viewModel = vm) } }
        composeRule.waitUntil(10_000) { vm.resolveState.value is ResolveState.Ready && vm.uiState.value.isPlaying }
        Log.i("PlayerControlTest", "route ready")
        val engine = checkNotNull(lastEngine)
        composeRule.runOnIdle { engine.advanceBy(10_000L) }
        composeRule.waitUntil(10_000) { vm.uiState.value.positionMs == 22_000L }
        // The production buffering spinner owns an infinite animation. Freeze its frame
        // clock before enabling it, otherwise a pointer lookup waits for animation idle.
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnIdle { engine.beginBuffering() }
        composeRule.waitUntil(10_000) {
            composeRule.mainClock.advanceTimeByFrame()
            vm.uiState.value.isBuffering && !vm.uiState.value.isPlaying
        }
        Log.i("PlayerControlTest", "buffering pause control")

        // Exercise actual pointer delivery through the production control/gesture layers.
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_pause))
            .assertIsDisplayed().performTouchInput { click() }
        composeRule.waitUntil(10_000) {
            composeRule.mainClock.advanceTimeByFrame()
            !vm.uiState.value.playWhenReady
        }
        assertEquals(1, engine.toggleCount)
        composeRule.runOnIdle { engine.finishBuffering() }
        repeat(3) {
            composeRule.runOnIdle { engine.advanceBy(5_000L) }
            composeRule.mainClock.advanceTimeBy(5_000L)
            assertEquals(22_000L, vm.uiState.value.positionMs)
        }
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(30_000f)) }
        composeRule.waitUntil(10_000) {
            composeRule.mainClock.advanceTimeByFrame()
            vm.uiState.value.positionMs == 30_000L
        }
        assertEquals(listOf(30_000L to SeekMode.COMMIT), engine.seeks)
        composeRule.runOnIdle { engine.advanceBy(5_000L) }
        assertEquals(30_000L, engine.uiState.value.positionMs)
        assertFalse(engine.uiState.value.isPlaying)
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_play))
            .assertIsDisplayed().performTouchInput { click() }
        composeRule.waitUntil(10_000) {
            composeRule.mainClock.advanceTimeByFrame()
            vm.uiState.value.isPlaying
        }
        composeRule.runOnIdle { engine.advanceBy(5_000L) }
        composeRule.waitUntil(10_000) {
            composeRule.mainClock.advanceTimeByFrame()
            vm.uiState.value.positionMs == 35_000L
        }
        assertEquals(2, engine.toggleCount)
        assertEquals(1, engine.playCount)
        Log.i("PlayerControlTest", "pause freeze seek resume assertions complete")
    }

    @Test
    fun productionPlayerInformationAndSubtitleActionsPreservePlaybackSession() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = UserPreferencesStore(context)
        preferencesStore = preferences
        originalPreferences = runBlocking { preferences.flow.first() }
        runBlocking { preferences.update { UserPreferences(autoLandscape = false, immersiveBars = false,
            playerVisualEffects = PlayerVisualEffectsPreferences.Default.copy(enabled = false)) } }
        val memory = object : com.mediahub.core.database.repository.SubtitleMemoryStore {
            @Volatile var entry: com.mediahub.core.database.repository.SubtitleMemoryEntry? = null
            override suspend fun recall(versionKey: String) = entry
            override suspend fun remember(entry: com.mediahub.core.database.repository.SubtitleMemoryEntry) { this.entry = entry }
            override suspend fun forget(versionKey: String) { entry = null }
        }
        val candidate = com.mediahub.provider.api.DiscoveredSubtitle(
            id = "fixture.zh", name = "fixture.zh", fileName = "fixture.zh.srt", extension = "srt",
            language = "zh", uri = "content://a4-fixture/subtitle.srt",
        )
        val discovery = object : com.mediahub.provider.api.MediaSubtitleDiscoveryProvider {
            override suspend fun discoverSubtitles(video: MediaItem) = listOf(candidate)
        }
        val vm = createViewModel(preferences, memory, discovery)
        routeVisible.value = true
        composeRule.setContent { MaterialTheme { if (routeVisible.value) PlayerRoute(onBack = {}, viewModel = vm) } }
        composeRule.waitUntil(10_000) { vm.resolveState.value is ResolveState.Ready && vm.subtitleCenter.value.discovered.size == 1 }
        val engine = checkNotNull(lastEngine)
        val initialSource = vm.playbackSource.value
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_info_entry_description)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.player_info_expert_toggle)).assertIsDisplayed()
        captureVisualEvidence(composeRule, "a-four-player-information")
        composeRule.onNode(isToggleable()).performClick()
        composeRule.waitUntil(10_000) { vm.preferences.value?.professionalInfo?.expertMode == false }
        assertFalse(runBlocking { preferences.flow.first() }.professionalInfo.expertMode)
        composeRule.onNode(isToggleable()).performClick()
        composeRule.waitUntil(10_000) { vm.preferences.value?.professionalInfo?.expertMode == true }
        dismissProductSheet()
        composeRule.onNodeWithContentDescription(context.getString(R.string.player_subtitles_description)).performClick()
        composeRule.onNodeWithText(candidate.name).performScrollToWithClock(composeRule).performClick()
        composeRule.waitUntil(10_000) { vm.subtitleCenter.value.selectedExternalId == candidate.id && memory.entry?.subtitleId == candidate.id }
        assertEquals(candidate.id, memory.entry!!.subtitleId)
        composeRule.onNodeWithText("+0.5s").performScrollToWithClock(composeRule).performClick()
        composeRule.waitUntil(10_000) { memory.entry?.offsetMs == 500L }
        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Selected, true) and
                SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton),
            useUnmergedTree = true,
        ).assertCountEquals(1) // An active external subtitle cannot also show Off.
        val titleWidth = composeRule.onNodeWithText(checkNotNull(engine.uiState.value.mediaTitle))
            .fetchSemanticsNode().boundsInRoot.width
        assertTrue("portrait action buttons must leave a readable title row",
            titleWidth >= context.resources.configuration.screenWidthDp * context.resources.displayMetrics.density / 2f)
        captureVisualEvidence(composeRule, "a-four-player-subtitle-selected")
        composeRule.onNodeWithText(context.getString(R.string.player_subtitles_off)).performScrollToWithClock(composeRule).performClick()
        composeRule.waitUntil(10_000) { vm.subtitleCenter.value.selectedExternalId == null && memory.entry?.subtitleId == null }
        assertTrue(engine.subtitleOff)
        assertEquals(1, engine.playCount)
        assertEquals(12_000L, engine.uiState.value.positionMs)
        org.junit.Assert.assertSame(initialSource, vm.playbackSource.value)
        assertEquals(listOf(candidate.id), engine.loaded)
        dismissProductSheet()
    }

    private fun dismissProductSheet() {
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.Dismiss) { assertTrue(it()) }
        composeRule.waitUntil(10_000) {
            composeRule.mainClock.advanceTimeBy(50)
            composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss), useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        }
    }

    private fun startControlledMediaOutput(): AudioTrack {
        val frames = 48_000
        val silence = ByteArray(frames * 2)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(frames)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(silence.size).build()
        mediaKeyAudioOutput = track
        check(track.write(silence, 0, silence.size) == silence.size)
        check(track.state == AudioTrack.STATE_INITIALIZED)
        check(track.setLoopPoints(0, frames, -1) == AudioTrack.SUCCESS)
        track.play()
        return track
    }

    @After
    fun restoreTestState() {
        mediaKeyAudioOutput?.let { track ->
            runCatching { track.stop() }
            track.release()
        }
        mediaKeyAudioOutput = null
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread {
            routeVisible.value = false
            viewModelStores.forEach(ViewModelStore::clear)
        }
        val original = originalPreferences ?: return
        runBlocking { preferencesStore?.update { original } }
    }

    @Test
    fun productionPlayerRoutePersistsAllPresetsIntensityAndOffAcrossReentry() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val preferences = UserPreferencesStore(context)
        preferencesStore = preferences
        originalPreferences = runBlocking { preferences.flow.first() }
        // This library's instrumentation APK is the target, never the installed MediaHub app.
        // Grant only its declared permission so selecting Spectrum cannot show an OS dialog.
        check(context.packageName == "com.mediahub.feature.player.test")
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
        runBlocking {
            preferences.update {
                UserPreferences(
                    autoLandscape = false,
                    immersiveBars = false,
                    playerVisualEffects = PlayerVisualEffectsPreferences.Default.copy(enabled = false),
                )
            }
        }
        val viewModel = createViewModel(preferences)
        val currentViewModel = mutableStateOf(viewModel)
        routeVisible.value = true

        composeRule.setContent {
            MaterialTheme {
                if (routeVisible.value) {
                    PlayerRoute(onBack = {}, viewModel = currentViewModel.value)
                }
            }
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            viewModel.resolveState.value is ResolveState.Ready &&
                viewModel.preferences.value?.playerVisualEffects?.enabled == false
        }

        openSheet()

        // The production route owns a real frame clock once a preset is enabled. Freeze the
        // Compose test clock after the sheet entrance animation so Espresso can synchronize the
        // persistence assertions without treating the intentionally-running renderer as idle.
        composeRule.mainClock.autoAdvance = false

        selectPreset(PlayerVisualTestTags.PRESET_AURORA, PlayerVisualPreset.AURORA, viewModel)
        assertEquals(PlayerVisualEffectsPreferences.DEFAULT_INTENSITY, persistedVisual().intensity, 0f)
        capturePreview("aurora")
        closeSheet()
        captureVisualEvidence(composeRule, "player-default")
        openSheet()
        capturePreview("visual-entry")

        selectPreset(PlayerVisualTestTags.PRESET_LIQUID, PlayerVisualPreset.LIQUID, viewModel)
        capturePreview("liquid")

        selectPreset(PlayerVisualTestTags.PRESET_SPECTRUM, PlayerVisualPreset.SPECTRUM, viewModel)
        // FakeEngine deliberately publishes no spectrum. The real route must time out into
        // the explicit unavailable state, not claim that this fixture has healthy audio.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.onAllNodesWithTag(PlayerVisualTestTags.AUDIO_UNAVAILABLE)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(PlayerVisualTestTags.AUDIO_UNAVAILABLE)
            .performScrollToWithClock(composeRule)
            .assertIsDisplayed()
        capturePreview("spectrum")

        composeRule.onNodeWithTag(PlayerVisualTestTags.INTENSITY)
            .performScrollToWithClock(composeRule)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.65f) }
        awaitVisual(viewModel) { it.intensity == 0.65f }
        assertEquals(0.65f, persistedVisual().intensity, 0.001f)

        composeRule.onNodeWithTag(PlayerVisualTestTags.PRESET_OFF)
            .performScrollToWithClock(composeRule)
            .performClick()
        awaitVisual(viewModel) { !it.enabled && it.preset == PlayerVisualPreset.SPECTRUM }
        assertOverlay(PlayerVisualPreset.SPECTRUM, expectedFps = 0)
        capturePreview("off")
        val storedOff = persistedVisual()
        assertFalse(storedOff.enabled)
        assertEquals(PlayerVisualPreset.SPECTRUM, storedOff.preset)
        assertEquals(0.65f, storedOff.intensity, 0.001f)
        closeSheet()

        // Dispose the actual route and controller, construct a new repository/controller, then
        // re-enter. This proves screen reentry with DataStore (not a process-death claim).
        composeRule.runOnUiThread { routeVisible.value = false }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithTag(PlayerVisualTestTags.PLAYER_ENTRY).assertDoesNotExist()
        composeRule.runOnUiThread { viewModelStores.first().clear() }
        val reopenedStore = UserPreferencesStore(context)
        assertEquals(storedOff, runBlocking { reopenedStore.flow.first() }.playerVisualEffects)
        val reopenedViewModel = createViewModel(reopenedStore)
        composeRule.runOnUiThread {
            currentViewModel.value = reopenedViewModel
            routeVisible.value = true
        }
        awaitVisual(reopenedViewModel) { it == storedOff }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.mainClock.advanceTimeByFrame()
            reopenedViewModel.resolveState.value is ResolveState.Ready
        }
        assertOverlay(PlayerVisualPreset.SPECTRUM, expectedFps = 0)
        openSheet()
        composeRule.onNodeWithTag(PlayerVisualTestTags.PRESET_OFF)
            .performScrollToWithClock(composeRule)
            .assertIsDisplayed()
            .assertIsSelected()
        assertEquals(storedOff, persistedVisual())
    }

    private fun openSheet() {
        Log.i("PlayerVisualPathTest", "openSheet: click entry")
        composeRule.onNodeWithTag(PlayerVisualTestTags.PLAYER_ENTRY).assertIsDisplayed().performClick()
        // A visible sliver is not a completed entrance. Await the actual expanded geometry.
        expandVisualSheetWithClock(composeRule)
        Log.i("PlayerVisualPathTest", "openSheet: visible")
    }

    private fun closeSheet() {
        Log.i("PlayerVisualPathTest", "closeSheet: dismiss")
        // Material3 Back collapses an expanded sheet before dismissing it. Use the real
        // user-accessible Dismiss action on its drag handle, which animates directly to Hidden.
        composeRule.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss),
            useUnmergedTree = true,
        ).performSemanticsAction(SemanticsActions.Dismiss) { dismiss ->
            assertTrue("the sheet must accept its accessibility dismiss action", dismiss())
        }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.mainClock.advanceTimeBy(50)
            composeRule.onAllNodesWithTag(PlayerVisualTestTags.SETTINGS)
                .fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag(PlayerVisualTestTags.SETTINGS).assertDoesNotExist()
        Log.i("PlayerVisualPathTest", "closeSheet: gone")
    }

    private fun selectPreset(tag: String, preset: PlayerVisualPreset, viewModel: PlayerViewModel) {
        Log.i("PlayerVisualPathTest", "selectPreset: $preset scroll/click")
        composeRule.onNodeWithTag(tag).performScrollToWithClock(composeRule).performClick()
        Log.i("PlayerVisualPathTest", "selectPreset: $preset await preferences")
        awaitVisual(viewModel) { it.enabled && it.preset == preset }
        assertTrue(persistedVisual().enabled)
        assertEquals(preset, persistedVisual().preset)
        composeRule.onNodeWithTag(PlayerVisualTestTags.OVERLAY, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(PlayerVisualSemantics.Preset, preset.name))
        assertAmbientIsBelowSubtitleSafeBand()
        Log.i("PlayerVisualPathTest", "selectPreset: $preset verified")
    }

    private fun assertAmbientIsBelowSubtitleSafeBand() {
        val playerBounds = composeRule.onNodeWithTag(PlayerVisualTestTags.PLAYER_CONTROLS)
            .fetchSemanticsNode().boundsInRoot
        val ambientBounds = composeRule.onNodeWithTag(PlayerVisualTestTags.CHROME_AMBIENT)
            .fetchSemanticsNode().boundsInRoot
        val safeTop = playerBounds.top + playerBounds.height * PlayerVisualMaskConfig().bottomStart
        assertTrue("production ambient must not enter the subtitle-safe band", ambientBounds.top >= safeTop - 1f)
        assertTrue("visible controls must retain a nonempty bottom ambient", ambientBounds.height > 0f)
        assertEquals("ambient remains anchored to the player bottom", playerBounds.bottom, ambientBounds.bottom, 1f)
    }

    private fun awaitVisual(viewModel: PlayerViewModel, predicate: (PlayerVisualEffectsPreferences) -> Boolean) {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.mainClock.advanceTimeByFrame()
            viewModel.preferences.value?.playerVisualEffects?.let(predicate) == true
        }
        composeRule.mainClock.advanceTimeBy(1_000)
    }

    private fun assertOverlay(preset: PlayerVisualPreset, expectedFps: Int) {
        composeRule.onNodeWithTag(PlayerVisualTestTags.OVERLAY, useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(PlayerVisualSemantics.Preset, preset.name))
            .assert(SemanticsMatcher.expectValue(PlayerVisualSemantics.TargetFps, expectedFps))
    }

    private fun persistedVisual(): PlayerVisualEffectsPreferences = runBlocking {
        checkNotNull(preferencesStore).flow.first().playerVisualEffects
    }

    private fun capturePreview(name: String) {
        Log.i("PlayerVisualPathTest", "preview: $name scroll")
        composeRule.onNodeWithTag(PlayerVisualTestTags.PREVIEW).performScrollToWithClock(composeRule)
        Log.i("PlayerVisualPathTest", "preview: $name visible")
        captureVisualEvidence(composeRule, name)
    }

    private fun createViewModel(
        preferences: UserPreferencesRepository,
        memory: com.mediahub.core.database.repository.SubtitleMemoryStore = NoSubtitleMemory,
        discovery: com.mediahub.provider.api.MediaSubtitleDiscoveryProvider? = null,
        playOnStart: Boolean = false,
    ): PlayerViewModel {
        val fixtureTitle = InstrumentationRegistry.getInstrumentation().context
            .getString(com.mediahub.feature.player.test.R.string.visual_acceptance_media_title)
        val item = MediaItem(
            serverId = "srv-1",
            id = "movie-1",
            type = MediaType.MOVIE,
            title = fixtureTitle,
            container = "mp4",
        )
        val server = MediaServer(
            id = "srv-1",
            name = "Test",
            type = ServerType.EMBY,
            baseUrl = "http://127.0.0.1:8096",
            createdAtEpochMs = 1L,
        )
        return PlayerViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "serverId" to server.id,
                    "itemId" to NavArgCodec.encode(item.id),
                    "title" to item.title,
                ),
            ),
            serverStore = FakeServerStore(server),
            progressStore = FakeProgressStore,
            subtitleMemoryStore = memory,
            registry = FakeRegistry(item, discovery),
            media3EngineFactory = PlaybackEngineCreator { FakeEngine(fixtureTitle, playOnStart).also { lastEngine = it } },
            mpvEngineFactory = PlaybackEngineCreator { FakeEngine(fixtureTitle) },
            engineHistory = InMemoryEnginePreferenceHistory(),
            userPreferencesRepository = preferences,
            artworkPaletteLoader = ArtworkPaletteLoader { _, _ -> null },
            logger = NoOpLogger,
        ).also { viewModel ->
            viewModelStores += ViewModelStore().apply { put("player", viewModel) }
        }
    }

    private class FakeServerStore(private val server: MediaServer) : ServerStore {
        override fun observeServers(): Flow<List<MediaServer>> = flowOf(listOf(server))
        override suspend fun getServer(id: String): MediaServer? = server.takeIf { it.id == id }
    }

    private object FakeProgressStore : ProgressStore {
        override fun observeContinueWatching(limit: Int): Flow<List<PlaybackProgress>> = flowOf(emptyList())
        override suspend fun getResume(serverId: String, itemId: String): Long? = null
        override suspend fun save(progress: PlaybackProgress) = Unit
        override suspend fun get(serverId: String, itemId: String): PlaybackProgress? = null
        override suspend fun clearAll(): Int = 0
    }

    private class FakeRegistry(
        private val item: MediaItem,
        private val discovery: com.mediahub.provider.api.MediaSubtitleDiscoveryProvider? = null,
    ) : MediaProviderRegistry {
        override fun factoryFor(type: ServerType): com.mediahub.provider.api.MediaProviderFactory? = null
        override val supportedTypes: Set<ServerType> = setOf(ServerType.EMBY)
        override fun descriptors(): List<ProviderDescriptor> = emptyList()
        override fun create(server: MediaServer): ProviderHandle = ProviderHandle(
            provider = FakeProvider(server.id),
            detail = object : MediaDetailProvider {
                override suspend fun getItemDetail(itemId: String): MediaDetail =
                    MediaDetail(item = item)
            },
            playback = object : MediaPlaybackProvider {
                override suspend fun resolvePlayback(
                    item: MediaItem,
                    options: PlaybackOptions,
                ): PlaybackSource = PlaybackSource(url = "https://example.invalid/movie.mp4")
            },
            subtitleDiscovery = discovery,
        )
    }

    private class FakeProvider(override val serverId: String) : MediaProvider {
        override val type: ServerType = ServerType.EMBY
        override val displayName: String = "Test"
        override val descriptor: ProviderDescriptor = ProviderDescriptor(
            id = "test",
            serverType = ServerType.EMBY,
            displayName = "Test",
            category = ProviderCategory.MEDIA_SERVER,
            declaredCapabilities = setOf(ProviderCapability.AUTH, ProviderCapability.LIBRARY,
                ProviderCapability.DETAIL, ProviderCapability.PLAYBACK, ProviderCapability.SUBTITLE_DISCOVERY),
            authMethod = com.mediahub.provider.api.AuthMethod.USERNAME_PASSWORD,
            status = ProviderStatus.STABLE,
        )

        override suspend fun testConnection(): ConnectionStatus = ConnectionStatus(ok = true)
    }

    private class FakeEngine(fixtureTitle: String, private val playOnStart: Boolean = false) : PlaybackEnginePort {
        override val kind: EngineKind = EngineKind.MEDIA3
        override val uiState = MutableStateFlow(
            PlaybackUiState(mediaTitle = fixtureTitle, durationMs = 60_000L, positionMs = 12_000L),
        )
        override val progress: SharedFlow<PlaybackProgress> = MutableSharedFlow()
        override val events: Flow<PlaybackEvent> = MutableSharedFlow()
        override val subtitleCues: StateFlow<androidx.media3.common.text.CueGroup?> = MutableStateFlow(null)
        override val downloadSpeedBps: StateFlow<Long> = MutableStateFlow(0L)

        override fun attachSurface(surface: android.view.Surface?) = Unit
        var playCount = 0
        var toggleCount = 0
        val seeks = mutableListOf<Pair<Long, SeekMode>>()
        fun advanceBy(durationMs: Long) {
            if (uiState.value.isPlaying) uiState.value = uiState.value.copy(positionMs = uiState.value.positionMs + durationMs)
        }
        fun beginBuffering() { uiState.value = uiState.value.copy(isBuffering = true, isPlaying = false) }
        fun finishBuffering() { uiState.value = uiState.value.copy(isBuffering = false, isPlaying = uiState.value.playWhenReady) }
        var subtitleOff = false
        var audioSelection: TrackSelection? = null
        var subtitleSelection: TrackSelection? = null
        val loaded = mutableListOf<String>()
        override val subtitleCapabilities = com.mediahub.player.engine.SubtitleCapabilities(externalLoad = true, offsetAdjust = true)
        override suspend fun loadExternalSubtitle(subtitle: com.mediahub.player.engine.ExternalSubtitle): Boolean {
            loaded.add(subtitle.id); subtitleOff = false; return true
        }
        override var subtitleOffsetMs: Long = 0L
            private set
        override fun setSubtitleOffset(offsetMs: Long): Boolean {
            subtitleOffsetMs = offsetMs.coerceIn(-60_000L, 60_000L); return true
        }
        override fun play(session: PlaybackSession) {
            playCount++
            if (playOnStart) uiState.value = uiState.value.copy(isPlaying = true, playWhenReady = true)
        }
        override fun togglePlayPause() {
            toggleCount++
            val requested = !uiState.value.playWhenReady
            uiState.value = uiState.value.copy(playWhenReady = requested, isPlaying = requested && !uiState.value.isBuffering)
        }
        override fun seekTo(positionMs: Long, mode: SeekMode) {
            seeks += positionMs to mode
            uiState.value = uiState.value.copy(positionMs = positionMs)
        }
        override fun setSpeed(speed: Float) = Unit
        override fun selectAudioTrack(selection: TrackSelection?): TrackSelectionResult {
            audioSelection = selection
            return TrackSelectionResult.APPLIED
        }
        override fun selectSubtitleTrack(selection: TrackSelection?): TrackSelectionResult {
            subtitleSelection = selection
            subtitleOff = selection == null
            return TrackSelectionResult.APPLIED
        }
        override fun stop(): PlaybackProgress? = null
        override fun release() = Unit
    }

    private object NoOpLogger : Logger {
        override fun d(tag: LogTag, message: String) = Unit
        override fun i(tag: LogTag, message: String) = Unit
        override fun w(tag: LogTag, message: String, throwable: Throwable?) = Unit
        override fun e(tag: LogTag, message: String, throwable: Throwable?) = Unit
    }

    /** 视觉路径测试不触达字幕中心：空记忆实现。 */
    private val NoSubtitleMemory = object : com.mediahub.core.database.repository.SubtitleMemoryStore {
        override suspend fun recall(versionKey: String) = null
        override suspend fun remember(entry: com.mediahub.core.database.repository.SubtitleMemoryEntry) = Unit
        override suspend fun forget(versionKey: String) = Unit
    }
}
