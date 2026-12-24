package com.kianquiz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DigitsTest {
    @Test fun convertsToPersianDigits() {
        assertEquals("۱۲۳", Digits.toFa(123))
        assertEquals("۳۳.۳", Digits.toFa("33.3"))
    }

    @Test fun normalizesPersianAndArabicDigits() {
        assertEquals("123", Digits.normalize("۱۲۳"))
        assertEquals("123", Digits.normalize("١٢٣"))
        assertEquals("1a2", Digits.normalize("۱a٢"))
    }

    @Test fun parsesIntegerLookingStrings() {
        assertEquals(12, Digits.parseIntLoose("۱۲"))
        assertEquals(12, Digits.parseIntLoose(" 12 "))
        assertEquals(-3, Digits.parseIntLoose("-3"))
        assertNull(Digits.parseIntLoose("1.5"))
        assertNull(Digits.parseIntLoose("true"))
        assertNull(Digits.parseIntLoose(""))
        assertNull(Digits.parseIntLoose(null))
    }

    @Test fun stripsInvisibleCharacters() {
        val input = "a\u200Fb\u200Ec\u202Bd\uFE0Fe\r\nf"
        assertEquals("abcde\nf", Digits.stripInvisible(input))
    }

    @Test fun formatsClock() {
        assertEquals("۰۰:۰۰", Digits.formatClock(0))
        assertEquals("۰۱:۰۵", Digits.formatClock(65_000))
        assertEquals("۰۱:۰۰:۰۰", Digits.formatClock(3_600_000))
    }
}
