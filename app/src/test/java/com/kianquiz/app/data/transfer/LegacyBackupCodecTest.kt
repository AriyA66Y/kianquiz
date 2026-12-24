package com.kianquiz.app.data.transfer

import com.kianquiz.app.domain.question
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyBackupCodecTest {

    private val bank = listOf(
        question(id = "uuid-1", number = 1, options = listOf("a", "b", "c", "d")),
        question(id = "uuid-2", number = 2, options = listOf("a", "b")),
        question(id = "uuid-3", number = 3, options = listOf("a", "b"))
    )

    private fun decode(text: String): LegacyState {
        val r = LegacyBackupCodec.decode(text.toByteArray())
        assertTrue("expected success but was $r", r is LegacyDecodeResult.Success)
        return (r as LegacyDecodeResult.Success).state
    }

    @Test fun decodesWrappedBackup() {
        val state = decode(
            """{"storageKey":"quiz_x","exportedAt":"2024","data":{"passes":{"1":{"1":{"selected":2,"status":"wrong","flagged":true},"99":{"selected":0}}},"notes":{"2":"یادداشت"},"eliminated":{"1":[0,1]},"activePass":2,"passCount":4,"pageSize":30,"sortMode":"smart","theme":"dark","lastQuestionId":"2","changesSinceBackup":7,"examSession":{"remainingSec":10}}}"""
        )
        assertEquals("quiz_x", state.storageKey)
        assertEquals(4, state.passCount)
        assertEquals("یادداشت", state.notes["2"])
        assertEquals(listOf(0, 1), state.eliminated["1"])
        assertTrue(state.hasExamSession)
        assertEquals(7L, state.changesSinceBackup)
    }

    @Test fun decodesPlainState() {
        val state = decode("""{"passes":{"1":{"3":{"selected":1,"status":"correct"}}}}""")
        assertEquals(1, state.passes.size)
        assertEquals(1, state.passes[1]?.get("3")?.selected)
    }

    @Test fun rejectsNonProgressJson() {
        assertTrue(LegacyBackupCodec.decode("""[{"question":"x"}]""".toByteArray()) is LegacyDecodeResult.Failure)
        assertTrue(LegacyBackupCodec.decode("""{"questions":[]}""".toByteArray()) is LegacyDecodeResult.Failure)
        assertTrue(LegacyBackupCodec.decode("not json".toByteArray()) is LegacyDecodeResult.Failure)
    }

    @Test fun mapsByDisplayedNumberNotPosition() {
        val state = decode("""{"passes":{"1":{"۲":{"selected":1,"status":"wrong"},"5":{"selected":0}}}}""")
        val preview = LegacyBackupCodec.preview(state, bank)
        assertTrue(preview.canRestore)
        assertEquals(setOf(2), preview.mapping.matchedQuestions)
        assertEquals("uuid-2", preview.mapping.passes[0].questionId)
        assertEquals(1, preview.mapping.passes[0].selected)
        assertEquals(1, preview.mapping.missingRefs)
    }

    @Test fun skipsInvalidOptionIndicesAndReportsThem() {
        val state = decode("""{"passes":{"1":{"2":{"selected":5}}},"eliminated":{"2":[0,9]}}""")
        val preview = LegacyBackupCodec.preview(state, bank)
        assertEquals(null, preview.mapping.passes[0].selected)
        assertEquals(1, preview.mapping.invalidOptionRefs)
        assertEquals(listOf("uuid-2" to 0), preview.mapping.eliminations)
        assertEquals(1, preview.mapping.skippedEliminations)
    }

    @Test fun mismatchedBankCannotRestore() {
        val state = decode("""{"passes":{"1":{"50":{"selected":0},"60":{"selected":1}}}}""")
        val preview = LegacyBackupCodec.preview(state, bank)
        assertFalse(preview.canRestore)
        assertEquals(2, preview.mapping.missingRefs)
    }

    @Test fun notesAndLastQuestionMapOnlyWhenPresent() {
        val state = decode("""{"passes":{"1":{"1":{"selected":0}}},"notes":{"2":"n","7":"gone"},"lastQuestionId":"3"}""")
        val preview = LegacyBackupCodec.preview(state, bank)
        assertEquals(1, preview.mapping.notes.size)
        assertEquals("uuid-3", preview.mapping.lastQuestionId)
        assertEquals(1, preview.mapping.skippedNotes)
    }

    @Test fun legacyExamIsReportedButNeverResumed() {
        val state = decode("""{"passes":{"1":{"1":{"selected":0}}},"examSession":{"selections":{"1":0},"remainingSec":5}}""")
        val preview = LegacyBackupCodec.preview(state, bank)
        assertTrue(preview.hasExamSession)
        assertTrue(preview.mapping.legacyExamNotResumed)
    }
}
