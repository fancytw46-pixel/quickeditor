package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.domain.model.BuiltInThemes
import com.example.domain.model.EditorThemePalette

val LocalEditorPalette = staticCompositionLocalOf { BuiltInThemes.VS_CODE_DARK }

@Composable
fun QuickEditorTheme(
  palette: EditorThemePalette = BuiltInThemes.VS_CODE_DARK,
  content: @Composable () -> Unit,
) {
  val onAccent = if (palette.accent.luminance() > 0.5f) Color(0xFF0F172A) else Color.White
  val colorScheme =
    if (palette.isDark) {
      darkColorScheme(
        primary = palette.accent,
        onPrimary = onAccent,
        primaryContainer = palette.accent.copy(alpha = 0.22f),
        onPrimaryContainer = palette.textPrimary,
        secondary = palette.typeColor,
        onSecondary = Color(0xFF0F172A),
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceVariant,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.gutterText.copy(alpha = 0.45f),
        outlineVariant = palette.gutterText.copy(alpha = 0.22f),
      )
    } else {
      lightColorScheme(
        primary = palette.accent,
        onPrimary = onAccent,
        primaryContainer = palette.accent.copy(alpha = 0.16f),
        onPrimaryContainer = palette.textPrimary,
        secondary = palette.typeColor,
        onSecondary = Color.White,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceVariant,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.gutterText.copy(alpha = 0.5f),
        outlineVariant = palette.gutterText.copy(alpha = 0.25f),
      )
    }

  CompositionLocalProvider(LocalEditorPalette provides palette) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content,
    )
  }
}
