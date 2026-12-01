package com.mediahub.core.database.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mediahub.model.DanmakuPreferences
import com.mediahub.model.PlaybackEngineMode
import com.mediahub.model.PlayerGestures
import com.mediahub.model.PlayerVisualEffectsPreferences
import com.mediahub.model.PlayerVisualPreset
import com.mediahub.model.ProfessionalInfoPreferences
import com.mediahub.model.SubtitleStyle
import com.mediahub.model.UserPreferences
import com.mediahub.model.VideoAspectMemory
import com.mediahub.model.VisualPerformanceMode
import com.mediahub.model.decodeBadgePackNames
import com.mediahub.model.decodeCustomBadgePacks
import com.mediahub.model.decodeHomeSectionStyles
import com.mediahub.model.decodeLibraryOrder
import com.mediahub.model.decodeManualMatches
import com.mediahub.model.encodeBadgePackNames
import com.mediahub.model.encodeCustomBadgePacks
import com.mediahub.model.encodeHomeSectionStyles
import com.mediahub.model.encodeLibraryOrder
import com.mediahub.model.encodeManualMatches
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPrefsDataStore by preferencesDataStore(name = "user_prefs")

/** 用户偏好持久化（DataStore）。 */
@Singleton
class UserPreferencesStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {

    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(context.userPrefsDataStore)

    override val flow: Flow<UserPreferences> = dataStore.data.map { prefs ->
        readPreferences(prefs)
    }

    override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
        dataStore.edit { prefs ->
            val current = readPreferences(prefs)
            val updated = transform(current)
            prefs[Keys.ENGINE_MODE] = updated.playbackEngineMode.name
            prefs[Keys.DEFAULT_SPEED] = updated.defaultPlaybackSpeed
            prefs[Keys.SUBTITLE_SIZE] = updated.subtitleSizeSp
            prefs[Keys.HW_DECODING] = updated.enableHardwareDecoding
            prefs[Keys.PREFER_DIRECT_PLAY] = updated.preferDirectPlay
            prefs[Keys.AUTO_NEXT] = updated.autoPlayNextEpisode
            prefs[Keys.PRECISE_RESUME] = updated.preciseResumeSeek
            updated.maxBitrateBps?.let { prefs[Keys.MAX_BITRATE] = it }
                ?: prefs.remove(Keys.MAX_BITRATE)
            prefs[Keys.SHOW_INFO] = updated.showPlayerInfoOverlay
            prefs[Keys.AUTO_LANDSCAPE] = updated.autoLandscape
            prefs[Keys.IMMERSIVE_BARS] = updated.immersiveBars
            writeSubtitleStyle(prefs, updated.subtitleStyle)
            writeGestures(prefs, updated.gestures)
            writePlayerVisualEffects(prefs, updated.playerVisualEffects)
            writeProfessionalInfo(prefs, updated.professionalInfo)
            prefs[Keys.HOME_SECTION_STYLES] = encodeHomeSectionStyles(updated.homeSectionStyles)
            prefs[Keys.LIBRARY_ORDER] = encodeLibraryOrder(updated.libraryOrder)
            prefs[Keys.SHOW_PLAY_BUTTON] = updated.showPlayerPlayButton
            prefs[Keys.BADGE_PACK_NAMES] = encodeBadgePackNames(updated.badgePackNames)
            prefs[Keys.MANUAL_MATCHES] = encodeManualMatches(updated.manualMatches)
            prefs[Keys.CUSTOM_BADGE_PACKS] = encodeCustomBadgePacks(updated.customBadgePacks)
            prefs[Keys.WATCH_STATS_ENABLED] = updated.watchStatsEnabled
            writeDanmaku(prefs, updated.danmaku)
            updated.preferredAudioLanguage?.takeIf { it.isNotBlank() }?.let { prefs[Keys.PREFERRED_AUDIO_LANGUAGE] = it }
                ?: prefs.remove(Keys.PREFERRED_AUDIO_LANGUAGE)
            updated.preferredSubtitleLanguage?.takeIf { it.isNotBlank() }?.let { prefs[Keys.PREFERRED_SUBTITLE_LANGUAGE] = it }
                ?: prefs.remove(Keys.PREFERRED_SUBTITLE_LANGUAGE)
            prefs[Keys.VIDEO_ASPECT_OVERRIDES] = VideoAspectMemory.encode(updated.videoAspectOverrides)
        }
    }

    /**
     * 只移除视觉效果键；DataStore edit 保证与其他并发偏好更新串行且不丢字段。
     */
    override suspend fun resetPlayerVisualEffects() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.VISUAL_ENABLED)
            prefs.remove(Keys.VISUAL_PRESET)
            prefs.remove(Keys.VISUAL_INTENSITY)
            prefs.remove(Keys.VISUAL_FOLLOW_ARTWORK)
            prefs.remove(Keys.VISUAL_AUDIO_REACTIVE)
            prefs.remove(Keys.VISUAL_PERFORMANCE_MODE)
        }
    }

    private fun readPreferences(prefs: Preferences): UserPreferences =
        UserPreferences(
            playbackEngineMode = prefs[Keys.ENGINE_MODE]?.let { mode ->
                runCatching { PlaybackEngineMode.valueOf(mode) }.getOrNull()
            } ?: PlaybackEngineMode.AUTO,
            defaultPlaybackSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1f,
            subtitleSizeSp = prefs[Keys.SUBTITLE_SIZE] ?: 18,
            enableHardwareDecoding = prefs[Keys.HW_DECODING] ?: true,
            preferDirectPlay = prefs[Keys.PREFER_DIRECT_PLAY] ?: true,
            autoPlayNextEpisode = prefs[Keys.AUTO_NEXT] ?: true,
            preciseResumeSeek = prefs[Keys.PRECISE_RESUME] ?: false,
            maxBitrateBps = prefs[Keys.MAX_BITRATE],
            showPlayerInfoOverlay = prefs[Keys.SHOW_INFO] ?: false,
            autoLandscape = prefs[Keys.AUTO_LANDSCAPE] ?: true,
            immersiveBars = prefs[Keys.IMMERSIVE_BARS] ?: true,
            subtitleStyle = readSubtitleStyle(prefs),
            gestures = readGestures(prefs),
            playerVisualEffects = readPlayerVisualEffects(prefs),
            professionalInfo = readProfessionalInfo(prefs),
            homeSectionStyles = decodeHomeSectionStyles(prefs[Keys.HOME_SECTION_STYLES]),
            libraryOrder = decodeLibraryOrder(prefs[Keys.LIBRARY_ORDER]),
            showPlayerPlayButton = prefs[Keys.SHOW_PLAY_BUTTON] ?: true,
            badgePackNames = decodeBadgePackNames(prefs[Keys.BADGE_PACK_NAMES]),
            manualMatches = decodeManualMatches(prefs[Keys.MANUAL_MATCHES]),
            customBadgePacks = decodeCustomBadgePacks(prefs[Keys.CUSTOM_BADGE_PACKS]),
            watchStatsEnabled = prefs[Keys.WATCH_STATS_ENABLED] ?: true,
            danmaku = readDanmaku(prefs),
            preferredAudioLanguage = prefs[Keys.PREFERRED_AUDIO_LANGUAGE],
            preferredSubtitleLanguage = prefs[Keys.PREFERRED_SUBTITLE_LANGUAGE],
            videoAspectOverrides = VideoAspectMemory.decode(prefs[Keys.VIDEO_ASPECT_OVERRIDES]),
        )

    private fun readSubtitleStyle(prefs: Preferences): SubtitleStyle =
        SubtitleStyle(
            textColor = prefs[Keys.SUB_TEXT_COLOR] ?: 0xFFFFFFFF.toInt(),
            backgroundColor = prefs[Keys.SUB_BG_COLOR] ?: 0x00000000,
            edgeType = prefs[Keys.SUB_EDGE_TYPE] ?: SubtitleStyle.EDGE_TYPE_OUTLINE,
            edgeColor = prefs[Keys.SUB_EDGE_COLOR] ?: 0xFF000000.toInt(),
            textScale = prefs[Keys.SUB_TEXT_SCALE] ?: 1f,
            bottomPaddingFraction = prefs[Keys.SUB_BOTTOM_PADDING] ?: 0.08f,
            applyEmbeddedStyles = prefs[Keys.SUB_APPLY_EMBEDDED] ?: true,
        )

    private fun writeSubtitleStyle(
        prefs: MutablePreferences,
        style: SubtitleStyle,
    ) {
        prefs[Keys.SUB_TEXT_COLOR] = style.textColor
        prefs[Keys.SUB_BG_COLOR] = style.backgroundColor
        prefs[Keys.SUB_EDGE_TYPE] = style.edgeType
        prefs[Keys.SUB_EDGE_COLOR] = style.edgeColor
        prefs[Keys.SUB_TEXT_SCALE] = style.textScale
        prefs[Keys.SUB_BOTTOM_PADDING] = style.bottomPaddingFraction
        prefs[Keys.SUB_APPLY_EMBEDDED] = style.applyEmbeddedStyles
    }

    private fun readGestures(prefs: Preferences): PlayerGestures =
        PlayerGestures(
            scrubEnabled = prefs[Keys.GESTURE_SCRUB] ?: true,
            doubleTapSeekBackwardEnabled = prefs[Keys.GESTURE_DT_BACKWARD] ?: false,
            doubleTapSeekBackwardSeconds = (prefs[Keys.GESTURE_DT_BACKWARD_SECONDS] ?: 10).coerceIn(5, 60),
            doubleTapSeekForwardEnabled = prefs[Keys.GESTURE_DT_FORWARD] ?: false,
            doubleTapSeekForwardSeconds = (prefs[Keys.GESTURE_DT_FORWARD_SECONDS] ?: 10).coerceIn(5, 60),
            longPressSpeedEnabled = prefs[Keys.GESTURE_LONG_PRESS_SPEED] ?: true,
            longPressSpeedMin = (prefs[Keys.GESTURE_SPEED_MIN] ?: 0.5f).coerceIn(0.1f, 0.5f),
            longPressSpeedMax = (prefs[Keys.GESTURE_SPEED_MAX] ?: 5.0f).coerceIn(2f, 8f),
            longPressDirectionalEnabled = prefs[Keys.GESTURE_LONG_PRESS_DIR] ?: true,
            longPressDefaultSpeed = (prefs[Keys.GESTURE_LONG_PRESS_DEFAULT_SPEED] ?: 2.0f).coerceIn(1f, 4f),
            doubleTapSidesToggleOverlay = prefs[Keys.GESTURE_DT_SIDES_OVERLAY] ?: false,
        )

    private fun writeGestures(
        prefs: MutablePreferences,
        gestures: PlayerGestures,
    ) {
        prefs[Keys.GESTURE_SCRUB] = gestures.scrubEnabled
        prefs[Keys.GESTURE_DT_BACKWARD] = gestures.doubleTapSeekBackwardEnabled
        prefs[Keys.GESTURE_DT_BACKWARD_SECONDS] = gestures.doubleTapSeekBackwardSeconds.coerceIn(5, 60)
        prefs[Keys.GESTURE_DT_FORWARD] = gestures.doubleTapSeekForwardEnabled
        prefs[Keys.GESTURE_DT_FORWARD_SECONDS] = gestures.doubleTapSeekForwardSeconds.coerceIn(5, 60)
        prefs[Keys.GESTURE_LONG_PRESS_SPEED] = gestures.longPressSpeedEnabled
        prefs[Keys.GESTURE_SPEED_MIN] = gestures.longPressSpeedMin.coerceIn(0.1f, 0.5f)
        prefs[Keys.GESTURE_SPEED_MAX] = gestures.longPressSpeedMax.coerceIn(2f, 8f)
        prefs[Keys.GESTURE_LONG_PRESS_DIR] = gestures.longPressDirectionalEnabled
        prefs[Keys.GESTURE_LONG_PRESS_DEFAULT_SPEED] = gestures.longPressDefaultSpeed.coerceIn(1f, 4f)
        prefs[Keys.GESTURE_DT_SIDES_OVERLAY] = gestures.doubleTapSidesToggleOverlay
    }

    private fun readPlayerVisualEffects(prefs: Preferences): PlayerVisualEffectsPreferences =
        PlayerVisualEffectsPreferences(
            enabled = prefs[Keys.VISUAL_ENABLED] ?: true,
            preset = prefs[Keys.VISUAL_PRESET]
                ?.let { stored -> enumValueOrNull<PlayerVisualPreset>(stored) }
                ?: PlayerVisualPreset.AURORA,
            intensity = prefs[Keys.VISUAL_INTENSITY]
                ?: PlayerVisualEffectsPreferences.DEFAULT_INTENSITY,
            followArtworkColors = prefs[Keys.VISUAL_FOLLOW_ARTWORK] ?: true,
            audioReactive = prefs[Keys.VISUAL_AUDIO_REACTIVE] ?: true,
            performanceMode = prefs[Keys.VISUAL_PERFORMANCE_MODE]
                ?.let { stored -> enumValueOrNull<VisualPerformanceMode>(stored) }
                ?: VisualPerformanceMode.AUTO,
        ).normalized()

    private fun writePlayerVisualEffects(
        prefs: MutablePreferences,
        visualEffects: PlayerVisualEffectsPreferences,
    ) {
        val normalized = visualEffects.normalized()
        prefs[Keys.VISUAL_ENABLED] = normalized.enabled
        prefs[Keys.VISUAL_PRESET] = normalized.preset.name
        prefs[Keys.VISUAL_INTENSITY] = normalized.intensity
        prefs[Keys.VISUAL_FOLLOW_ARTWORK] = normalized.followArtworkColors
        prefs[Keys.VISUAL_AUDIO_REACTIVE] = normalized.audioReactive
        prefs[Keys.VISUAL_PERFORMANCE_MODE] = normalized.performanceMode.name
    }

    private fun readProfessionalInfo(prefs: Preferences): ProfessionalInfoPreferences =
        ProfessionalInfoPreferences(
            expertMode = prefs[Keys.PROFESSIONAL_INFO_EXPERT_MODE]
                ?: ProfessionalInfoPreferences.Default.expertMode,
        )

    private fun writeProfessionalInfo(
        prefs: MutablePreferences,
        professionalInfo: ProfessionalInfoPreferences,
    ) {
        prefs[Keys.PROFESSIONAL_INFO_EXPERT_MODE] = professionalInfo.expertMode
    }

    private fun readDanmaku(prefs: Preferences): DanmakuPreferences =
        DanmakuPreferences(
            enabled = prefs[Keys.DANMAKU_ENABLED] ?: true,
            opacity = (prefs[Keys.DANMAKU_OPACITY] ?: DanmakuPreferences().opacity)
                .coerceIn(DanmakuPreferences.MIN_OPACITY, 1f),
            strokeWidthDp = (prefs[Keys.DANMAKU_STROKE_WIDTH] ?: DanmakuPreferences().strokeWidthDp)
                .coerceIn(0f, DanmakuPreferences.MAX_STROKE_WIDTH_DP),
            onlineEnabled = prefs[Keys.DANMAKU_ONLINE_ENABLED] ?: false,
        )

    private fun writeDanmaku(
        prefs: MutablePreferences,
        danmaku: DanmakuPreferences,
    ) {
        prefs[Keys.DANMAKU_ENABLED] = danmaku.enabled
        prefs[Keys.DANMAKU_OPACITY] = danmaku.opacity.coerceIn(DanmakuPreferences.MIN_OPACITY, 1f)
        prefs[Keys.DANMAKU_STROKE_WIDTH] =
            danmaku.strokeWidthDp.coerceIn(0f, DanmakuPreferences.MAX_STROKE_WIDTH_DP)
        prefs[Keys.DANMAKU_ONLINE_ENABLED] = danmaku.onlineEnabled
    }

    private inline fun <reified T : Enum<T>> enumValueOrNull(stored: String): T? =
        enumValues<T>().firstOrNull { value -> value.name == stored }

    internal object Keys {
        val ENGINE_MODE = stringPreferencesKey("playback_engine_mode")
        val DEFAULT_SPEED = floatPreferencesKey("default_playback_speed")
        val SUBTITLE_SIZE = intPreferencesKey("subtitle_size_sp")
        val HW_DECODING = booleanPreferencesKey("enable_hardware_decoding")
        val PREFER_DIRECT_PLAY = booleanPreferencesKey("prefer_direct_play")
        val AUTO_NEXT = booleanPreferencesKey("auto_play_next_episode")
        val PRECISE_RESUME = booleanPreferencesKey("precise_resume_seek")
        val MAX_BITRATE = longPreferencesKey("max_bitrate_bps")
        val SHOW_INFO = booleanPreferencesKey("show_player_info_overlay")
        val AUTO_LANDSCAPE = booleanPreferencesKey("auto_landscape")
        val IMMERSIVE_BARS = booleanPreferencesKey("immersive_bars")
        val SUB_TEXT_COLOR = intPreferencesKey("subtitle_text_color")
        val SUB_BG_COLOR = intPreferencesKey("subtitle_background_color")
        val SUB_EDGE_TYPE = intPreferencesKey("subtitle_edge_type")
        val SUB_EDGE_COLOR = intPreferencesKey("subtitle_edge_color")
        val SUB_TEXT_SCALE = floatPreferencesKey("subtitle_text_scale")
        val SUB_BOTTOM_PADDING = floatPreferencesKey("subtitle_bottom_padding_fraction")
        val SUB_APPLY_EMBEDDED = booleanPreferencesKey("subtitle_apply_embedded_styles")
        val GESTURE_SCRUB = booleanPreferencesKey("gesture_scrub_enabled")
        val GESTURE_DT_BACKWARD = booleanPreferencesKey("gesture_double_tap_seek_backward")
        val GESTURE_DT_BACKWARD_SECONDS = intPreferencesKey("gesture_double_tap_backward_seconds")
        val GESTURE_DT_FORWARD = booleanPreferencesKey("gesture_double_tap_seek_forward")
        val GESTURE_DT_FORWARD_SECONDS = intPreferencesKey("gesture_double_tap_forward_seconds")
        val GESTURE_LONG_PRESS_SPEED = booleanPreferencesKey("gesture_long_press_speed")
        val GESTURE_SPEED_MIN = floatPreferencesKey("gesture_long_press_speed_min")
        val GESTURE_SPEED_MAX = floatPreferencesKey("gesture_long_press_speed_max")
        val GESTURE_LONG_PRESS_DIR = booleanPreferencesKey("gesture_long_press_directional")
        val GESTURE_LONG_PRESS_DEFAULT_SPEED = floatPreferencesKey("gesture_long_press_default_speed")
        val GESTURE_DT_SIDES_OVERLAY = booleanPreferencesKey("gesture_double_tap_sides_overlay")
        val VISUAL_ENABLED = booleanPreferencesKey("player_visual_effects_enabled")
        val VISUAL_PRESET = stringPreferencesKey("player_visual_effects_preset")
        val VISUAL_INTENSITY = floatPreferencesKey("player_visual_effects_intensity")
        val VISUAL_FOLLOW_ARTWORK = booleanPreferencesKey("player_visual_effects_follow_artwork_colors")
        val VISUAL_AUDIO_REACTIVE = booleanPreferencesKey("player_visual_effects_audio_reactive")
        val VISUAL_PERFORMANCE_MODE = stringPreferencesKey("player_visual_effects_performance_mode")
        val PROFESSIONAL_INFO_EXPERT_MODE = booleanPreferencesKey("player_professional_info_expert_mode")
        val HOME_SECTION_STYLES = stringPreferencesKey("home_section_styles")
        val LIBRARY_ORDER = stringPreferencesKey("library_display_order")
        val SHOW_PLAY_BUTTON = booleanPreferencesKey("player_show_play_button")
        val BADGE_PACK_NAMES = stringPreferencesKey("badge_pack_names")
        val MANUAL_MATCHES = stringPreferencesKey("manual_matches")
        val CUSTOM_BADGE_PACKS = stringPreferencesKey("custom_badge_packs")
        val WATCH_STATS_ENABLED = booleanPreferencesKey("watch_stats_enabled")
        val DANMAKU_ENABLED = booleanPreferencesKey("danmaku_enabled")
        val DANMAKU_OPACITY = floatPreferencesKey("danmaku_opacity")
        val DANMAKU_STROKE_WIDTH = floatPreferencesKey("danmaku_stroke_width_dp")
        val DANMAKU_ONLINE_ENABLED = booleanPreferencesKey("danmaku_online_enabled")
        val PREFERRED_AUDIO_LANGUAGE = stringPreferencesKey("preferred_audio_language")
        val PREFERRED_SUBTITLE_LANGUAGE = stringPreferencesKey("preferred_subtitle_language")
        val VIDEO_ASPECT_OVERRIDES = stringPreferencesKey("video_aspect_overrides")
    }
}
