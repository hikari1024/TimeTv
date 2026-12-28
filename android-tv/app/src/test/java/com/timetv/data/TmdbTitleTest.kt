package com.timetv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbTitleTest {
    @Test
    fun seasonSuffixFallsBackToBaseTitle() {
        val variants = TmdbTitle.searchVariants("大主宰第二季")
        assertEquals("大主宰第二季", variants.first())
        assertTrue("大主宰" in variants)
        assertEquals("tv", TmdbTitle.preferredType("大主宰第二季"))
    }

    @Test
    fun editionSuffixFallsBackToBaseTitle() {
        val variants = TmdbTitle.searchVariants("哈利·波特与魔法石剧版")
        assertTrue("哈利·波特与魔法石" in variants)
        assertEquals("tv", TmdbTitle.preferredType("哈利·波特与魔法石剧版"))
    }

    @Test
    fun trailingNumberFallsBackButIsNotForcedAsTv() {
        val variants = TmdbTitle.searchVariants("大主宰2")
        assertTrue("大主宰" in variants)
        assertNull(TmdbTitle.preferredType("大主宰2"))
        assertNull(TmdbTitle.preferredType("流浪地球2"))
    }

    @Test
    fun stripsStatusAndYearWithoutLosingOriginal() {
        val variants = TmdbTitle.searchVariants("某部剧 第二季 更新至8集（2026）")
        assertEquals("某部剧 第二季 更新至8集（2026）", variants.first())
        assertTrue("某部剧 第二季" in variants)
        assertTrue("某部剧" in variants)
    }

    @Test
    fun normalizesPunctuationForTitleComparison() {
        assertEquals(
            TmdbTitle.normalize("大主宰·第二季"),
            TmdbTitle.normalize("大主宰 第二季")
        )
    }
}
