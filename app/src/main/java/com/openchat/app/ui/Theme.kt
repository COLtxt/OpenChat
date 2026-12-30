package com.openchat.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private fun gray(v: Int) = Color(v, v, v)

private val Light = lightColorScheme(
    primary = Color.Black, onPrimary = Color.White,
    primaryContainer = Color.Black, onPrimaryContainer = Color.White,
    secondary = gray(60), onSecondary = Color.White,
    secondaryContainer = gray(225), onSecondaryContainer = Color.Black,
    tertiary = gray(80), onTertiary = Color.White,
    background = Color.White, onBackground = Color.Black,
    surface = Color.White, onSurface = Color.Black,
    surfaceVariant = gray(238), onSurfaceVariant = gray(90),
    surfaceTint = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = gray(248),
    surfaceContainer = gray(245), surfaceContainerHigh = gray(240), surfaceContainerHighest = gray(232),
    outline = gray(140), outlineVariant = gray(215),
    error = Color.Black, onError = Color.White,
    inverseSurface = gray(30), inverseOnSurface = Color.White, inversePrimary = Color.White,
)

private val Dark = darkColorScheme(
    primary = Color.White, onPrimary = Color.Black,
    primaryContainer = Color.White, onPrimaryContainer = Color.Black,
    secondary = gray(200), onSecondary = Color.Black,
    secondaryContainer = gray(55), onSecondaryContainer = Color.White,
    tertiary = gray(180), onTertiary = Color.Black,
    background = Color.Black, onBackground = Color.White,
    surface = Color.Black, onSurface = Color.White,
    surfaceVariant = gray(34), onSurfaceVariant = gray(170),
    surfaceTint = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = gray(12),
    surfaceContainer = gray(18), surfaceContainerHigh = gray(26), surfaceContainerHighest = gray(38),
    outline = gray(120), outlineVariant = gray(50),
    error = Color.White, onError = Color.Black,
    inverseSurface = gray(230), inverseOnSurface = Color.Black, inversePrimary = Color.Black,
)

@Composable
fun OpenchatTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
