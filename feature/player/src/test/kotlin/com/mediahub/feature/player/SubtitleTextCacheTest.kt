package com.mediahub.feature.player

import java.nio.charset.Charset
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleTextCacheTest {

    @Test
    fun `gbk subtitle is rewritten as utf8`() {
        val dir = Files.createTempDirectory("subtitle-cache").toFile()
        val cache = SubtitleTextCache(dir)
        val text = "中文字幕\n第二行"
        val file = cache.prepare(text.toByteArray(Charset.forName("GBK")), "srt")
        assertTrue(file != null)
        assertEquals(text, file!!.readText(Charsets.UTF_8))
        assertTrue(file.name.endsWith(".srt"))
    }

    @Test
    fun `utf8 subtitle does not create a copy`() {
        val dir = Files.createTempDirectory("subtitle-cache").toFile()
        val cache = SubtitleTextCache(dir)
        assertNull(cache.prepare("字幕".toByteArray(Charsets.UTF_8), "srt"))
    }

    @Test
    fun `same bytes reuse the same cache file`() {
        val dir = Files.createTempDirectory("subtitle-cache").toFile()
        val cache = SubtitleTextCache(dir)
        val bytes = "字幕".toByteArray(Charset.forName("GBK"))
        assertEquals(cache.prepare(bytes, "srt"), cache.prepare(bytes, "srt"))
    }

    @Test
    fun `big5 subtitle is rewritten with traditional text instead of gb18030 mojibake`() {
        val dir = Files.createTempDirectory("subtitle-cache").toFile()
        val cache = SubtitleTextCache(dir)
        val text = "繁體中文字幕測試，謝謝觀看。"
        val file = cache.prepare(text.toByteArray(Charset.forName("Big5")), "srt")
        assertTrue(file != null)
        assertEquals(text, file!!.readText(Charsets.UTF_8))
    }

    @Test
    fun `utf16 subtitle is rewritten as utf8`() {
        val dir = Files.createTempDirectory("subtitle-cache").toFile()
        val cache = SubtitleTextCache(dir)
        val text = "中文字幕\n第二行"
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        val file = cache.prepare(bytes, "srt")
        assertTrue(file != null)
        assertEquals(text, file!!.readText(Charsets.UTF_8))
    }

    @Test
    fun `undecodable subtitle is never cached as mojibake`() {
        val dir = Files.createTempDirectory("subtitle-cache").toFile()
        val cache = SubtitleTextCache(dir)
        // 无法严格解码的字节：写下去只会把猜测的乱码按字节指纹永久缓存。
        val bytes = byteArrayOf(0x81.toByte(), 0x40, 0xFE.toByte(), 0xFE.toByte(), 0xFF.toByte())
        assertNull(cache.prepare(bytes, "srt"))
    }
}
