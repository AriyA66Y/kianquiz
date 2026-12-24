package com.kianquiz.app.data.transfer

import com.kianquiz.app.domain.PassEntry
import com.kianquiz.app.domain.PassStatus
import com.kianquiz.app.domain.question
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StandaloneHtmlExportTest {

    private val template = "<!DOCTYPE html><html dir=\"rtl\"><script type=\"application/json\" id=\"quiz-embed\">__KIANKUZ_PAYLOAD__</script></html>"

    private val questions = listOf(
        question(id = "uuid-a", number = 1, stem = "سوال اول", explanation = "<b>توضیح</b>"),
        question(id = "uuid-b", number = 2, stem = "سوال دوم")
    )

    @Test fun questionsOnlyHasNoState() {
        val html = StandaloneHtmlExporter.render(
            template,
            HtmlExportData(title = "بانک", questions = questions, storageKey = "key_1"),
            includeState = false
        )
        assertTrue(html.contains("key_1"))
        assertTrue(html.contains("سوال اول"))
        assertFalse(html.contains("\"state\""))
    }

    @Test fun reviewModeEmbedsStateMappedToDisplayNumbers() {
        val html = StandaloneHtmlExporter.render(
            template,
            HtmlExportData(
                title = "بانک",
                questions = questions,
                passes = mapOf(1 to mapOf("uuid-a" to PassEntry(selected = 1, status = PassStatus.WRONG, flagged = true))),
                notes = mapOf("uuid-b" to "یادداشت من"),
                eliminations = mapOf("uuid-a" to setOf(0, 2)),
                lastQuestionId = "uuid-b"
            ),
            includeState = true
        )
        assertTrue(html.contains("\"state\""))
        assertTrue(html.contains("\"1\":{\"selected\":1"))
        assertTrue(html.contains("یادداشت من"))
        assertTrue(html.contains("\"lastQuestionId\":\"2\""))
    }

    @Test fun eachExportGetsItsOwnStorageKey() {
        val data = HtmlExportData(title = "بانک", questions = questions)
        val a = StandaloneHtmlExporter.render(template, data, includeState = false)
        val b = StandaloneHtmlExporter.render(template, data, includeState = false)
        assertNotEquals(a, b)
    }

    @Test fun markupLikeUserTextCannotTerminateTheJsonBlock() {
        val hostile = "</script><script>alert('x')</script> & <img src=x>"
        val html = StandaloneHtmlExporter.render(
            template,
            HtmlExportData(
                title = "بانک",
                questions = listOf(question(id = "q", number = 1, stem = hostile, explanation = hostile)),
                storageKey = "k"
            ),
            includeState = false
        )
        assertFalse(html.take(4000), html.contains("</script><script>alert"))
        assertTrue(html.take(4000), html.contains("u003c"))
        assertTrue(html.take(4000), html.contains("u0026"))
        // Exactly one closing script tag: the template's own.
        assertEquals(1, Regex("</script>").findAll(html).count())
    }

    @Test fun oneProfileSnapshotDoesNotMingleAnother() {
        val html = StandaloneHtmlExporter.render(
            template,
            HtmlExportData(
                title = "الف",
                questions = listOf(questions[0]),
                passes = mapOf(1 to mapOf("uuid-a" to PassEntry(selected = 0, status = PassStatus.CORRECT))),
                storageKey = "profile_a"
            ),
            includeState = true
        )
        assertFalse(html.contains("profile_b"))
        assertFalse(html.contains("uuid-b"))
        assertTrue(html.contains("uuid-a").not())
    }
}
