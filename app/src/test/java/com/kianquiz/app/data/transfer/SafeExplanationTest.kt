package com.kianquiz.app.data.transfer

import com.kianquiz.app.domain.SafeExplanation
import com.kianquiz.app.domain.TextBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeExplanationTest {

    @Test fun plainTextKeepsParagraphs() {
        val blocks = SafeExplanation.parseBlocks("خط اول\nخط دوم\n\nخط سوم")
        assertEquals(3, blocks.size)
        assertTrue(blocks.all { it is TextBlock.Paragraph })
    }

    @Test fun boldAndItalicBecomeRuns() {
        val blocks = SafeExplanation.parseBlocks("<b>پررنگ</b> و <i>مورب</i> ساده")
        val runs = (blocks[0] as TextBlock.Paragraph).runs
        assertTrue(runs.any { it.text.contains("پررنگ") && it.bold })
        assertTrue(runs.any { it.text.contains("مورب") && it.italic })
    }

    @Test fun scriptsStylesAndInteractiveMarkupAreRemoved() {
        val raw = "متن <script>alert('x')</script> <style>body{}</style> <a href=\"http://x\">لینک</a> <iframe src=\"http://y\"></iframe><img src=x>"
        val blocks = SafeExplanation.parseBlocks(raw)
        val text = blocks.joinToString(" ") { b ->
            when (b) {
                is TextBlock.Paragraph -> b.runs.joinToString("") { it.text }
                is TextBlock.ListItem -> b.runs.joinToString("") { it.text }
            }
        }
        assertFalse(text.contains("alert"))
        assertFalse(text.contains("body{}"))
        assertFalse(text.contains("<"))
        assertTrue(text.contains("لینک"))
    }

    @Test fun listItemsAreRecognized() {
        val blocks = SafeExplanation.parseBlocks("1. اول\n2. دوم\n• سوم")
        assertEquals(3, blocks.count { it is TextBlock.ListItem })
        assertTrue((blocks.first { it is TextBlock.ListItem } as TextBlock.ListItem).ordered)
    }

    @Test fun plainTextProjectionDropsMarkup() {
        assertEquals("پاسخ درست ب است", SafeExplanation.plainText("<b>پاسخ</b> درست <i>ب</i> است"))
        assertEquals("", SafeExplanation.plainText("<script>x</script>"))
        assertTrue(SafeExplanation.isBlank("   "))
        assertFalse(SafeExplanation.isBlank("متن"))
    }

    @Test fun oversizedInputIsBoundedByParsing() {
        val raw = "خط\n".repeat(5_000)
        val blocks = SafeExplanation.parseBlocks(raw)
        assertEquals(5_000, blocks.size)
    }
}
