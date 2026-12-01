package com.mediahub.model

/**
 * 播放内核选择（U3-A）：AUTO = 兼容性评估 + 失败指纹自动选 Media3/mpv。
 */
enum class PlaybackEngineMode { AUTO, MEDIA3, MPV }

/**
 * 续播定位策略（条目 124）。
 *
 * - [KEYFRAME]：默认。从目标位置附近的关键帧恢复，起播更快，但位置可能早于记录值。
 * - [EXACT]：按精确时间定位。EXO 使用 `SeekParameters.EXACT`，mpv 使用 `hr-seek=yes`；
 *   代价是首帧更慢（需要解码到精确位置）。
 */
enum class ResumeSeekMode { KEYFRAME, EXACT }

/**
 * 用户播放偏好（持久化于 DataStore，见 core:database）。
 * 播放兼容性评估器（player:compatibility）与播放器 UI 都消费该模型。
 */
data class UserPreferences(
    val playbackEngineMode: PlaybackEngineMode = PlaybackEngineMode.AUTO,
    val defaultPlaybackSpeed: Float = 1f,
    val subtitleSizeSp: Int = 18,
    val enableHardwareDecoding: Boolean = true,
    val preferDirectPlay: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    /** 精确续播（条目 124）：默认从邻近关键帧快速起播，开启后按精确时间定位。 */
    val preciseResumeSeek: Boolean = false,
    val maxBitrateBps: Long? = null,
    val showPlayerInfoOverlay: Boolean = false,
    /** 播放视频时自动横屏（进入播放器锁定 SENSOR_LANDSCAPE，退出恢复原方向）。 */
    val autoLandscape: Boolean = true,
    /** 播放时隐藏状态栏/导航栏（沉浸式；边缘滑动可临时唤出）。 */
    val immersiveBars: Boolean = true,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    /** 播放器手势（U3-B，独立于 defaultPlaybackSpeed，不复用）。 */
    val gestures: PlayerGestures = PlayerGestures(),
    /** 播放器视觉效果：全局默认、预置、强度、媒体配色、音频响应与性能策略。 */
    val playerVisualEffects: PlayerVisualEffectsPreferences = PlayerVisualEffectsPreferences.Default,
    /** 播放专业信息面板（默认专业）：expertMode 只控制面板信息密度，不影响播放本身。 */
    val professionalInfo: ProfessionalInfoPreferences = ProfessionalInfoPreferences.Default,
    /** 首页各组件独立展示样式（key = [HomeSectionIds]）；未配置的组件用默认样式。 */
    val homeSectionStyles: Map<String, HomeSectionStyle> = emptyMap(),
    /** 资源标签文件夹展示顺序（条目 4），保存稳定 id 序列。 */
    val libraryOrder: List<String> = emptyList(),
    /** 播放器控制栏是否显示播放/暂停按钮（条目 56）。 */
    val showPlayerPlayButton: Boolean = true,
    /** 徽章包重命名映射：内置包 id → 用户自定义名称（条目 118）。 */
    val badgePackNames: Map<String, String> = emptyMap(),
    /** 手动匹配结果（收尾项 1）：key = [manualMatchKey]，跨重启生效。 */
    val manualMatches: Map<String, ManualMatchRecord> = emptyMap(),
    /** 用户自建徽章包（收尾项 3）：可新增/删除，内置包不在此列。 */
    val customBadgePacks: List<BadgePack> = emptyList(),
    /**
     * 观影统计开关（条目 122）：关闭后不再产生新记录，并隐藏统计入口；
     * **已有记录原样保留**，重新打开即可继续查看。
     */
    val watchStatsEnabled: Boolean = true,
    /** 弹幕显示、样式与在线源开关。 */
    val danmaku: DanmakuPreferences = DanmakuPreferences(),
    /**
     * 首选音频语言（BCP-47 语言子标签，如 `zh` / `en`；null = 未指定）。
     *
     * 未指定时保持既有策略：按系统 LocaleList 顺序匹配音频轨。
     */
    val preferredAudioLanguage: String? = null,
    /**
     * 首选字幕语言（BCP-47 语言子标签；null = 未指定，不自动开启字幕）。
     *
     * 只有匹配到该语言的字幕轨时才会默认选中；匹配不到不自动开启，
     * 仍沿用容器 default/forced 标记的既有行为。
     */
    val preferredSubtitleLanguage: String? = null,
    /** 画面比例记忆（条目 9）：key = serverId/itemId，下次播放同一内容时恢复。 */
    val videoAspectOverrides: Map<String, VideoAspectMode> = emptyMap(),
)

/**
 * 弹幕偏好。
 *
 * - [enabled] 只控制渲染层显隐，不删除已加载弹幕（数量徽标仍可读）。
 * - [onlineEnabled] 默认关闭；开启前需配置 DanDanPlay AppId/AppSecret。
 * - [opacity] / [strokeWidthDp] 由数据层与 UI 双重夹取，避免历史脏值导致不可读。
 */
data class DanmakuPreferences(
    val enabled: Boolean = true,
    val opacity: Float = 0.85f,
    val strokeWidthDp: Float = 1.5f,
    val onlineEnabled: Boolean = false,
) {
    companion object {
        const val MIN_OPACITY: Float = 0.1f
        const val MAX_STROKE_WIDTH_DP: Float = 6f
    }
}

/**
 * 播放器手势偏好（U3-B，9 项）。
 *
 * - 水平滑动快进快退（scrub）：松手才 commit seek；
 *   灵敏度 = clamp(总时长 × 10%, 60s, 10min)，目标位置 clamp 0..duration。
 * - 双击矩阵：左/右半屏各自可启用快退/快进（默认关，5-60s 默认 10s）；
 *   未启用 seek 的一侧双击 = 播放/暂停。
 * - 双击左侧后按住不放 = 连续快退（每秒约 3 次 PREVIEW seek，松手 COMMIT），
 *   随双击快退开关启用。
 * - 长按临时倍速：方向/幅度锚点在按下瞬间锁定，水平拖动沿阶梯调倍率，
 *   松开恢复长按前的永久倍速（而非 1.0×）；下限 0.5×/0.1×，上限固定 5.0×。
 */
data class PlayerGestures(
    /** 水平滑动快进快退。 */
    val scrubEnabled: Boolean = true,
    /** 双击左半屏快退（默认关）。 */
    val doubleTapSeekBackwardEnabled: Boolean = false,
    /** 双击快退秒数（5-60，默认 10）。 */
    val doubleTapSeekBackwardSeconds: Int = 10,
    /** 双击右半屏快进（默认关）。 */
    val doubleTapSeekForwardEnabled: Boolean = false,
    /** 双击快进秒数（5-60，默认 10）。 */
    val doubleTapSeekForwardSeconds: Int = 10,
    /** 长按临时倍速。 */
    val longPressSpeedEnabled: Boolean = true,
    /** 长按倍速下限（0.5× 或 0.1×）。 */
    val longPressSpeedMin: Float = 0.5f,
    /** 长按倍速上限（规格固定 5.0×；保留字段便于校准）。 */
    val longPressSpeedMax: Float = 5.0f,
    /** 长按左侧快退/右侧快进方向模式（Phase 1B-2.4 U3-B revision）。关闭后两侧均正向倍速。 */
    val longPressDirectionalEnabled: Boolean = true,
    /** 长按默认倍率（1.0-4.0，默认 2.0×；启动时锁定此档开始）。 */
    val longPressDefaultSpeed: Float = 2.0f,
    /**
     * 双击屏幕左右边缘显隐控制栏（默认关）。
     * 开启后仅最外侧各 10% 让位给显隐，中间 10%-90% 仍保持原有双击 seek 分区。
     */
    val doubleTapSidesToggleOverlay: Boolean = false,
)

/**
 * 字幕样式（Phase 1B-2.4；默认白字 + 全透明背景 + 黑描边，见 ADR-032）。
 * 颜色为 ARGB Int；edgeType 取 SubtitleStyle.EDGE_*。
 */
data class SubtitleStyle(
    val textColor: Int = 0xFFFFFFFF.toInt(),
    /** 默认全透明（修复"电视 CC 黑底"观感）。 */
    val backgroundColor: Int = 0x00000000,
    val edgeType: Int = EDGE_TYPE_OUTLINE,
    val edgeColor: Int = 0xFF000000.toInt(),
    /** 视高比例的字号缩放（相对默认 18sp 档位）。 */
    val textScale: Float = 1f,
    /** 字幕底部距视频底边的比例（0.0~0.4）。 */
    val bottomPaddingFraction: Float = 0.08f,
    /** 尊重内嵌 ASS/PGS 样式（关闭则强制用户样式）。 */
    val applyEmbeddedStyles: Boolean = true,
) {
    companion object {
        const val EDGE_TYPE_NONE = 0
        const val EDGE_TYPE_OUTLINE = 1
        const val EDGE_TYPE_DROP_SHADOW = 2

        /**
         * mpv 的 `sub-font-size` 以 720p 画布为基准（18sp 档位对应 38）。
         * Media3 用「视高比例」设置字号，二者必须由同一基准换算，跨内核字幕才一致（条目 137）。
         */
        const val BASE_FONT_SIZE_AT_720P = 38f
        const val BASE_FONT_FRACTION_OF_VIDEO_HEIGHT = BASE_FONT_SIZE_AT_720P / 720f
    }
}
