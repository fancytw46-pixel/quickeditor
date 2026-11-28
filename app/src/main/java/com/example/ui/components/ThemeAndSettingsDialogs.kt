package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.domain.model.AppLanguage
import com.example.domain.model.BuiltInThemes
import com.example.domain.model.EditorFont
import com.example.domain.model.EditorSettings
import com.example.domain.model.EditorThemePalette
import com.example.domain.model.IndentMode
import com.example.ui.strings.LocalStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalEditorPalette
import kotlin.math.roundToInt

@Composable
fun ThemePickerDialog(
  themes: List<EditorThemePalette>,
  activeThemeId: String,
  onSelectTheme: (String) -> Unit,
  onSaveCustomTheme: (EditorThemePalette) -> Unit,
  onDeleteCustomTheme: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val palette = LocalEditorPalette.current
  var showBuilder by remember { mutableStateOf(false) }

  if (showBuilder) {
    CustomThemeBuilderDialog(
      baseTheme = themes.firstOrNull { it.id == activeThemeId } ?: BuiltInThemes.VS_CODE_DARK,
      onSave = {
        onSaveCustomTheme(it)
        showBuilder = false
      },
      onDismiss = { showBuilder = false },
    )
    return
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(strings.themes)
        IconButton(onClick = { showBuilder = true }, modifier = Modifier.testTag("create_custom_theme_btn")) {
          Icon(Icons.Default.Add, contentDescription = strings.createCustomTheme)
        }
      }
    },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(themes, key = { it.id }) { theme ->
          val selected = theme.id == activeThemeId
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(theme.background)
                .border(
                  width = if (selected) 2.dp else 1.dp,
                  color = if (selected) theme.accent else theme.gutterText.copy(alpha = 0.35f),
                  shape = RoundedCornerShape(10.dp),
                )
                .clickable { onSelectTheme(theme.id) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              ColorDot(theme.accent)
              ColorDot(theme.keywordColor)
              ColorDot(theme.stringColor)
              ColorDot(theme.functionColor)
            }
            Spacer(Modifier.width(10.dp))
            Text(
              text = theme.name,
              color = theme.textPrimary,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.weight(1f),
            )
            if (theme.isCustom) {
              IconButton(
                onClick = { onDeleteCustomTheme(theme.id) },
                modifier = Modifier.size(28.dp),
              ) {
                Icon(
                  Icons.Default.Delete,
                  contentDescription = strings.delete,
                  tint = theme.keywordColor,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
            if (selected) {
              Icon(Icons.Default.Check, contentDescription = null, tint = theme.accent)
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { showBuilder = true }) {
        Text(strings.createCustomTheme)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(strings.close) }
    },
  )
}

@Composable
private fun ColorDot(color: Color) {
  Box(
    modifier = Modifier.size(12.dp).clip(CircleShape).background(color)
  )
}

@Composable
fun CustomThemeBuilderDialog(
  baseTheme: EditorThemePalette,
  onSave: (EditorThemePalette) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  var name by remember { mutableStateOf("My Custom Theme") }
  var isDark by remember { mutableStateOf(baseTheme.isDark) }
  var bgHex by remember { mutableStateOf(colorToHex(baseTheme.background)) }
  var surfaceHex by remember { mutableStateOf(colorToHex(baseTheme.surface)) }
  var textHex by remember { mutableStateOf(colorToHex(baseTheme.textPrimary)) }
  var accentHex by remember { mutableStateOf(colorToHex(baseTheme.accent)) }
  var keywordHex by remember { mutableStateOf(colorToHex(baseTheme.keywordColor)) }
  var stringHex by remember { mutableStateOf(colorToHex(baseTheme.stringColor)) }
  var commentHex by remember { mutableStateOf(colorToHex(baseTheme.commentColor)) }

  val bg = parseHexOrFallback(bgHex, baseTheme.background)
  val surface = parseHexOrFallback(surfaceHex, baseTheme.surface)
  val text = parseHexOrFallback(textHex, baseTheme.textPrimary)
  val accent = parseHexOrFallback(accentHex, baseTheme.accent)
  val keyword = parseHexOrFallback(keywordHex, baseTheme.keywordColor)
  val string = parseHexOrFallback(stringHex, baseTheme.stringColor)
  val comment = parseHexOrFallback(commentHex, baseTheme.commentColor)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.customThemeBuilder) },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          // Live Preview Card
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(bg)
                .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                .padding(10.dp)
          ) {
            Text("// Preview comment", color = comment, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
            Row {
              Text("fun ", color = keyword, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
              Text("hello", color = accent, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
              Text("() = ", color = text, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
              Text("\"QuickEditor\"", color = string, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
            }
          }
        }
        item {
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(strings.themeName) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        item {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(strings.darkTheme, modifier = Modifier.weight(1f))
            Switch(checked = isDark, onCheckedChange = { isDark = it })
          }
        }
        item { HexColorInputRow("Background", bgHex, bg) { bgHex = it } }
        item { HexColorInputRow("Surface", surfaceHex, surface) { surfaceHex = it } }
        item { HexColorInputRow("Text", textHex, text) { textHex = it } }
        item { HexColorInputRow("Accent", accentHex, accent) { accentHex = it } }
        item { HexColorInputRow("Keywords", keywordHex, keyword) { keywordHex = it } }
        item { HexColorInputRow("Strings", stringHex, string) { stringHex = it } }
        item { HexColorInputRow("Comments", commentHex, comment) { commentHex = it } }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            baseTheme.copy(
              id = "",
              name = name.trim().ifEmpty { "Custom Theme" },
              isDark = isDark,
              isCustom = true,
              background = bg,
              surface = surface,
              gutterBackground = bg,
              activeLineBackground = surface,
              textPrimary = text,
              accent = accent,
              keywordColor = keyword,
              stringColor = string,
              commentColor = comment,
              functionColor = accent,
              tagColor = keyword,
              operatorColor = accent,
            )
          )
        }
      ) {
        Text(strings.save)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
  )
}

@Composable
private fun HexColorInputRow(
  label: String,
  hex: String,
  previewColor: Color,
  onHexChange: (String) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(26.dp)
          .clip(CircleShape)
          .background(previewColor)
          .border(1.dp, Color.Gray, CircleShape)
    )
    OutlinedTextField(
      value = hex,
      onValueChange = onHexChange,
      label = { Text(label) },
      singleLine = true,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
fun SettingsDialog(
  settings: EditorSettings,
  onSetFont: (EditorFont) -> Unit,
  onSetFontSize: (Float) -> Unit,
  onSetIndentMode: (IndentMode) -> Unit,
  onToggleWordWrap: () -> Unit,
  onSetAutoClose: (Boolean) -> Unit,
  onSetAutoIndent: (Boolean) -> Unit,
  onSetShowInvisibles: (Boolean) -> Unit,
  onSetHighlightBrackets: (Boolean) -> Unit,
  onSetAppLanguage: (AppLanguage) -> Unit,
  onOpenAbout: () -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val palette = LocalEditorPalette.current

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.settings) },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Language Selector
        item {
          Text(strings.languageSetting, fontWeight = FontWeight.SemiBold, color = palette.accent, fontSize = 13.sp)
          Spacer(Modifier.height(4.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
              val selected = settings.appLanguage == lang
              OptionChip(
                text = lang.displayName,
                selected = selected,
                onClick = { onSetAppLanguage(lang) },
                modifier = Modifier.testTag("lang_${lang.code}"),
              )
            }
          }
        }

        // Programmer Font Selector
        item {
          Text(strings.fontFamily, fontWeight = FontWeight.SemiBold, color = palette.accent, fontSize = 13.sp)
          Spacer(Modifier.height(4.dp))
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EditorFont.entries.forEach { font ->
              val selected = settings.font == font
              OptionChip(
                text = font.displayName,
                selected = selected,
                onClick = { onSetFont(font) },
                modifier = Modifier.fillMaxWidth().testTag("font_${font.id}"),
              )
            }
          }
        }

        // Font Size
        item {
          Text(
            text = "${strings.fontSize}: ${settings.fontSizeSp.roundToInt()} sp",
            fontWeight = FontWeight.SemiBold,
            color = palette.accent,
            fontSize = 13.sp,
          )
          Slider(
            value = settings.fontSizeSp,
            onValueChange = onSetFontSize,
            valueRange = 10f..32f,
          )
        }

        // Tab Size / Indent Mode
        item {
          Text(strings.tabSize, fontWeight = FontWeight.SemiBold, color = palette.accent, fontSize = 13.sp)
          Spacer(Modifier.height(4.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IndentMode.entries.forEach { mode ->
              OptionChip(
                text = mode.label,
                selected = settings.indentMode == mode,
                onClick = { onSetIndentMode(mode) },
              )
            }
          }
        }

        item { HorizontalDivider(color = palette.gutterText.copy(alpha = 0.2f)) }
        item { SettingSwitchRow(strings.wordWrap, settings.wordWrap) { onToggleWordWrap() } }
        item { SettingSwitchRow(strings.autoCloseBrackets, settings.autoClosePairs, onSetAutoClose) }
        item { SettingSwitchRow(strings.autoIndent, settings.autoIndent, onSetAutoIndent) }
        item { SettingSwitchRow(strings.showInvisibles, settings.showInvisibles, onSetShowInvisibles) }
        item { SettingSwitchRow(strings.highlightBrackets, settings.highlightMatchingBrackets, onSetHighlightBrackets) }

        item {
          HorizontalDivider(color = palette.gutterText.copy(alpha = 0.2f))
          TextButton(
            onClick = {
              onDismiss()
              onOpenAbout()
            },
            modifier = Modifier.fillMaxWidth().testTag("open_about_from_settings"),
          ) {
            Text("${strings.about} (${strings.versionLabel}: ${BuildConfig.VERSION_NAME})")
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss) { Text(strings.close) }
    },
  )
}

@Composable
private fun OptionChip(
  text: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  Text(
    text = text,
    fontSize = 12.5.sp,
    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
    color = if (selected) palette.accent else palette.textPrimary,
    modifier =
      modifier
        .clip(RoundedCornerShape(8.dp))
        .background(if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceVariant)
        .border(
          1.dp,
          if (selected) palette.accent else palette.gutterText.copy(alpha = 0.25f),
          RoundedCornerShape(8.dp),
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 7.dp),
  )
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
fun AboutVersionDialog(onDismiss: () -> Unit) {
  val strings = LocalStrings.current
  val palette = LocalEditorPalette.current

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.about) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = strings.appName,
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          color = palette.accent,
        )
        HorizontalDivider(color = palette.gutterText.copy(alpha = 0.2f))
        InfoLine(strings.versionLabel, BuildConfig.VERSION_NAME)
        InfoLine(strings.buildLabel, BuildConfig.VERSION_CODE.toString())
        InfoLine(strings.packageLabel, BuildConfig.APPLICATION_ID)
      }
    },
    confirmButton = {
      Button(onClick = onDismiss, modifier = Modifier.testTag("about_close_btn")) {
        Text(strings.ok)
      }
    },
  )
}

@Composable
private fun InfoLine(label: String, value: String) {
  val palette = LocalEditorPalette.current
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, color = palette.textSecondary, fontSize = 13.sp)
    Text(
      value,
      fontWeight = FontWeight.SemiBold,
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = 13.sp,
      color = palette.textPrimary,
    )
  }
}

private fun colorToHex(color: Color): String {
  val r = (color.red * 255).roundToInt().coerceIn(0, 255)
  val g = (color.green * 255).roundToInt().coerceIn(0, 255)
  val b = (color.blue * 255).roundToInt().coerceIn(0, 255)
  return String.format("#%02X%02X%02X", r, g, b)
}

private fun parseHexOrFallback(hex: String, fallback: Color): Color {
  val clean = hex.trim().removePrefix("#")
  if (clean.length != 6) return fallback
  return try {
    Color(clean.toLong(16) or 0xFF000000L)
  } catch (_: Exception) {
    fallback
  }
}
