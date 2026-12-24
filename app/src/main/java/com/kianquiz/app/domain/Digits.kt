package com.kianquiz.app.domain

/** Persian/Arabic digit helpers. JSON/numeric values stay machine-readable; display uses Persian digits. */
object Digits {
    private val FA = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun toFa(value: Any?): String {
        val s = value?.toString() ?: return ""
        val sb = StringBuilder(s.length)
        for (ch in s) {
            if (ch in '0'..'9') sb.append(FA[ch - '0']) else sb.append(ch)
        }
        return sb.toString()
    }

    /** Converts Persian and Arabic-Indic digits to ASCII digits. */
    fun normalize(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(
                when (ch) {
                    in '۰'..'۹' -> '0' + (ch - '۰')
                    in '٠'..'٩' -> '0' + (ch - '٠')
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    /** Removes bidi/zero-width/format characters that break search and mixed-script layout. */
    fun stripInvisible(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val code = ch.code
            when {
                ch == '\r' -> {}
                code == 0x200E || code == 0x200F -> {}
                code in 0x202A..0x202E -> {}
                code in 0x2066..0x2069 -> {}
                code == 0xFE0E || code == 0xFE0F -> {}
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace("\r\n", "\n")
    }

    /** Parses an integer-looking string (Persian/Arabic digits allowed). Returns null for fractions, blanks or booleans. */
    fun parseIntLoose(raw: String?): Int? {
        if (raw == null) return null
        val s = normalize(raw).trim()
        if (s.isEmpty() || !Regex("""^-?\d+$""").matches(s)) return null
        return s.toIntOrNull()
    }

    fun formatClock(remainingMs: Long): String {
        val totalSec = (remainingMs.coerceAtLeast(0) / 1000).coerceAtLeast(0)
        val hrs = totalSec / 3600
        val mins = (totalSec % 3600) / 60
        val secs = totalSec % 60
        val pad = { n: Long -> n.toString().padStart(2, '0') }
        val str = if (hrs > 0) "${pad(hrs)}:${pad(mins)}:${pad(secs)}" else "${pad(mins)}:${pad(secs)}"
        return toFa(str)
    }
}
