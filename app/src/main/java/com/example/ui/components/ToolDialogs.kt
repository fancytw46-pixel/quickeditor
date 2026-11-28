package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SnippetEntity
import com.example.domain.model.CodeLanguage
import com.example.domain.model.ColorOccurrence
import com.example.domain.model.EditorSettings
import com.example.domain.model.EditorStats
import com.example.domain.model.LineEnding
import com.example.domain.model.TextEncoding
import com.example.ui.strings.LocalStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalEditorPalette
import com.example.ui.viewmodel.ZipBrowserState
import kotlin.math.roundToInt

@Composable
fun GoToLineDialog(
  totalLines: Int,
  onDismiss: () -> Unit,
  onJump: (Int) -> Unit,
) {
  val strings = LocalStrings.current
  var input by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.goToLine) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("1 – $totalLines", fontSize = 12.5.sp)
        OutlinedTextField(
          value = input,
          onValueChange = { ch -> input = ch.filter { it.isDigit() } },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          label = { Text(strings.lineNumberLabel) },
          modifier = Modifier.fillMaxWidth().testTag("goto_line_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val line = input.toIntOrNull()?.coerceIn(1, totalLines) ?: 1
          onJump(line)
          onDismiss()
        },
        modifier = Modifier.testTag("goto_line_confirm"),
      ) {
        Text(strings.jump)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
  )
}

@Composable
fun StatisticsDialog(
  stats: EditorStats,
  encoding: TextEncoding,
  lineEnding: LineEnding,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val palette = LocalEditorPalette.current

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.statistics) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatRow(strings.lines, stats.lines.toString())
        StatRow(strings.codeLines, stats.codeLines.toString())
        StatRow(strings.blankLines, stats.blankLines.toString())
        StatRow(strings.words, stats.words.toString())
        StatRow(strings.characters, stats.charsWithSpaces.toString())
        StatRow(strings.charsNoSpaces, stats.charsWithoutSpaces.toString())
        StatRow(strings.paragraphs, stats.paragraphs.toString())
        StatRow(strings.fileSize, "${stats.byteCount} B (${encoding.displayName}, ${lineEnding.label})")
        HorizontalDivider(color = palette.gutterText.copy(alpha = 0.25f))
        StatRow(strings.readingTime, stats.readingTimeText, accent = true)
      }
    },
    confirmButton = {
      Button(onClick = onDismiss, modifier = Modifier.testTag("stats_close_btn")) {
        Text(strings.close)
      }
    },
  )
}

@Composable
private fun StatRow(label: String, value: String, accent: Boolean = false) {
  val palette = LocalEditorPalette.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(text = label, fontSize = 13.sp, color = palette.textSecondary)
    Text(
      text = value,
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      color = if (accent) palette.accent else palette.textPrimary,
    )
  }
}

@Composable
fun SnippetsDialog(
  snippets: List<SnippetEntity>,
  activeLanguage: CodeLanguage,
  onInsertSnippet: (SnippetEntity) -> Unit,
  onSaveSnippet: (id: String?, title: String, languageId: String, body: String) -> Unit,
  onDeleteSnippet: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val palette = LocalEditorPalette.current
  var editing by remember { mutableStateOf<SnippetEntity?>(null) }
  var creating by remember { mutableStateOf(false) }

  if (creating || editing != null) {
    val target = editing
    var title by remember(target) { mutableStateOf(target?.title ?: "") }
    var langId by remember(target) { mutableStateOf(target?.languageId ?: activeLanguage.id) }
    var body by remember(target) { mutableStateOf(target?.body ?: "") }

    AlertDialog(
      onDismissRequest = {
        creating = false
        editing = null
      },
      title = { Text(if (target == null) strings.addSnippet else strings.editSnippet) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(strings.snippetTitle) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = langId,
            onValueChange = { langId = it },
            label = { Text(strings.snippetLanguage) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = body,
            onValueChange = { body = it },
            label = { Text(strings.snippetBody) },
            minLines = 4,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (title.isNotBlank() && body.isNotBlank()) {
              onSaveSnippet(target?.id, title, langId, body)
              creating = false
              editing = null
            }
          }
        ) {
          Text(strings.save)
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            creating = false
            editing = null
          }
        ) {
          Text(strings.cancel)
        }
      },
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
        Text(strings.snippets)
        IconButton(onClick = { creating = true }, modifier = Modifier.testTag("add_snippet_btn")) {
          Icon(Icons.Default.Add, contentDescription = strings.addSnippet)
        }
      }
    },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
        items(snippets, key = { it.id }) { snippet ->
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                  onInsertSnippet(snippet)
                  onDismiss()
                }
                .padding(vertical = 8.dp, horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(snippet.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
              Text(
                snippet.languageId.uppercase(),
                fontSize = 11.sp,
                color = palette.accent,
              )
            }
            if (!snippet.isBuiltIn) {
              IconButton(onClick = { editing = snippet }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Edit, contentDescription = strings.editSnippet, modifier = Modifier.size(16.dp))
              }
              IconButton(onClick = { onDeleteSnippet(snippet.id) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Delete, contentDescription = strings.delete, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(strings.close) } },
  )
}

@Composable
fun ColorPickerAndPaletteDialog(
  detectedColors: List<ColorOccurrence>,
  onInsertOrReplaceColor: (String, ColorOccurrence?) -> Unit,
  onJumpToColor: (ColorOccurrence) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val palette = LocalEditorPalette.current

  var selectedOccurrence by remember { mutableStateOf<ColorOccurrence?>(null) }
  var r by remember { mutableFloatStateOf(56f) }
  var g by remember { mutableFloatStateOf(189f) }
  var b by remember { mutableFloatStateOf(248f) }

  val currentColor = Color(r.roundToInt(), g.roundToInt(), b.roundToInt())
  val hexString =
    String.format(
      "#%02X%02X%02X",
      r.roundToInt().coerceIn(0, 255),
      g.roundToInt().coerceIn(0, 255),
      b.roundToInt().coerceIn(0, 255),
    )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.colorPicker) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Box(
            modifier =
              Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(currentColor)
                .border(1.dp, palette.gutterText, RoundedCornerShape(10.dp))
          )
          Text(
            text = hexString,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        ColorChannelSlider("R", r, Color.Red) { r = it }
        ColorChannelSlider("G", g, Color.Green) { g = it }
        ColorChannelSlider("B", b, Color.Blue) { b = it }

        if (detectedColors.isNotEmpty()) {
          HorizontalDivider(color = palette.gutterText.copy(alpha = 0.2f))
          Text(strings.detectedColors, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
          LazyColumn(modifier = Modifier.heightIn(max = 130.dp)) {
            items(detectedColors) { occ ->
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clickable {
                      selectedOccurrence = occ
                      val argb = occ.color.toArgb()
                      r = ((argb shr 16) and 0xFF).toFloat()
                      g = ((argb shr 8) and 0xFF).toFloat()
                      b = (argb and 0xFF).toFloat()
                      onJumpToColor(occ)
                    }
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(18.dp)
                      .clip(CircleShape)
                      .background(occ.color)
                      .border(1.dp, palette.gutterText, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(occ.hexText, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                Text("L${occ.lineNumber}", fontSize = 11.sp, color = palette.textSecondary)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onInsertOrReplaceColor(hexString, selectedOccurrence)
          onDismiss()
        }
      ) {
        Text(if (selectedOccurrence != null) strings.replaceColor else strings.insertColor)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
  )
}

@Composable
private fun ColorChannelSlider(label: String, value: Float, color: Color, onChange: (Float) -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(label, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.width(20.dp))
    Slider(
      value = value,
      onValueChange = onChange,
      valueRange = 0f..255f,
      modifier = Modifier.weight(1f),
    )
    Text(value.roundToInt().toString(), fontSize = 12.sp, modifier = Modifier.width(30.dp))
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizeSymbolBarDialog(
  currentSymbols: List<String>,
  onSave: (List<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val palette = LocalEditorPalette.current
  val items = remember { mutableStateListOf<String>().apply { addAll(currentSymbols) } }
  var newSymbol by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.customizeSymbolBar) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items.forEachIndexed { idx, sym ->
            Row(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(palette.surfaceVariant)
                  .padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(sym, fontFamily = JetBrainsMonoFontFamily, fontSize = 13.5.sp)
              Spacer(Modifier.width(4.dp))
              Icon(
                Icons.Default.Close,
                contentDescription = strings.delete,
                modifier = Modifier.size(14.dp).clickable { items.removeAt(idx) },
              )
            }
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = newSymbol,
            onValueChange = { newSymbol = it },
            label = { Text(strings.addSymbol) },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = {
              val s = newSymbol.trim()
              if (s.isNotEmpty() && s !in items) {
                items.add(s)
                newSymbol = ""
              }
            }
          ) {
            Text("+")
          }
        }

        OutlinedButton(
          onClick = {
            items.clear()
            items.addAll(EditorSettings.DEFAULT_QUICK_SYMBOLS)
          }
        ) {
          Text(strings.resetDefaults)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(items.toList())
          onDismiss()
        }
      ) {
        Text(strings.save)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
  )
}

@Composable
fun EncodingAndLanguageDialog(
  currentLanguage: CodeLanguage,
  currentEncoding: TextEncoding,
  currentLineEnding: LineEnding,
  hasFileBacking: Boolean,
  onSelectLanguage: (CodeLanguage) -> Unit,
  onSelectEncoding: (TextEncoding, Boolean) -> Unit,
  onSelectLineEnding: (LineEnding) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val palette = LocalEditorPalette.current
  var reloadFromDisk by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${strings.syntaxLanguage} • ${strings.encoding}") },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          Text(strings.encoding, fontWeight = FontWeight.SemiBold, color = palette.accent, fontSize = 13.sp)
          if (hasFileBacking) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("Reload file bytes when changing encoding", fontSize = 11.5.sp, modifier = Modifier.weight(1f))
              Switch(checked = reloadFromDisk, onCheckedChange = { reloadFromDisk = it })
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextEncoding.entries.forEach { enc ->
              val selected = enc == currentEncoding
              Text(
                text = enc.displayName,
                fontSize = 12.sp,
                color = if (selected) palette.accent else palette.textPrimary,
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceVariant)
                    .clickable { onSelectEncoding(enc, reloadFromDisk) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }

        item {
          Text(strings.lineEndings, fontWeight = FontWeight.SemiBold, color = palette.accent, fontSize = 13.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LineEnding.entries.forEach { le ->
              val selected = le == currentLineEnding
              Text(
                text = le.label,
                fontSize = 12.sp,
                color = if (selected) palette.accent else palette.textPrimary,
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceVariant)
                    .clickable { onSelectLineEnding(le) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }

        item {
          HorizontalDivider(color = palette.gutterText.copy(alpha = 0.2f))
          Text(strings.syntaxLanguage, fontWeight = FontWeight.SemiBold, color = palette.accent, fontSize = 13.sp)
        }

        items(CodeLanguage.entries) { lang ->
          val selected = lang == currentLanguage
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) palette.accent.copy(alpha = 0.16f) else Color.Transparent)
                .clickable {
                  onSelectLanguage(lang)
                  onDismiss()
                }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(lang.displayName, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            Text(".${lang.defaultExtension}", fontSize = 11.5.sp, color = palette.textSecondary)
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(strings.close) } },
  )
}

@Composable
fun ZipBrowserDialog(
  state: ZipBrowserState,
  onOpenEntry: (String) -> Unit,
  onExtractAll: () -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val palette = LocalEditorPalette.current

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(state.archiveName) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
          items(state.entries) { entry ->
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .let {
                    if (entry.isTextLike) it.clickable { onOpenEntry(entry.entryName) } else it
                  }
                  .padding(vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                contentDescription = null,
                tint = if (entry.isTextLike) palette.accent else palette.textSecondary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(8.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(entry.entryName, fontSize = 13.sp)
                if (!entry.isDirectory && entry.uncompressedSize >= 0) {
                  Text("${entry.uncompressedSize} B", fontSize = 11.sp, color = palette.textSecondary)
                }
              }
              if (entry.isTextLike) {
                Text(strings.openInTab, fontSize = 11.sp, color = palette.accent, fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onExtractAll) {
        Text(strings.extractAll)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(strings.close)
      }
    },
  )
}
