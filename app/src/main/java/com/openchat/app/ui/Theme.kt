package com.openchat.app.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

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

/** first/second are used in light mode, the soft pair in dark mode. */
enum class AppColor(
    val label: String,
    val first: Color,
    val second: Color,
    val softFirst: Color,
    val softSecond: Color,
) {
    MONO("Black and white", Color.Black, gray(160), Color.White, gray(120)),
    RED_BLUE("Red and blue", Color(0xFFC62828), Color(0xFF1565C0), Color(0xFFFF8A80), Color(0xFF82B1FF)),
    PURPLE_ORANGE("Purple and orange", Color(0xFF6A1B9A), Color(0xFFD84315), Color(0xFFCE93D8), Color(0xFFFFAB40)),
    GREEN_TEAL("Green and teal", Color(0xFF2E7D32), Color(0xFF00796B), Color(0xFFA5D6A7), Color(0xFF80CBC4)),
    PINK_YELLOW("Pink and yellow", Color(0xFFAD1457), Color(0xFFF9A825), Color(0xFFF48FB1), Color(0xFFFFF176)),
    NAVY_SKY("Navy and sky", Color(0xFF1A237E), Color(0xFF0277BD), Color(0xFF9FA8DA), Color(0xFF81D4FA)),
}

/** The chosen color, saved on this phone. */
object ThemeSetting {
    var current by mutableStateOf(AppColor.MONO)
        private set

    fun load(context: Context) {
        val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("color", null)
        current = AppColor.entries.firstOrNull { it.name == saved } ?: AppColor.MONO
    }

    fun choose(context: Context, color: AppColor) {
        current = color
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putString("color", color.name).apply()
    }
}

private fun scheme(color: AppColor, dark: Boolean): ColorScheme {
    val base = if (dark) Dark else Light
    if (color == AppColor.MONO) return base
    val main = if (dark) color.softFirst else color.first
    val accent = if (dark) color.softSecond else color.second
    val tint = if (dark) lerp(Color.Black, accent, 0.3f) else lerp(Color.White, accent, 0.18f)
    fun on(c: Color) = if (c.luminance() > 0.3f) Color.Black else Color.White
    return base.copy(
        primary = main, onPrimary = on(main),
        primaryContainer = accent, onPrimaryContainer = on(accent),
        secondary = accent, onSecondary = on(accent),
        secondaryContainer = tint, onSecondaryContainer = base.onSurface,
        tertiary = accent, onTertiary = on(accent),
        surfaceVariant = tint,
        error = accent, onError = on(accent),
    )
}

@Composable
fun OpenchatTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme(ThemeSetting.current, isSystemInDarkTheme()), content = content)
}
