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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SnippetFolder
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.domain.model.CodeLanguage
import com.example.ui.strings.LocalStrings
import com.example.ui.theme.LocalEditorPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorToolsSheet(
  activeFileTitle: String,
  activeThemeName: String,
  isReadOnly: Boolean,
  wordWrap: Boolean,
  showInvisibles: Boolean,
  language: CodeLanguage,
  onDismiss: () -> Unit,
  onOpenFile: () -> Unit,
  onSaveAs: () -> Unit,
  onDuplicate: () -> Unit,
  onRename: () -> Unit,
  onLivePreview: () -> Unit,
  onToggleComment: () -> Unit,
  onFormatJsonPretty: () -> Unit,
  onMinifyJson: () -> Unit,
  onFormatXmlHtml: () -> Unit,
  onOpenLineTools: () -> Unit,
  onExpandAllFolds: () -> Unit,
  onCollapseAllFolds: () -> Unit,
  onGoToLine: () -> Unit,
  onSnippets: () -> Unit,
  onColorPicker: () -> Unit,
  onStats: () -> Unit,
  onToggleReadOnly: () -> Unit,
  onToggleFocusMode: () -> Unit,
  onToggleWordWrap: () -> Unit,
  onToggleInvisibles: () -> Unit,
  onOpenThemes: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenAbout: () -> Unit,
) {
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.surface,
    contentColor = palette.textPrimary,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)
    ) {
      // Sheet Header
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = activeFileTitle,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${language.displayName} • ${activeThemeName}",
            fontSize = 12.sp,
            color = palette.textSecondary,
          )
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = palette.accent.copy(alpha = 0.16f),
          modifier = Modifier.clickable { onDismiss(); onOpenAbout() },
        ) {
          Text(
            text = "v.${BuildConfig.VERSION_NAME}",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.accent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      // Quick Action Tiles Row
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        QuickTile(
          icon = Icons.Default.FolderOpen,
          label = strings.openFile,
          onClick = { onDismiss(); onOpenFile() },
          modifier = Modifier.weight(1f).testTag("sheet_open_file"),
        )
        QuickTile(
          icon = Icons.Default.SaveAs,
          label = strings.saveAs,
          onClick = { onDismiss(); onSaveAs() },
          modifier = Modifier.weight(1f).testTag("sheet_save_as"),
        )
        QuickTile(
          icon = Icons.Default.PlayArrow,
          label = strings.preview,
          accent = true,
          onClick = { onDismiss(); onLivePreview() },
          modifier = Modifier.weight(1f).testTag("sheet_preview"),
        )
        QuickTile(
          icon = Icons.Default.Palette,
          label = strings.themes,
          onClick = { onDismiss(); onOpenThemes() },
          modifier = Modifier.weight(1f).testTag("sheet_themes"),
        )
      }

      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        item { SectionHeader("FILE") }
        item {
          ToolRow(
            icon = Icons.Default.ContentCopy,
            title = strings.duplicateFile,
            onClick = { onDismiss(); onDuplicate() },
          )
        }
        item {
          ToolRow(
            icon = Icons.Default.DriveFileRenameOutline,
            title = strings.rename,
            onClick = { onDismiss(); onRename() },
          )
        }

        item { SectionHeader("CODE & FORMATTING") }
        item {
          ToolRow(
            icon = Icons.Default.Code,
            title = strings.toggleComment,
            onClick = { onDismiss(); onToggleComment() },
          )
        }
        item {
          ToolRow(
            icon = Icons.Default.Transform,
            title = strings.lineActions,
            trailingChevron = true,
            onClick = { onDismiss(); onOpenLineTools() },
          )
        }
        if (language == CodeLanguage.JSON || language == CodeLanguage.PLAIN_TEXT) {
          item {
            ToolRow(
              icon = Icons.Default.DataObject,
              title = strings.formatJsonPretty,
              onClick = { onDismiss(); onFormatJsonPretty() },
            )
          }
          item {
            ToolRow(
              icon = Icons.Default.Compress,
              title = strings.minifyJson,
              onClick = { onDismiss(); onMinifyJson() },
            )
          }
        }
        if (language == CodeLanguage.XML || language == CodeLanguage.HTML || language == CodeLanguage.PLAIN_TEXT) {
          item {
            ToolRow(
              icon = Icons.AutoMirrored.Filled.FormatAlignLeft,
              title = strings.formatXmlHtml,
              onClick = { onDismiss(); onFormatXmlHtml() },
            )
          }
        }
        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CompactChipAction(
              icon = Icons.Default.UnfoldLess,
              label = strings.collapseAllFolds,
              onClick = { onDismiss(); onCollapseAllFolds() },
              modifier = Modifier.weight(1f),
            )
            CompactChipAction(
              icon = Icons.Default.UnfoldMore,
              label = strings.expandAllFolds,
              onClick = { onDismiss(); onExpandAllFolds() },
              modifier = Modifier.weight(1f),
            )
          }
        }

        item { SectionHeader("TOOLS") }
        item {
          ToolRow(
            icon = Icons.Default.MyLocation,
            title = strings.goToLine,
            onClick = { onDismiss(); onGoToLine() },
          )
        }
        item {
          ToolRow(
            icon = Icons.Default.SnippetFolder,
            title = strings.snippets,
            trailingChevron = true,
            onClick = { onDismiss(); onSnippets() },
          )
        }
        item {
          ToolRow(
            icon = Icons.Default.Colorize,
            title = strings.colorPicker,
            trailingChevron = true,
            onClick = { onDismiss(); onColorPicker() },
          )
        }
        item {
          ToolRow(
            icon = Icons.Default.BarChart,
            title = strings.statistics,
            trailingChevron = true,
            onClick = { onDismiss(); onStats() },
          )
        }

        item { SectionHeader("VIEW & PREFERENCES") }
        item {
          ToolSwitchRow(
            icon = Icons.Default.Lock,
            title = strings.readOnlyMode,
            checked = isReadOnly,
            onCheckedChange = { onToggleReadOnly() },
          )
        }
        item {
          ToolSwitchRow(
            icon = Icons.AutoMirrored.Filled.WrapText,
            title = strings.wordWrap,
            checked = wordWrap,
            onCheckedChange = { onToggleWordWrap() },
          )
        }
        item {
          ToolSwitchRow(
            icon = Icons.Default.Visibility,
            title = strings.showInvisibles,
            checked = showInvisibles,
            onCheckedChange = { onToggleInvisibles() },
          )
        }
        item {
          ToolRow(
            icon = Icons.Default.Fullscreen,
            title = strings.focusMode,
            onClick = { onDismiss(); onToggleFocusMode() },
          )
        }
        item {
          ToolRow(
            icon = Icons.Default.Settings,
            title = strings.settings,
            subtitle = strings.languageSetting,
            trailingChevron = true,
            onClick = { onDismiss(); onOpenSettings() },
            modifier = Modifier.testTag("sheet_settings"),
          )
        }
        item {
          ToolRow(
            icon = Icons.Default.Info,
            title = strings.about,
            subtitle = "${strings.versionLabel}: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            onClick = { onDismiss(); onOpenAbout() },
            modifier = Modifier.testTag("sheet_about"),
          )
        }
      }
    }
  }
}

@Composable
private fun QuickTile(
  icon: ImageVector,
  label: String,
  accent: Boolean = false,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  val bg = if (accent) palette.accent.copy(alpha = 0.16f) else palette.surfaceVariant
  val border = if (accent) palette.accent.copy(alpha = 0.5f) else palette.gutterText.copy(alpha = 0.2f)
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(12.dp))
        .background(bg)
        .border(1.dp, border, RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .padding(vertical = 10.dp, horizontal = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (accent) palette.accent else palette.textPrimary,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = label,
      fontSize = 11.sp,
      fontWeight = FontWeight.Medium,
      color = if (accent) palette.accent else palette.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun SectionHeader(title: String) {
  val palette = LocalEditorPalette.current
  Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
    HorizontalDivider(color = palette.gutterText.copy(alpha = 0.16f))
    Spacer(Modifier.height(8.dp))
    Text(
      text = title,
      fontSize = 11.sp,
      fontWeight = FontWeight.Bold,
      letterSpacing = 0.8.sp,
      color = palette.accent,
    )
  }
}

@Composable
private fun ToolRow(
  icon: ImageVector,
  title: String,
  subtitle: String? = null,
  trailingChevron: Boolean = false,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = palette.textSecondary,
      modifier = Modifier.size(20.dp),
    )
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, fontSize = 14.sp, color = palette.textPrimary)
      if (subtitle != null) {
        Text(text = subtitle, fontSize = 11.5.sp, color = palette.textSecondary)
      }
    }
    if (trailingChevron) {
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = palette.gutterText,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun ToolSwitchRow(
  icon: ImageVector,
  title: String,
  checked: Boolean,
  onCheckedChange: () -> Unit,
) {
  val palette = LocalEditorPalette.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onCheckedChange)
        .padding(horizontal = 10.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (checked) palette.accent else palette.textSecondary,
      modifier = Modifier.size(20.dp),
    )
    Spacer(Modifier.width(12.dp))
    Text(
      text = title,
      fontSize = 14.sp,
      color = palette.textPrimary,
      modifier = Modifier.weight(1f),
    )
    Switch(checked = checked, onCheckedChange = { onCheckedChange() })
  }
}

@Composable
private fun CompactChipAction(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(palette.surfaceVariant.copy(alpha = 0.7f))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(icon, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
    Spacer(Modifier.width(6.dp))
    Text(
      text = label,
      fontSize = 12.sp,
      color = palette.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
