package com.kianquiz.app.data.transfer

import com.kianquiz.app.data.repository.StudyPreferences
import com.kianquiz.app.data.repository.TopicPreferences
import com.kianquiz.app.domain.ALLOWED_PAGE_SIZES
import com.kianquiz.app.domain.FontScale
import com.kianquiz.app.domain.MAX_PASSES
import com.kianquiz.app.domain.MIN_PASSES
import com.kianquiz.app.domain.SortMode
import com.kianquiz.app.domain.StudyHeaderMode
import com.kianquiz.app.domain.ThemeMode
import kotlinx.serialization.json.Json

sealed interface BackupDecodeResult {
    data class Success(val envelope: BackupEnvelope) : BackupDecodeResult
    data class Failure(val message: String) : BackupDecodeResult
}

/** Native full-backup envelope codec with strict validation before any database mutation. */
object BackupCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(envelope: BackupEnvelope): String = json.encodeToString(BackupEnvelope.serializer(), envelope)

    fun decode(bytes: ByteArray): BackupDecodeResult {
        if (bytes.size > BackupEnvelope.MAX_BYTES) return BackupDecodeResult.Failure("حجم فایل پشتیبان بیش از حد مجاز است.")
        val text = QuestionImportCodec.decodeUtf8(bytes).trim()
        if (text.isEmpty()) return BackupDecodeResult.Failure("فایل خالی است.")
        val envelope = try {
            json.decodeFromString(BackupEnvelope.serializer(), text)
        } catch (e: Exception) {
            return BackupDecodeResult.Failure("فایل پشتیبان معتبر نیست یا ناقص است.")
        }
        return validate(envelope)
    }

    fun validate(envelope: BackupEnvelope): BackupDecodeResult {
        if (envelope.format != BackupEnvelope.FORMAT) return BackupDecodeResult.Failure("این فایل پشتیبان بومی کیان‌کوییز نیست.")
        if (envelope.version != BackupEnvelope.VERSION) return BackupDecodeResult.Failure("نسخهٔ فایل پشتیبان (${envelope.version}) پشتیبانی نمی‌شود.")
        if (envelope.profiles.isEmpty()) return BackupDecodeResult.Failure("فایل پشتیبان هیچ پروفایلی ندارد.")
        if (envelope.profiles.size > BackupEnvelope.MAX_PROFILES) return BackupDecodeResult.Failure("تعداد پروفایل‌ها بیش از حد مجاز است.")
        val totalQuestions = envelope.profiles.sumOf { it.questions.size }
        if (totalQuestions > BackupEnvelope.MAX_QUESTIONS_TOTAL) return BackupDecodeResult.Failure("تعداد سوالات بیش از حد مجاز است.")

        for ((pi, profile) in envelope.profiles.withIndex()) {
            if (profile.name.isBlank()) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: نام خالی است.")
            val ids = HashSet<String>()
            for (q in profile.questions) {
                if (q.id.isBlank()) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: شناسهٔ سوال خالی است.")
                if (!ids.add(q.id)) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: شناسهٔ سوال تکراری است.")
                if (q.displayedNumber <= 0) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: شمارهٔ نمایشی سوال نامعتبر است.")
                if (q.options.size < 2 || q.options.any { it.isBlank() }) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: گزینه‌های سوال نامعتبر است.")
                if (q.correctIndex !in q.options.indices) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: گزینهٔ صحیح خارج از محدوده است.")
                if (q.question.length > 200_000 || q.explanation.length > 200_000) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: متن سوال بیش از حد مجاز است.")
            }
            if (profile.questions.map { it.displayedNumber }.toSet().size != profile.questions.size) {
                return BackupDecodeResult.Failure("پروفایل ${pi + 1}: شمارهٔ نمایشی تکراری است.")
            }
            val byId = profile.questions.associateBy { it.id }
            profile.passes.forEach {
                val q = byId[it.questionId] ?: return BackupDecodeResult.Failure("پروفایل ${pi + 1}: ارجاع مرور به سوال ناموجود است.")
                if (it.passNumber !in 1..MAX_PASSES) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: شمارهٔ دور نامعتبر است.")
                if (it.selected != null && it.selected !in q.options.indices) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: گزینهٔ انتخاب‌شده نامعتبر است.")
            }
            profile.notes.forEach { if (it.questionId !in byId) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: یادداشت به سوال ناموجود ارجاع می‌دهد.") }
            profile.eliminations.forEach {
                val q = byId[it.questionId] ?: return BackupDecodeResult.Failure("پروفایل ${pi + 1}: حذف گزینه به سوال ناموجود ارجاع می‌دهد.")
                if (it.optionIndex !in q.options.indices) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: شمارهٔ گزینهٔ حذف‌شده نامعتبر است.")
            }
            profile.shuffle.forEach { if (it.questionId !in byId) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: ترتیب تصادفی به سوال ناموجود ارجاع می‌دهد.") }
            if (profile.lastQuestionId != null && profile.lastQuestionId !in byId) {
                return BackupDecodeResult.Failure("پروفایل ${pi + 1}: آخرین سوال به سوال ناموجود ارجاع می‌دهد.")
            }
            profile.draft?.let { draft ->
                if (draft.scope.isEmpty()) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: محدودهٔ آزمون ذخیره‌شده خالی است.")
                draft.scope.forEach { if (it !in byId) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: آزمون ذخیره‌شده به سوال ناموجود ارجاع می‌دهد.") }
                draft.selections.forEach { (qid, sel) ->
                    val q = byId[qid] ?: return BackupDecodeResult.Failure("پروفایل ${pi + 1}: پاسخ آزمون به سوال ناموجود ارجاع می‌دهد.")
                    if (sel !in q.options.indices) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: پاسخ آزمون نامعتبر است.")
                }
            }
            profile.latestResult?.let { result ->
                result.scope.forEach { if (it !in byId) return BackupDecodeResult.Failure("پروفایل ${pi + 1}: نتیجهٔ آزمون به سوال ناموجود ارجاع می‌دهد.") }
            }
        }
        return BackupDecodeResult.Success(envelope)
    }

    fun clampedSettings(settings: BackupSettings): BackupSettings = settings.copy(
        passCount = settings.passCount.coerceIn(MIN_PASSES, MAX_PASSES),
        activePass = settings.activePass.coerceIn(1, settings.passCount.coerceIn(MIN_PASSES, MAX_PASSES)),
        pageSize = if (settings.pageSize in ALLOWED_PAGE_SIZES) settings.pageSize else 50,
        sortMode = runCatching { SortMode.valueOf(settings.sortMode) }.getOrDefault(SortMode.ORIGINAL).name,
        theme = runCatching { ThemeMode.valueOf(settings.theme) }.getOrDefault(ThemeMode.SYSTEM).name,
        topicSortMode = TopicPreferences.decodeMode(settings.topicSortMode).name,
        topicOrder = settings.topicOrder.filter { it.isNotBlank() }.distinct(),
        fontScale = FontScale.clamp(settings.fontScale),
        studyState = if (StudyPreferences.decode(settings.studyState) != null) settings.studyState else "",
        studyHeaderMode = runCatching { StudyHeaderMode.valueOf(settings.studyHeaderMode) }.getOrNull()?.name
            ?: if (settings.revealHeaderOnScrollUp) StudyHeaderMode.SCROLL_UP.name else StudyHeaderMode.OFF.name
    )
}
