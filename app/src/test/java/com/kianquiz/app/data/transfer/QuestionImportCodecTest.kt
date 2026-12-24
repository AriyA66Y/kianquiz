package com.kianquiz.app.data.transfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionImportCodecTest {

    private fun parse(text: String, topic: String = "عمومی") = QuestionImportCodec.parseText(text, topic)

    private fun success(text: String, topic: String = "عمومی"): ImportParseResult.Success {
        val r = parse(text, topic)
        assertTrue("expected success but was $r", r is ImportParseResult.Success)
        return r as ImportParseResult.Success
    }

    @Test fun parsesMinimalValidArray() {
        val items = success("""[{"question":"سوال؟","options":["یک","دو"],"correctIndex":1}]""").items
        assertEquals(1, items.size)
        assertEquals("عمومی", items[0].topic)
        assertEquals(1, items[0].correctIndex)
        assertEquals(listOf("یک", "دو"), items[0].options)
    }

    @Test fun acceptsOptionalFieldsAndIgnoresUnknown() {
        val item = success("""[{"id":"۱۲","question":"س","options":["a","b"],"correctIndex":"۱","topic":"قلب","source":"بورد","explanation":"e","correctionNote":"c","extra":true}]""").items[0]
        assertEquals(12, item.sourceId)
        assertEquals(1, item.correctIndex)
        assertEquals("قلب", item.topic)
        assertEquals("بورد", item.source)
        assertEquals("e", item.explanation)
        assertEquals("c", item.correctionNote)
    }

    @Test fun nullOptionalTextBecomesEmpty() {
        val item = success("""[{"question":"س","options":["a","b"],"correctIndex":0,"topic":null,"source":null,"explanation":null}]""").items[0]
        assertEquals("عمومی", item.topic)
        assertEquals("", item.source)
        assertEquals("", item.explanation)
    }

    @Test fun utf8BomIsAccepted() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + """[{"question":"س","options":["a","b"],"correctIndex":0}]""".toByteArray()
        assertTrue(QuestionImportCodec.parse(bytes, "عمومی") is ImportParseResult.Success)
    }

    @Test fun rejectsMarkdownFence() {
        assertTrue(parse("```json\n[{\"question\":\"س\",\"options\":[\"a\",\"b\"],\"correctIndex\":0}]\n```") is ImportParseResult.Failure)
    }

    @Test fun rejectsJavaScriptDeclaration() {
        assertTrue(parse("const questions = [{\"question\":\"س\",\"options\":[\"a\",\"b\"],\"correctIndex\":0}];") is ImportParseResult.Failure)
    }

    @Test fun rejectsNonArrayAndEmptyArray() {
        assertTrue(parse("{}") is ImportParseResult.Failure)
        assertTrue(parse("[]") is ImportParseResult.Failure)
        assertTrue(parse("") is ImportParseResult.Failure)
    }

    @Test fun rejectsInvalidItems() {
        assertTrue(parse("""[{"question":"","options":["a","b"],"correctIndex":0}]""") is ImportParseResult.Failure)
        assertTrue(parse("""[{"question":"س","options":["a"],"correctIndex":0}]""") is ImportParseResult.Failure)
        assertTrue(parse("""[{"question":"س","options":["a"," "],"correctIndex":0}]""") is ImportParseResult.Failure)
        assertTrue(parse("""[{"question":"س","options":["a","b"],"correctIndex":2}]""") is ImportParseResult.Failure)
        assertTrue(parse("""[{"question":"س","options":["a","b"],"correctIndex":-1}]""") is ImportParseResult.Failure)
        assertTrue(parse("""[{"question":"س","options":["a","b"],"correctIndex":1.5}]""") is ImportParseResult.Failure)
        assertTrue(parse("""[{"question":"س","options":["a","b"],"correctIndex":null}]""") is ImportParseResult.Failure)
        assertTrue(parse("""[{"question":"س","options":["a","b"],"correctIndex":true}]""") is ImportParseResult.Failure)
        assertTrue(parse("""[{"question":"س","options":["a","b"]}]""") is ImportParseResult.Failure)
        assertTrue(parse("""[{"question":5,"options":["a","b"],"correctIndex":0}]""") is ImportParseResult.Failure)
        assertTrue(parse("""[{"question":"س","options":["a","b"],"correctIndex":0,"topic":5}]""") is ImportParseResult.Failure)
    }

    @Test fun oneInvalidItemRejectsWholeBatch() {
        val r = parse("""[{"question":"خوب","options":["a","b"],"correctIndex":0},{"question":"بد","options":["a"],"correctIndex":0}]""")
        assertTrue(r is ImportParseResult.Failure)
        assertTrue((r as ImportParseResult.Failure).errors.any { it.index == 1 })
    }

    @Test fun autoNumberingStartsAfterHighestAllocated() {
        val items = success("""[{"id":1,"question":"a","options":["x","y"],"correctIndex":0},{"id":2,"question":"b","options":["x","y"],"correctIndex":0}]""").items
        val plan = QuestionImportCodec.plan(items, existingDisplayIds = setOf(1, 5), maxAllocatedId = 5, autoNumbering = true)
        assertEquals(listOf(6, 7), plan.items.map { it.displayId })
        assertEquals(2, plan.reassignedCount)
    }

    @Test fun manualNumberingKeepsValidUnusedAndReassignsConflicts() {
        val items = success("""[{"id":1,"question":"a","options":["x","y"],"correctIndex":0},{"id":9,"question":"b","options":["x","y"],"correctIndex":0},{"id":9,"question":"c","options":["x","y"],"correctIndex":0},{"question":"d","options":["x","y"],"correctIndex":0}]""").items
        val plan = QuestionImportCodec.plan(items, existingDisplayIds = setOf(1), maxAllocatedId = 5, autoNumbering = false)
        // 1 conflicts with the bank, 9 is kept once, duplicate 9 and missing id get deterministic next numbers.
        assertEquals(4, plan.items.size)
        assertEquals(setOf(plan.items[0].displayId, 9, plan.items[2].displayId, plan.items[3].displayId).size, 4)
        assertEquals(9, plan.items[1].displayId)
        assertEquals(3, plan.items.count { it.reassigned })
    }


    @Test fun multipleFilesAreCombinedInSelectionOrder() {
        val a = """[{"id":1,"question":"الف","options":["x","y"],"correctIndex":0}]""".toByteArray()
        val b = """[{"id":2,"question":"ب","options":["x","y"],"correctIndex":1}]""".toByteArray()
        val result = QuestionImportCodec.parseFiles(listOf("a.json" to a, "b.json" to b), "عمومی")
        assertEquals(0, result.errors.size)
        assertEquals(listOf("الف", "ب"), result.items.map { it.stem })
    }

    @Test fun oneInvalidFileRejectsTheWholeMultiFileBatch() {
        val good = """[{"question":"خوب","options":["x","y"],"correctIndex":0}]""".toByteArray()
        val bad = """[{"question":"بد","options":["x"],"correctIndex":0}]""".toByteArray()
        val result = QuestionImportCodec.parseFiles(listOf("good.json" to good, "bad.json" to bad), "عمومی")
        assertTrue(result.items.isEmpty())
        assertTrue(result.errors.any { it.contains("bad.json") })
    }
}
