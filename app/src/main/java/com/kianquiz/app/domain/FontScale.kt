package com.kianquiz.app.domain

/** User-selectable reading font scale, stored as a percentage in profile settings. */
object FontScale {
    const val DEFAULT = 100
    const val MIN = 85
    const val MAX = 200
    val OPTIONS = listOf(85, 100, 115, 130, 150)

    fun clamp(percent: Int): Int = percent.coerceIn(MIN, MAX)

    fun factor(percent: Int): Float = clamp(percent) / 100f

    fun label(percent: Int): String = when (clamp(percent)) {
        MIN -> "کوچک"
        100 -> "عادی"
        115 -> "بزرگ"
        130 -> "خیلی بزرگ"
        150 -> "بزرگ‌ترین"
        else -> "${Digits.toFa(clamp(percent))}٪"
    }
}
