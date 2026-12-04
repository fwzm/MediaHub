package com.mediahub.metadata.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TitleNormalizerTest {

    @Test
    fun `strips release tags and dotted separators`() {
        assertEquals(
            "the matrix",
            TitleNormalizer.normalize("The.Matrix.1999.1080p.BluRay.x264-GROUP"),
        )
    }

    @Test
    fun `strips chinese season episode markers and bracket tags`() {
        assertEquals(
            "绝命毒师",
            TitleNormalizer.normalize("【绝命毒师】第一季 S01E01 1080p"),
        )
    }

    @Test
    fun `folds full width characters`() {
        assertEquals("friends", TitleNormalizer.normalize("ＦＲＩＥＮＤＳ"))
    }

    @Test
    fun `normalizes punctuation between latin words`() {
        assertEquals(
            "spider man no way home",
            TitleNormalizer.normalize("Spider-Man: No Way Home (2021)"),
        )
    }

    @Test
    fun `normalizes chinese punctuation around year`() {
        assertEquals("让子弹飞", TitleNormalizer.normalize("让子弹飞（2010）"))
    }

    @Test
    fun `parses season episode year and extension`() {
        val parsed = TitleNormalizer.parse("Show.Name.S02E05.2020.1080p.mkv")
        assertEquals("show name", parsed.title)
        assertEquals(2020, parsed.year)
        assertEquals(2, parsed.season)
        assertEquals(5, parsed.episode)
    }

    @Test
    fun `parses chinese season marker`() {
        val parsed = TitleNormalizer.parse("老友记 第 3 季")
        assertEquals("老友记", parsed.title)
        assertNull(parsed.year)
        assertEquals(3, parsed.season)
        assertNull(parsed.episode)
    }

    @Test
    fun `blank input yields empty parse`() {
        val parsed = TitleNormalizer.parse("   ")
        assertEquals("", parsed.title)
        assertNull(parsed.year)
        assertNull(parsed.season)
        assertNull(parsed.episode)
    }

    @Test
    fun `year-only titles are preserved and not treated as release year`() {
        assertEquals("1917", TitleNormalizer.normalize("1917"))
        assertEquals("2012", TitleNormalizer.normalize("2012"))

        val first = TitleNormalizer.parse("1917")
        assertEquals("1917", first.title)
        assertNull(first.year)

        val second = TitleNormalizer.parse("2012")
        assertEquals("2012", second.title)
        assertNull(second.year)
    }

    @Test
    fun `future looking year inside a title is kept`() {
        assertEquals("blade runner 2049", TitleNormalizer.normalize("Blade Runner 2049"))

        val parsed = TitleNormalizer.parse("Blade Runner 2049")
        assertEquals("blade runner 2049", parsed.title)
        assertNull(parsed.year)

        val withReleaseYear = TitleNormalizer.parse("Blade Runner 2049 2017")
        assertEquals("blade runner 2049", withReleaseYear.title)
        assertEquals(2017, withReleaseYear.year)
    }

    @Test
    fun `hyphenated title words survive release group stripping`() {
        assertEquals("spider man", TitleNormalizer.normalize("Spider-Man"))
        assertEquals("x men", TitleNormalizer.normalize("X-Men"))
        assertEquals(
            "spider man",
            TitleNormalizer.normalize("Spider-Man.2002.1080p.BluRay.x264-SPARKS"),
        )
    }

    @Test
    fun `parses chinese numeral season markers`() {
        assertEquals(3, TitleNormalizer.parse("老友记 第三季").season)
        assertEquals(12, TitleNormalizer.parse("老友记 第十二季").season)
        assertEquals(20, TitleNormalizer.parse("老友记 第二十季").season)
    }
}
