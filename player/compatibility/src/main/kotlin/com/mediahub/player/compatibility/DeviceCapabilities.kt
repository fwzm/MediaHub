package com.mediahub.player.compatibility

import com.mediahub.model.HdrType

/** 某视频编码在设备上的解码能力。 */
data class VideoCodecCapability(
    val codec: VideoCodec,
    val maxWidth: Int = Int.MAX_VALUE,
    val maxHeight: Int = Int.MAX_VALUE,
    val supports10Bit: Boolean = true,
    val hardwareAccelerated: Boolean = true,
) {
    fun canDecode(width: Int?, height: Int?, is10Bit: Boolean): Boolean {
        if (width == null || height == null) return true // 未知尺寸，不阻断
        return width <= maxWidth && height <= maxHeight && (is10Bit.not() || supports10Bit)
    }
}

/** 设备播放能力快照（由 AndroidDeviceCapabilitiesProvider 采集，评估器只读使用）。 */
data class DeviceCapabilities(
    val videoCodecs: Set<VideoCodecCapability> = emptySet(),
    val audioCodecs: Set<AudioCodec> = emptySet(),
    val hdrSupported: Set<HdrType> = emptySet(),
    val maxDisplayWidth: Int = 3840,
    val maxDisplayHeight: Int = 2160,
    val sdkInt: Int = 0,
) {
    /**
     * 同一编码的多个解码器"上限包络"，**仅用于展示/诊断**（MediaCodecList 常为同一编码返回
     * 软解 + 硬解 + 不同档位）。注意 maxWidth / maxHeight / supports10Bit 是各自取最大值，
     * 它们来自**不同解码器时并不构成一个真实可解组合**（4K SDR + 1080p 10bit 并不等于
     * 4K 10bit）。任何"能不能解这个流"的判断必须走 [canDecode]。
     */
    fun videoCapability(codec: VideoCodec): VideoCodecCapability? {
        val matching = videoCodecs.filter { it.codec == codec }
        if (matching.isEmpty()) return null
        if (matching.size == 1) return matching.first()
        return VideoCodecCapability(
            codec = codec,
            maxWidth = matching.maxOf { it.maxWidth },
            maxHeight = matching.maxOf { it.maxHeight },
            supports10Bit = matching.any { it.supports10Bit },
            hardwareAccelerated = matching.any { it.hardwareAccelerated },
        )
    }

    /**
     * 该编码能否解出"这一个"分辨率 + 位深的组合。
     *
     * 必须逐个解码器判断，不能拿 [videoCapability] 的包络再判：包络把分辨率上限与
     * 10bit 能力各自取 max，会凭空拼出设备并不具备的组合（例如 3840x2160 SDR +
     * 1920x1080 10bit 会被误判为可解 3840x2160 10bit），而兼容性评估正是据此决定
     * 直连还是转码。
     */
    fun canDecode(codec: VideoCodec, width: Int?, height: Int?, is10Bit: Boolean): Boolean =
        videoCodecs.any { it.codec == codec && it.canDecode(width, height, is10Bit) }

    fun supportsHdr(hdr: HdrType): Boolean = hdr == HdrType.NONE || hdr in hdrSupported
}
