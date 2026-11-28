package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.SearchOptions
import com.example.ui.strings.LocalStrings
import com.example.ui.theme.LocalEditorPalette

@Composable
fun FindReplaceBar(
  options: SearchOptions,
  matchCount: Int,
  regexError: String?,
  isReadOnly: Boolean,
  onOptionsChange: (SearchOptions) -> Unit,
  onPrevMatch: () -> Unit,
  onNextMatch: () -> Unit,
  onReplace: () -> Unit,
  onReplaceAll: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .background(palette.surface)
        .border(0.5.dp, palette.gutterText.copy(alpha = 0.25f))
        .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      CompactSearchInput(
        value = options.query,
        onValueChange = { onOptionsChange(options.copy(query = it, activeMatchIndex = 0)) },
        placeholder = strings.findPlaceholder,
        modifier = Modifier.weight(1f).testTag("find_input"),
      )

      Text(
        text =
          if (regexError != null) "!"
          else if (options.query.isEmpty()) ""
          else if (matchCount == 0) "0/0"
          else "${options.activeMatchIndex + 1}/$matchCount",
        color = if (regexError != null) MaterialTheme.colorScheme.error else palette.textSecondary,
        fontSize = 11.5.sp,
      )

      IconButton(onClick = onPrevMatch, modifier = Modifier.size(32.dp).testTag("find_prev")) {
        Icon(
          Icons.Default.KeyboardArrowUp,
          contentDescription = "Previous match",
          tint = palette.textPrimary,
        )
      }
      IconButton(onClick = onNextMatch, modifier = Modifier.size(32.dp).testTag("find_next")) {
        Icon(
          Icons.Default.KeyboardArrowDown,
          contentDescription = "Next match",
          tint = palette.textPrimary,
        )
      }
      IconButton(onClick = onClose, modifier = Modifier.size(32.dp).testTag("find_close")) {
        Icon(Icons.Default.Close, contentDescription = strings.close, tint = palette.textSecondary)
      }
    }

    if (regexError != null) {
      Text(
        text = "${strings.invalidRegex}: $regexError",
        color = MaterialTheme.colorScheme.error,
        fontSize = 11.sp,
      )
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      CompactSearchInput(
        value = options.replacement,
        onValueChange = { onOptionsChange(options.copy(replacement = it)) },
        placeholder = strings.replacePlaceholder,
        modifier = Modifier.weight(1f).testTag("replace_input"),
      )

      FilterToggleChip(
        label = "Aa",
        selected = options.caseSensitive,
        onClick = { onOptionsChange(options.copy(caseSensitive = !options.caseSensitive)) },
        modifier = Modifier.testTag("find_case_toggle"),
      )
      FilterToggleChip(
        label = "\\b",
        selected = options.wholeWord,
        onClick = { onOptionsChange(options.copy(wholeWord = !options.wholeWord)) },
        modifier = Modifier.testTag("find_word_toggle"),
      )
      FilterToggleChip(
        label = ".*",
        selected = options.useRegex,
        onClick = { onOptionsChange(options.copy(useRegex = !options.useRegex)) },
        modifier = Modifier.testTag("find_regex_toggle"),
      )

      if (!isReadOnly) {
        ActionMiniButton(
          label = strings.replace,
          onClick = onReplace,
          modifier = Modifier.testTag("replace_one_btn"),
        )
        ActionMiniButton(
          label = strings.replaceAll,
          onClick = onReplaceAll,
          modifier = Modifier.testTag("replace_all_btn"),
        )
      }
    }
  }
}

@Composable
private fun CompactSearchInput(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  BasicTextField(
    value = value,
    onValueChange = onValueChange,
    singleLine = true,
    textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
    cursorBrush = SolidColor(palette.accent),
    modifier =
      modifier
        .clip(RoundedCornerShape(8.dp))
        .background(palette.background)
        .border(1.dp, palette.gutterText.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
        .padding(horizontal = 10.dp, vertical = 7.dp),
    decorationBox = { inner ->
      if (value.isEmpty()) {
        Text(text = placeholder, color = palette.textSecondary, fontSize = 13.sp)
      }
      inner()
    },
  )
}

@Composable
private fun FilterToggleChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  Text(
    text = label,
    fontSize = 11.5.sp,
    fontWeight = FontWeight.SemiBold,
    color = if (selected) palette.accent else palette.textSecondary,
    modifier =
      modifier
        .clip(RoundedCornerShape(6.dp))
        .background(if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceVariant)
        .border(
          1.dp,
          if (selected) palette.accent else palette.gutterText.copy(alpha = 0.2f),
          RoundedCornerShape(6.dp),
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 7.dp, vertical = 5.dp),
  )
}

@Composable
private fun ActionMiniButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  Spacer(Modifier.width(1.dp))
  Text(
    text = label,
    fontSize = 11.5.sp,
    fontWeight = FontWeight.SemiBold,
    color = palette.accent,
    modifier =
      modifier
        .clip(RoundedCornerShape(6.dp))
        .background(palette.accent.copy(alpha = 0.14f))
        .clickable(onClick = onClick)
        .padding(horizontal = 8.dp, vertical = 5.dp),
  )
}
