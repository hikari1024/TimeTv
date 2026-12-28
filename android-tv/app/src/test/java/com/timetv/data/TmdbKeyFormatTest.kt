package com.timetv.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbKeyFormatTest {
    @Test
    fun acceptsV3HexKeyAndV4ReadAccessToken() {
        assertTrue(TmdbKeyFormat.isValid("0123456789abcdef0123456789abcdef"))
        assertTrue(TmdbKeyFormat.isValid("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0In0.signature"))
        assertFalse(TmdbKeyFormat.isValid("too-short"))
        assertFalse(TmdbKeyFormat.isValid("eyJ-not-a-jwt"))
    }
}
