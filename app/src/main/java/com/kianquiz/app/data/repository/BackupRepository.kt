package com.kianquiz.app.data.repository

import androidx.room.withTransaction
import com.kianquiz.app.data.local.AppStateEntity
import com.kianquiz.app.data.local.ExamDraftEntity
import com.kianquiz.app.data.local.ExamResultEntity
import com.kianquiz.app.data.local.KianQuizDatabase
import com.kianquiz.app.data.local.LastPositionEntity
import com.kianquiz.app.data.local.NoteEntity
import com.kianquiz.app.data.local.PassEntryEntity
import com.kianquiz.app.data.local.ProfileEntity
import com.kianquiz.app.data.local.ProfileSettingsEntity
import com.kianquiz.app.data.local.QuestionEntity
import com.kianquiz.app.data.local.ShuffleOrderEntity
import com.kianquiz.app.data.transfer.BackupCodec
import com.kianquiz.app.data.transfer.BackupDraft
import com.kianquiz.app.data.transfer.BackupElimination
import com.kianquiz.app.data.transfer.BackupEnvelope
import com.kianquiz.app.data.transfer.BackupNote
import com.kianquiz.app.data.transfer.BackupPass
import com.kianquiz.app.data.transfer.BackupProfile
import com.kianquiz.app.data.transfer.BackupQuestion
import com.kianquiz.app.data.transfer.BackupResult
import com.kianquiz.app.data.transfer.BackupSettings
import com.kianquiz.app.data.transfer.BackupShuffle
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID

sealed interface BackupExportResult {
    data class Success(val fileName: String, val json: String) : BackupExportResult
    data class Failure(val message: String) : BackupExportResult
}

sealed interface BackupRestoreResult {
    data class Success(val profileNames: List<String>) : BackupRestoreResult
    data class Failure(val message: String) : BackupRestoreResult
}

class BackupRepository(private val db: KianQuizDatabase) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun exportFullBackup(): BackupExportResult = db.withTransaction { buildBackup() }

    private suspend fun buildBackup(): BackupExportResult {
        val profiles = db.profileDao().getAll()
        if (profiles.size > BackupEnvelope.MAX_PROFILES) return BackupExportResult.Failure("تعداد پروفایل‌ها برای پشتیبان‌گیری بیش از حد مجاز است.")
        val exportProfiles = ArrayList<BackupProfile>()
        var totalQuestions = 0
        for (p in profiles) {
            val settings = db.profileDao().getSettings(p.id) ?: return BackupExportResult.Failure("تنظیمات پروفایل «${p.name}» خوانده نشد.")
            val questions = db.questionDao().getByProfile(p.id)
            totalQuestions += questions.size
            if (totalQuestions > BackupEnvelope.MAX_QUESTIONS_TOTAL) return BackupExportResult.Failure("تعداد سوالات برای پشتیبان‌گیری بیش از حد مجاز است.")
            val entries = db.studyDao().getEntries(p.id)
            val notes = db.studyDao().getNotes(p.id)
            val elims = db.studyDao().getEliminations(p.id)
            val shuffle = db.studyDao().getShuffle(p.id)
            val last = db.studyDao().getLastPosition(p.id)
            val draft = db.examDao().getDraft(p.id)
            val latest = db.examDao().getLatestResult(p.id)
            exportProfiles.add(
                BackupProfile(
                    name = p.name,
                    bankTitle = p.bankTitle,
                    settings = BackupSettings(
                        passCount = settings.passCount, activePass = settings.activePass, pageSize = settings.pageSize,
                        sortMode = settings.sortMode, theme = settings.theme, defaultTopic = settings.defaultTopic,
                        autoNumberIds = settings.autoNumberIds,
                        topicSortMode = settings.topicSortMode,
                        topicOrder = TopicPreferences.decodeOrder(settings.topicOrder),
                        fontScale = settings.fontScale,
                        revealHeaderOnScrollUp = settings.revealHeaderOnScrollUp,
                        studyHeaderMode = settings.studyHeaderMode,
                        rememberFilters = settings.rememberFilters,
                        restoreLastPlace = settings.restoreLastPlace,
                        studyState = settings.studyState
                    ),
                    questions = questions.map {
                        BackupQuestion(
                            id = it.id, displayedNumber = it.displayedNumber, topic = it.topic, source = it.source,
                            question = it.question, options = decodeOptionList(it.options), correctIndex = it.correctIndex,
                            explanation = it.explanation, correctionNote = it.correctionNote, createdAt = it.createdAt
                        )
                    },
                    passes = entries.map { BackupPass(it.passNumber, it.questionId, it.selected, it.status, it.flagged) },
                    notes = notes.map { BackupNote(it.questionId, it.text, it.updatedAt) },
                    eliminations = elims.map { BackupElimination(it.questionId, it.optionIndex) },
                    shuffle = shuffle.map { BackupShuffle(it.questionId, it.position) },
                    lastQuestionId = last?.questionId,
                    draft = draft?.let {
                        BackupDraft(
                            passNumber = it.passNumber,
                            scope = db.examRepositoryScope(it),
                            durationSec = it.durationSec,
                            remainingMs = it.remainingAtAnchorMs,
                            selections = db.examRepositorySelections(it),
                            startedAt = it.startedAt
                        )
                    },
                    latestResult = latest?.let {
                        BackupResult(
                            passNumber = it.passNumber, scope = decodeStringList(it.scope),
                            selections = decodeIntMap(it.selections), total = it.total, correct = it.correct,
                            wrong = it.wrong, unanswered = it.unanswered, rawPct = it.rawPct, negPct = it.negPct,
                            elapsedSec = it.elapsedSec, finishedAt = it.finishedAt
                        )
                    }
                )
            )
        }
        val active = db.profileDao().getAppState()?.activeProfileId
        val envelope = BackupEnvelope(
            exportedAt = Instant.now().toString(),
            activeProfileId = active,
            profiles = exportProfiles
        )
        val validation = BackupCodec.validate(envelope)
        if (validation is com.kianquiz.app.data.transfer.BackupDecodeResult.Failure) return BackupExportResult.Failure(validation.message)
        val stamp = Instant.now().toString().replace(":", "-").take(19)
        return BackupExportResult.Success("kianquiz-backup-$stamp.json", BackupCodec.encode(envelope))
    }

    /** Restores every backup profile as an independent copy with remapped local IDs. Active profile is unchanged. */
    suspend fun restoreNative(envelope: BackupEnvelope): BackupRestoreResult = db.withTransaction {
        val existingNames = db.profileDao().getAll().map { it.name }.toMutableList()
        val restoredNames = ArrayList<String>()
        val now = System.currentTimeMillis()
        var order = 0
        for (bp in envelope.profiles) {
            val newProfileId = UUID.randomUUID().toString()
            val name = uniqueName(bp.name.trim().ifEmpty { "پروفایل بازیابی‌شده" }, existingNames)
            existingNames.add(name)
            restoredNames.add(name)
            db.profileDao().insert(ProfileEntity(newProfileId, name, bp.bankTitle.ifBlank { "بانک سوال" }, now + order, now + order))
            order++
            val settings = BackupCodec.clampedSettings(bp.settings)
            db.profileDao().setSettings(
                ProfileSettingsEntity(
                    profileId = newProfileId, passCount = settings.passCount, activePass = settings.activePass,
                    pageSize = settings.pageSize, sortMode = settings.sortMode, theme = settings.theme,
                    defaultTopic = settings.defaultTopic.ifBlank { "عمومی" }, autoNumberIds = settings.autoNumberIds,
                    topicSortMode = TopicPreferences.decodeMode(settings.topicSortMode).name,
                    topicOrder = TopicPreferences.encodeOrder(settings.topicOrder),
                    fontScale = settings.fontScale,
                    revealHeaderOnScrollUp = settings.revealHeaderOnScrollUp,
                    studyHeaderMode = settings.studyHeaderMode,
                    rememberFilters = settings.rememberFilters,
                    restoreLastPlace = settings.restoreLastPlace,
                    studyState = settings.studyState
                )
            )
            val idMap = HashMap<String, String>()
            val rows = bp.questions.map { q ->
                val newId = UUID.randomUUID().toString()
                idMap[q.id] = newId
                QuestionEntity(
                    id = newId, profileId = newProfileId, displayedNumber = q.displayedNumber, topic = q.topic,
                    source = q.source, question = q.question,
                    options = json.encodeToString(ListSerializer(String.serializer()), q.options),
                    correctIndex = q.correctIndex, explanation = q.explanation, correctionNote = q.correctionNote,
                    createdAt = q.createdAt
                )
            }
            db.questionDao().insertAll(rows)

            val passes = bp.passes.mapNotNull { e ->
                val qid = idMap[e.questionId] ?: return@mapNotNull null
                PassEntryEntity(newProfileId, e.passNumber, qid, e.selected, e.status, e.flagged)
            }
            if (passes.isNotEmpty()) db.studyDao().upsertEntries(passes)
            bp.notes.forEach { n ->
                val qid = idMap[n.questionId] ?: return@forEach
                db.studyDao().upsertNote(NoteEntity(newProfileId, qid, n.text, n.updatedAt))
            }
            bp.eliminations.forEach { e ->
                val qid = idMap[e.questionId] ?: return@forEach
                db.studyDao().insertElimination(com.kianquiz.app.data.local.EliminationEntity(newProfileId, qid, e.optionIndex))
            }
            val shuffle = bp.shuffle.mapNotNull { s -> idMap[s.questionId]?.let { ShuffleOrderEntity(newProfileId, it, s.position) } }
            if (shuffle.isNotEmpty()) db.studyDao().insertShuffle(shuffle)
            bp.lastQuestionId?.let { old ->
                idMap[old]?.let { db.studyDao().setLastPosition(LastPositionEntity(newProfileId, it, 1)) }
            }
            bp.draft?.let { d ->
                val scope = d.scope.mapNotNull { idMap[it] }
                if (scope.isNotEmpty()) {
                    val selections = d.selections.mapNotNull { (old, sel) -> idMap[old]?.let { it to sel } }.toMap()
                    db.examDao().upsertDraft(
                        ExamDraftEntity(
                            profileId = newProfileId,
                            attemptId = UUID.randomUUID().toString(),
                            passNumber = d.passNumber,
                            scope = json.encodeToString(ListSerializer(String.serializer()), scope),
                            durationSec = d.durationSec,
                            remainingAtAnchorMs = d.remainingMs.coerceIn(0, d.durationSec * 1000),
                            anchorElapsedMs = null,
                            anchorWallMs = now,
                            running = false, // restored paused
                            pendingExpiryNotice = false,
                            selections = json.encodeToString(MapSerializer(String.serializer(), Int.serializer()), selections),
                            startedAt = d.startedAt,
                            updatedAt = now
                        )
                    )
                }
            }
            bp.latestResult?.let { r ->
                val scope = r.scope.mapNotNull { idMap[it] }
                val selections = r.selections.mapNotNull { (old, sel) -> idMap[old]?.let { it to sel } }.toMap()
                if (scope.isNotEmpty()) {
                    db.examDao().insertResult(
                        ExamResultEntity(
                            profileId = newProfileId, attemptId = UUID.randomUUID().toString(), passNumber = r.passNumber,
                            scope = json.encodeToString(ListSerializer(String.serializer()), scope),
                            selections = json.encodeToString(MapSerializer(String.serializer(), Int.serializer()), selections),
                            total = r.total, correct = r.correct, wrong = r.wrong, unanswered = r.unanswered,
                            rawPct = r.rawPct, negPct = r.negPct, elapsedSec = r.elapsedSec, finishedAt = r.finishedAt,
                            invalidated = false
                        )
                    )
                }
            }
        }
        BackupRestoreResult.Success(restoredNames)
    }

    sealed interface LegacyRestoreResult {
        data class Success(val matched: Int, val skipped: Int) : LegacyRestoreResult
        data class Failure(val message: String) : LegacyRestoreResult
    }

    /**
     * Replaces the review state of one target profile with a legacy progress backup.
     * Only existing same-number questions with valid option indices are mapped; settings are
     * clamped; legacy in-progress exams are never resumed; changesSinceBackup is ignored.
     */
    suspend fun restoreLegacy(targetProfileId: String, state: com.kianquiz.app.data.transfer.LegacyState): LegacyRestoreResult = db.withTransaction {
        if (db.examDao().getDraft(targetProfileId) != null) {
            return@withTransaction LegacyRestoreResult.Failure("برای این پروفایل آزمون در جریان است؛ ابتدا آن را دور بریزید یا تمام کنید.")
        }
        val bank = db.questionDao().getByProfile(targetProfileId).map { it.toDomain() }
        val preview = com.kianquiz.app.data.transfer.LegacyBackupCodec.preview(state, bank)
        if (!preview.canRestore) {
            return@withTransaction LegacyRestoreResult.Failure("هیچ ارجاع معتبری به سوالات این بانک پیدا نشد. شماره‌های سوال فایل با بانک مقصد هم‌خوان نیستند.")
        }
        val byId = bank.associateBy { it.id }
        db.studyDao().deleteAllPasses(targetProfileId)
        db.studyDao().deleteAllNotes(targetProfileId)
        db.studyDao().deleteAllEliminations(targetProfileId)
        db.studyDao().clearShuffle(targetProfileId)
        db.studyDao().clearLastPosition(targetProfileId)

        val passes = preview.mapping.passes.mapNotNull { p ->
            val q = byId[p.questionId] ?: return@mapNotNull null
            val selected = p.selected
            val status = if (selected == null) null else if (selected == q.correctIndex) "correct" else "wrong"
            PassEntryEntity(targetProfileId, p.passNumber, q.id, selected, status, p.flagged)
        }
        if (passes.isNotEmpty()) db.studyDao().upsertEntries(passes)
        preview.mapping.notes.forEach { n ->
            if (n.questionId in byId) db.studyDao().upsertNote(NoteEntity(targetProfileId, n.questionId, n.text, System.currentTimeMillis()))
        }
        preview.mapping.eliminations.forEach { (qid, idx) ->
            if (qid in byId) db.studyDao().insertElimination(com.kianquiz.app.data.local.EliminationEntity(targetProfileId, qid, idx))
        }
        if (preview.sortMode == "SHUFFLE" && preview.mapping.shuffle.isNotEmpty()) {
            db.studyDao().insertShuffle(preview.mapping.shuffle.map { (qid, pos) -> ShuffleOrderEntity(targetProfileId, qid, pos) })
        }
        preview.mapping.lastQuestionId?.let { db.studyDao().setLastPosition(LastPositionEntity(targetProfileId, it, 1)) }

        val settings = db.profileDao().getSettings(targetProfileId)
        if (settings != null) {
            db.profileDao().setSettings(
                settings.copy(
                    passCount = preview.passCount,
                    activePass = preview.activePass,
                    pageSize = preview.pageSize ?: settings.pageSize,
                    sortMode = preview.sortMode ?: settings.sortMode,
                    theme = preview.theme ?: settings.theme
                )
            )
        }
        val skipped = preview.mapping.missingRefs + preview.mapping.invalidOptionRefs + preview.mapping.skippedNotes +
            preview.mapping.skippedEliminations + preview.mapping.skippedShuffle
        LegacyRestoreResult.Success(preview.mapping.matchedQuestions.size, skipped)
    }

    private fun uniqueName(base: String, existing: List<String>): String {
        if (base !in existing) return base
        var n = 1
        while (true) {
            val candidate = "$base (کپی${if (n == 1) "" else " ${n.toFaDigits()}"})"
            if (candidate !in existing) return candidate
            n++
        }
    }

    private fun Int.toFaDigits(): String = com.kianquiz.app.domain.Digits.toFa(this)

    private fun decodeStringList(raw: String): List<String> = runCatching {
        json.decodeFromString(ListSerializer(String.serializer()), raw)
    }.getOrDefault(emptyList())

    private fun decodeIntMap(raw: String): Map<String, Int> = runCatching {
        json.decodeFromString(MapSerializer(String.serializer(), Int.serializer()), raw)
    }.getOrDefault(emptyMap())
}

private fun KianQuizDatabase.examRepositoryScope(draft: ExamDraftEntity): List<String> = runCatching {
    Json.decodeFromString(ListSerializer(String.serializer()), draft.scope)
}.getOrDefault(emptyList())

private fun KianQuizDatabase.examRepositorySelections(draft: ExamDraftEntity): Map<String, Int> = runCatching {
    Json.decodeFromString(MapSerializer(String.serializer(), Int.serializer()), draft.selections)
}.getOrDefault(emptyMap())
