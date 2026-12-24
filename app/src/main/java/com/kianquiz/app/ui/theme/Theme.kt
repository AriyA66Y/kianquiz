package com.kianquiz.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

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
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(colorScheme = colorScheme, content = content)
}
