package com.kianquiz.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FontScaleTest {

    @Test fun defaultIsHundredPercent() {
        assertEquals(100, FontScale.DEFAULT)
        assertEquals(1f, FontScale.factor(FontScale.DEFAULT), 0f)
    }

    @Test fun clampKeepsValuesInBounds() {
        assertEquals(FontScale.MIN, FontScale.clamp(10))
        assertEquals(FontScale.MAX, FontScale.clamp(999))
        assertEquals(130, FontScale.clamp(130))
    }

    @Test fun factorFollowsPercent() {
        assertEquals(0.85f, FontScale.factor(85), 0.0001f)
        assertEquals(1.15f, FontScale.factor(115), 0.0001f)
        assertEquals(1.5f, FontScale.factor(150), 0.0001f)
    }

    @Test fun everyOptionIsClampedAndLabelled() {
        FontScale.OPTIONS.forEach { percent ->
            assertEquals(percent, FontScale.clamp(percent))
            assertTrue(FontScale.label(percent).isNotBlank())
        }
    }

    @Test fun labelsAreDistinct() {
        val labels = FontScale.OPTIONS.map { FontScale.label(it) }
        assertEquals(labels.size, labels.distinct().size)
    }
}
