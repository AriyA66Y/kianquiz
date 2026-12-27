package com.kianquiz.app.domain

enum class PassStatus { CORRECT, WRONG }

data class PassEntry(
    val selected: Int? = null,
    val status: PassStatus? = null,
    val flagged: Boolean = false
)

/** Priority: Wrong > Flagged > Correct > Unset. Labels can still show both wrong and flagged. */
enum class EffectiveStatus { UNSET, CORRECT, FLAG, WRONG }

fun PassEntry.effectiveStatus(): EffectiveStatus = when {
    status == PassStatus.WRONG -> EffectiveStatus.WRONG
    flagged -> EffectiveStatus.FLAG
    status == PassStatus.CORRECT -> EffectiveStatus.CORRECT
    else -> EffectiveStatus.UNSET
}

fun PassEntry.isAnswered(): Boolean = selected != null && selected >= 0

data class Question(
    val id: String,
    val displayId: Int,
    val topic: String,
    val source: String,
    val stem: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val correctionNote: String
)

enum class SortMode { ORIGINAL, SHUFFLE, SMART }

enum class StatusFilter { ALL, UNANSWERED, WRONG, FLAGGED, HAS_NOTE, PREV_WEAK, CORRECTION }

enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** How the study header can be revealed after scrolling away: off, automatic (scroll up) or manual (top button). */
enum class StudyHeaderMode { OFF, SCROLL_UP, MANUAL }

fun parseStudyHeaderMode(raw: String?): StudyHeaderMode =
    runCatching { StudyHeaderMode.valueOf(raw ?: "") }.getOrDefault(StudyHeaderMode.SCROLL_UP)

const val DEFAULT_PASS_COUNT = 3
const val MIN_PASSES = 1
const val MAX_PASSES = 15
const val DEFAULT_PAGE_SIZE = 50
val ALLOWED_PAGE_SIZES = listOf(30, 50, 100, 0) // 0 = All
const val GENERAL_TOPIC = "عمومی"

data class ProfileSettings(
    val passCount: Int = DEFAULT_PASS_COUNT,
    val activePass: Int = 1,
    val pageSize: Int = DEFAULT_PAGE_SIZE,
    val sortMode: SortMode = SortMode.ORIGINAL,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val defaultTopic: String = GENERAL_TOPIC,
    val autoNumberIds: Boolean = true
)

fun clampPassCount(n: Int): Int = n.coerceIn(MIN_PASSES, MAX_PASSES)
fun clampActivePass(pass: Int, passCount: Int): Int = pass.coerceIn(1, clampPassCount(passCount))
fun clampPageSize(size: Int): Int = if (size in ALLOWED_PAGE_SIZES) size else DEFAULT_PAGE_SIZE
