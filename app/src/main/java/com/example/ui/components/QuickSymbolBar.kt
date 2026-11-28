package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardTab
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.strings.LocalStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalEditorPalette

@Composable
fun QuickSymbolBar(
  symbols: List<String>,
  onInsertTab: () -> Unit,
  onInsertSymbol: (String) -> Unit,
  onStepCursor: (Int) -> Unit,
  onOpenCustomize: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current
  val scrollState = rememberScrollState()

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .background(palette.surface)
        .border(0.5.dp, palette.gutterText.copy(alpha = 0.2f))
        .padding(horizontal = 6.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f).horizontalScroll(scrollState),
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Tab Key
      SymbolKeyChip(
        onClick = onInsertTab,
        modifier = Modifier.testTag("symbol_tab"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.KeyboardTab,
          contentDescription = "Tab",
          tint = palette.accent,
          modifier = Modifier.size(16.dp),
        )
      }

      // Cursor Left / Right
      SymbolKeyChip(onClick = { onStepCursor(-1) }) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
          contentDescription = "Cursor Left",
          tint = palette.textPrimary,
          modifier = Modifier.size(18.dp),
        )
      }
      SymbolKeyChip(onClick = { onStepCursor(1) }) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
          contentDescription = "Cursor Right",
          tint = palette.textPrimary,
          modifier = Modifier.size(18.dp),
        )
      }

      symbols.forEachIndexed { idx, sym ->
        SymbolKeyChip(
          onClick = { onInsertSymbol(sym) },
          modifier = Modifier.testTag("quick_symbol_$idx"),
        ) {
          Text(
            text = sym,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = palette.textPrimary,
          )
        }
      }
    }

    SymbolKeyChip(
      onClick = onOpenCustomize,
      modifier = Modifier.padding(start = 4.dp).testTag("customize_symbols_btn"),
    ) {
      Icon(
        imageVector = Icons.Default.Tune,
        contentDescription = strings.customizeSymbolBar,
        tint = palette.textSecondary,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}

@Composable
private fun SymbolKeyChip(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val palette = LocalEditorPalette.current
  Box(
    modifier =
      modifier
        .heightIn(min = 36.dp)
        .clip(RoundedCornerShape(7.dp))
        .background(palette.surfaceVariant)
        .clickable(onClick = onClick)
        .padding(horizontal = 11.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    content()
  }
}
