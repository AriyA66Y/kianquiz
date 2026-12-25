package com.kianquiz.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

private val BrandTeal = Color(0xFF0F5C57)
private val BrandTealLight = Color(0xFF7FD1C7)

private val LightColors = lightColorScheme(
    primary = BrandTeal,
    secondary = Color(0xFF3C6F69),
    tertiary = Color(0xFF7A5B2E)
)

private val DarkColors = darkColorScheme(
    primary = BrandTealLight,
    secondary = Color(0xFFA5C9C4),
    tertiary = Color(0xFFE0C38A)
)

@Composable
fun KianQuizTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val typography = remember(fontScale) { Typography().scaled(fontScale) }
    MaterialTheme(colorScheme = colorScheme, typography = typography, content = content)
}

/** Scales every typography style (font size and line height) by [factor]. */
fun Typography.scaled(factor: Float): Typography {
    if (factor == 1f) return this
    return copy(
        displayLarge = displayLarge.scaled(factor),
        displayMedium = displayMedium.scaled(factor),
        displaySmall = displaySmall.scaled(factor),
        headlineLarge = headlineLarge.scaled(factor),
        headlineMedium = headlineMedium.scaled(factor),
        headlineSmall = headlineSmall.scaled(factor),
        titleLarge = titleLarge.scaled(factor),
        titleMedium = titleMedium.scaled(factor),
        titleSmall = titleSmall.scaled(factor),
        bodyLarge = bodyLarge.scaled(factor),
        bodyMedium = bodyMedium.scaled(factor),
        bodySmall = bodySmall.scaled(factor),
        labelLarge = labelLarge.scaled(factor),
        labelMedium = labelMedium.scaled(factor),
        labelSmall = labelSmall.scaled(factor)
    )
}

private fun TextStyle.scaled(factor: Float): TextStyle = copy(
    fontSize = if (fontSize.isSp) fontSize * factor else fontSize,
    lineHeight = if (lineHeight.isSp) lineHeight * factor else lineHeight
)

private const val QUESTION_SCALE = 1.2f
private const val OPTION_SCALE = 1.1f
private const val EXPLANATION_SCALE = 1.15f

/**
 * Reading text styles for question stems, answer options and explanations.
 * They derive from the already-scaled Material typography, so they follow the user's font-size setting.
 * At 100% these are about 19sp (question), 17.6sp (option) and 16sp (explanation).
 */
object KianQuizType {
    val question: TextStyle
        @Composable get() {
            val base = MaterialTheme.typography.bodyLarge
            return base.copy(
                fontSize = base.fontSize * QUESTION_SCALE,
                lineHeight = base.lineHeight * QUESTION_SCALE,
                fontWeight = FontWeight.SemiBold
            )
        }

    val option: TextStyle
        @Composable get() {
            val base = MaterialTheme.typography.bodyLarge
            return base.copy(
                fontSize = base.fontSize * OPTION_SCALE,
                lineHeight = base.lineHeight * OPTION_SCALE
            )
        }

    val explanation: TextStyle
        @Composable get() {
            val base = MaterialTheme.typography.bodyMedium
            return base.copy(
                fontSize = base.fontSize * EXPLANATION_SCALE,
                lineHeight = base.lineHeight * EXPLANATION_SCALE
            )
        }
}
