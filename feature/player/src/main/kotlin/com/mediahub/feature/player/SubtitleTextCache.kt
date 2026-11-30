package com.mediahub.feature.player

import com.mediahub.model.SubtitleCharset
import com.mediahub.model.SubtitleCharsetDetector
import java.io.File
import java.security.MessageDigest

/**
 * 将非 UTF-8 字幕落盘为 UTF-8 缓存；纯 JVM 可测。
 *
 * 只处理"探测得出明确编码"的内容：
 * - 已是 UTF-8 → 返回 null，调用方继续用原 uri；
 * - 探测为 [SubtitleCharset.UNKNOWN] → **不落盘**。缓存按原始字节指纹命名，一旦把
 *   猜出来的乱码写进去就会永久命中同一份错误文本；未知编码必须留给调用方降级重试。
 * 文件按原始字节的 SHA-256 命名，同一字幕重复选择不会重复写盘。
 */
class SubtitleTextCache(private val cacheDir: File) {

    @Synchronized
    fun prepare(bytes: ByteArray, extension: String): File? {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
        val charset = SubtitleCharsetDetector.detect(bytes)
        if (charset == SubtitleCharset.UNKNOWN) return null
        val normalized = SubtitleCharsetDetector.decode(bytes).toByteArray(Charsets.UTF_8)
        if (normalized.contentEquals(bytes)) return null
        val directory = File(cacheDir, "subtitles")
        if (!directory.isDirectory && !directory.mkdirs()) return null
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        val safeExtension = extension.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "txt" }
        val target = File(directory, "$digest.$safeExtension")
        if (target.isFile && target.length() == normalized.size.toLong()) return target
        return try {
            val temporary = File.createTempFile("subtitle-", ".tmp", directory)
            temporary.writeBytes(normalized)
            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
                temporary.delete()
            }
            prune(directory)
            target
        } catch (_: Exception) {
            null
        }
    }

    private fun prune(directory: File) {
        directory.listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.drop(MAX_FILES)
            ?.forEach { it.delete() }
    }

    companion object {
        /** 4 MiB 上限：外挂字幕文本足够，避免误读大文件。 */
        const val MAX_BYTES: Int = 4 * 1024 * 1024
        private const val MAX_FILES = 32
    }
}
