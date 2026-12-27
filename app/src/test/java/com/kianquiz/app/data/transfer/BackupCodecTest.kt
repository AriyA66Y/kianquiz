package com.kianquiz.app.data.transfer

import com.kianquiz.app.data.repository.RememberedStudyState
import com.kianquiz.app.data.repository.StudyPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private val profile = BackupProfile(
        name = "پروفایل الف",
        bankTitle = "بانک",
        settings = BackupSettings(passCount = 3, activePass = 1),
        questions = listOf(
            BackupQuestion(id = "a", displayedNumber = 1, question = "س۱", options = listOf("x", "y"), correctIndex = 0),
            BackupQuestion(id = "b", displayedNumber = 2, question = "س۲", options = listOf("x", "y", "z"), correctIndex = 2)
        ),
        passes = listOf(BackupPass(1, "a", selected = 0, status = "correct", flagged = true)),
        notes = listOf(BackupNote("b", "نکته")),
        eliminations = listOf(BackupElimination("b", 1)),
        shuffle = listOf(BackupShuffle("a", 0), BackupShuffle("b", 1)),
        lastQuestionId = "b",
        draft = BackupDraft(passNumber = 1, scope = listOf("a", "b"), durationSec = 120, remainingMs = 30_000, selections = mapOf("a" to 0)),
        latestResult = BackupResult(1, listOf("a"), mapOf("a" to 0), 1, 1, 0, 0, "100.0", "100.0", 10, 5)
    )

    private fun envelope(profiles: List<BackupProfile> = listOf(profile)) =
        BackupEnvelope(exportedAt = "2026-01-01T00:00:00Z", activeProfileId = null, profiles = profiles)

    @Test fun validEnvelopeRoundTrips() {
        val encoded = BackupCodec.encode(envelope())
        val decoded = BackupCodec.decode(encoded.toByteArray())
        assertTrue(decoded is BackupDecodeResult.Success)
        val env = (decoded as BackupDecodeResult.Success).envelope
        assertEquals(1, env.profiles.size)
        assertEquals("پروفایل الف", env.profiles[0].name)
        assertEquals("نکته", env.profiles[0].notes[0].text)
    }

    @Test fun wrongFormatOrVersionIsRejected() {
        assertTrue(BackupCodec.validate(envelope().copy(format = "other")) is BackupDecodeResult.Failure)
        assertTrue(BackupCodec.validate(envelope().copy(version = 99)) is BackupDecodeResult.Failure)
    }

    @Test fun truncatedOrMalformedJsonIsRejected() {
        assertTrue(BackupCodec.decode("{\"format\":\"kianquiz-backup\"".toByteArray()) is BackupDecodeResult.Failure)
        assertTrue(BackupCodec.decode("".toByteArray()) is BackupDecodeResult.Failure)
    }

    @Test fun duplicateQuestionIdsAreRejected() {
        val dup = profile.copy(
            questions = listOf(
                BackupQuestion(id = "a", displayedNumber = 1, question = "۱", options = listOf("x", "y"), correctIndex = 0),
                BackupQuestion(id = "a", displayedNumber = 2, question = "۲", options = listOf("x", "y"), correctIndex = 0)
            ),
            passes = emptyList(), notes = emptyList(), eliminations = emptyList(), shuffle = emptyList(),
            lastQuestionId = null, draft = null, latestResult = null
        )
        assertTrue(BackupCodec.validate(envelope(listOf(dup))) is BackupDecodeResult.Failure)
    }

    @Test fun invalidCorrectIndexIsRejected() {
        val bad = profile.copy(questions = listOf(profile.questions[0].copy(correctIndex = 5)))
        assertTrue(BackupCodec.validate(envelope(listOf(bad))) is BackupDecodeResult.Failure)
    }

    @Test fun danglingReferencesAreRejected() {
        val badPass = profile.copy(passes = listOf(BackupPass(1, "missing")))
        assertTrue(BackupCodec.validate(envelope(listOf(badPass))) is BackupDecodeResult.Failure)
        val badNote = profile.copy(notes = listOf(BackupNote("missing", "x")))
        assertTrue(BackupCodec.validate(envelope(listOf(badNote))) is BackupDecodeResult.Failure)
        val badDraft = profile.copy(draft = profile.draft!!.copy(selections = mapOf("missing" to 0)))
        assertTrue(BackupCodec.validate(envelope(listOf(badDraft))) is BackupDecodeResult.Failure)
    }

    @Test fun settingsAreClamped() {
        val clamped = BackupCodec.clampedSettings(BackupSettings(passCount = 99, activePass = 50, pageSize = 7, sortMode = "nope", theme = "neon", fontScale = 999))
        assertEquals(15, clamped.passCount)
        assertEquals(15, clamped.activePass)
        assertEquals(50, clamped.pageSize)
        assertEquals("ORIGINAL", clamped.sortMode)
        assertEquals("SYSTEM", clamped.theme)
        assertEquals(com.kianquiz.app.domain.FontScale.MAX, clamped.fontScale)
    }

    @Test fun studyStateIsKeptOnlyWhenValid() {
        val valid = StudyPreferences.encode(RememberedStudyState(page = 2, topics = listOf("قلب")))
        assertEquals(valid, BackupCodec.clampedSettings(BackupSettings(studyState = valid)).studyState)
        assertEquals("", BackupCodec.clampedSettings(BackupSettings(studyState = "not-json")).studyState)
    }

    @Test fun studySettingsDefaultsAreBackwardCompatible() {
        val clamped = BackupCodec.clampedSettings(BackupSettings())
        org.junit.Assert.assertTrue(clamped.revealHeaderOnScrollUp)
        org.junit.Assert.assertTrue(clamped.rememberFilters)
        org.junit.Assert.assertTrue(clamped.restoreLastPlace)
    }

    @Test fun headerModeClampsAndFallsBackToLegacySwitch() {
        assertEquals("MANUAL", BackupCodec.clampedSettings(BackupSettings(studyHeaderMode = "MANUAL")).studyHeaderMode)
        assertEquals("SCROLL_UP", BackupCodec.clampedSettings(BackupSettings(studyHeaderMode = "nope")).studyHeaderMode)
        // Older backups without studyHeaderMode derive it from the legacy boolean switch.
        assertEquals("OFF", BackupCodec.clampedSettings(BackupSettings(revealHeaderOnScrollUp = false)).studyHeaderMode)
        assertEquals("SCROLL_UP", BackupCodec.clampedSettings(BackupSettings(revealHeaderOnScrollUp = true)).studyHeaderMode)
    }

    @Test fun headerModeParsesWithSafeDefault() {
        assertEquals(com.kianquiz.app.domain.StudyHeaderMode.SCROLL_UP, com.kianquiz.app.domain.parseStudyHeaderMode(null))
        assertEquals(com.kianquiz.app.domain.StudyHeaderMode.SCROLL_UP, com.kianquiz.app.domain.parseStudyHeaderMode("bogus"))
        assertEquals(com.kianquiz.app.domain.StudyHeaderMode.OFF, com.kianquiz.app.domain.parseStudyHeaderMode("OFF"))
        assertEquals(com.kianquiz.app.domain.StudyHeaderMode.MANUAL, com.kianquiz.app.domain.parseStudyHeaderMode("MANUAL"))
    }
}
