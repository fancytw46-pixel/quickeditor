package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.domain.engine.SyntaxHighlighter
import com.example.domain.engine.SyntaxIssue
import com.example.domain.engine.TextCaseMode
import com.example.domain.model.CodeLanguage
import com.example.ui.components.AboutVersionDialog
import com.example.ui.components.CodeEditorArea
import com.example.ui.components.ColorPickerAndPaletteDialog
import com.example.ui.components.CustomizeSymbolBarDialog
import com.example.ui.components.EditorToolsSheet
import com.example.ui.components.EncodingAndLanguageDialog
import com.example.ui.components.FileExplorerDrawer
import com.example.ui.components.FindReplaceBar
import com.example.ui.components.GoToLineDialog
import com.example.ui.components.LivePreviewModal
import com.example.ui.components.QuickSymbolBar
import com.example.ui.components.SingleInputDialog
import com.example.ui.components.SnippetsDialog
import com.example.ui.components.StatisticsDialog
import com.example.ui.components.TabBar
import com.example.ui.components.ThemePickerDialog
import com.example.ui.components.SettingsDialog
import com.example.ui.components.ZipBrowserDialog
import com.example.ui.strings.LocalStrings
import com.example.ui.theme.LocalEditorPalette
import com.example.ui.viewmodel.EditorViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
  viewModel: EditorViewModel,
  onLaunchOpenDocument: () -> Unit,
  onLaunchCreateDocument: (suggestedName: String) -> Unit,
  onLaunchOpenZip: () -> Unit,
  onLaunchExportTabZip: (suggestedName: String) -> Unit,
  onLaunchExportWorkspaceZip: () -> Unit,
  onLaunchExportHtml: (suggestedName: String) -> Unit,
  onLaunchExportPdf: (suggestedName: String) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current
  val scope = rememberCoroutineScope()
  val drawerState = rememberDrawerState(DrawerValue.Closed)
  val snackbarHostState = remember { SnackbarHostState() }

  var overflowOpen by remember { mutableStateOf(false) }
  var showSaveAsDialog by remember { mutableStateOf(false) }
  var showRenameTabDialog by remember { mutableStateOf(false) }
  var showGoToLine by remember { mutableStateOf(false) }
  var showStatistics by remember { mutableStateOf(false) }
  var showSnippets by remember { mutableStateOf(false) }
  var showColorPicker by remember { mutableStateOf(false) }
  var showSymbolCustomizer by remember { mutableStateOf(false) }
  var showEncodingLanguage by remember { mutableStateOf(false) }
  var showLineToolsDialog by remember { mutableStateOf(false) }
  var showThemePicker by remember { mutableStateOf(false) }
  var showSettings by remember { mutableStateOf(false) }
  var showAbout by remember { mutableStateOf(false) }
  var showLivePreview by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    viewModel.snackbarMessages.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  // Handle back button gracefully for drawer or focus mode
  if (drawerState.isOpen) {
    BackHandler { scope.launch { drawerState.close() } }
  } else if (uiState.settings.isFocusMode) {
    BackHandler { viewModel.setFocusMode(false) }
  }

  val activeTab = uiState.activeTab
  val text = uiState.activeTextFieldValue.text
  val cursorPos = uiState.activeTextFieldValue.selection.start
  val lineStarts = remember(text) { SyntaxHighlighter.buildLineStarts(text) }
  val currentLine =
    remember(lineStarts, cursorPos) { SyntaxHighlighter.findLineForOffset(lineStarts, cursorPos) + 1 }
  val currentCol =
    remember(lineStarts, cursorPos, currentLine) {
      val lineStart = lineStarts.getOrElse(currentLine - 1) { 0 }
      (cursorPos - lineStart).coerceAtLeast(0) + 1
    }

  val isPreviewable =
    activeTab?.language in
      setOf(CodeLanguage.HTML, CodeLanguage.CSS, CodeLanguage.JAVASCRIPT, CodeLanguage.MARKDOWN)

  ModalNavigationDrawer(
    drawerState = drawerState,
    gesturesEnabled = !uiState.settings.isFocusMode,
    drawerContent = {
      FileExplorerDrawer(
        section = uiState.explorerSection,
        currentFolder = uiState.currentWorkspaceFolder,
        workspaceEntries = uiState.workspaceEntries,
        recentFiles = uiState.recentFiles,
        starredFiles = uiState.starredFiles,
        trashEntries = uiState.trashEntries,
        onSelectSection = viewModel::setExplorerSection,
        onNavigateUp = viewModel::navigateUpFolder,
        onOpenFolder = viewModel::openWorkspaceFolder,
        onOpenFile = viewModel::openWorkspaceFile,
        onOpenRecent = viewModel::openRecentEntry,
        onCreateFile = viewModel::createWorkspaceFileAndOpen,
        onCreateFolder = viewModel::createWorkspaceFolder,
        onImportFromDevice = {
          scope.launch { drawerState.close() }
          onLaunchOpenDocument()
        },
        onBrowseZip = {
          scope.launch { drawerState.close() }
          onLaunchOpenZip()
        },
        onExportCurrentZip = {
          val name = (activeTab?.title ?: "file").substringBeforeLast('.') + ".zip"
          onLaunchExportTabZip(name)
        },
        onExportWorkspaceZip = onLaunchExportWorkspaceZip,
        onRenameEntry = viewModel::renameWorkspaceEntry,
        onDuplicateEntry = viewModel::duplicateWorkspaceEntry,
        onToggleStar = viewModel::toggleStar,
        onMoveToTrash = viewModel::moveEntryToTrash,
        onRestoreTrash = viewModel::restoreTrashEntry,
        onDeleteTrashPermanently = viewModel::deleteTrashPermanently,
        onEmptyTrash = viewModel::emptyTrash,
        onClearRecent = viewModel::clearRecentHistory,
        onOpenAbout = {
          scope.launch { drawerState.close() }
          showAbout = true
        },
        onCloseDrawer = { scope.launch { drawerState.close() } },
      )
    },
  ) {
    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      topBar = {
        if (!uiState.settings.isFocusMode) {
          TopAppBar(
            title = {
              Column(modifier = Modifier.clickable { showRenameTabDialog = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = activeTab?.title ?: strings.appName,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (activeTab?.isDirty == true) {
                    Text(" *", color = palette.accent, fontWeight = FontWeight.Bold)
                  }
                  if (activeTab?.isReadOnly == true) {
                    Spacer(Modifier.width(5.dp))
                    Icon(
                      Icons.Default.Lock,
                      contentDescription = strings.statusReadOnly,
                      tint = palette.operatorColor,
                      modifier = Modifier.size(14.dp),
                    )
                  }
                }
                Text(
                  text = "${activeTab?.language?.displayName ?: "Text"} • v.${BuildConfig.VERSION_NAME}",
                  fontSize = 11.sp,
                  color = palette.textSecondary,
                )
              }
            },
            navigationIcon = {
              IconButton(
                onClick = { scope.launch { drawerState.open() } },
                modifier = Modifier.testTag("drawer_menu_btn"),
              ) {
                Icon(Icons.Default.Menu, contentDescription = strings.explorer)
              }
            },
            actions = {
              IconButton(
                onClick = viewModel::undo,
                enabled = uiState.canUndo && activeTab?.isReadOnly != true,
                modifier = Modifier.testTag("undo_btn"),
              ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = strings.undo)
              }
              IconButton(
                onClick = viewModel::redo,
                enabled = uiState.canRedo && activeTab?.isReadOnly != true,
                modifier = Modifier.testTag("redo_btn"),
              ) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = strings.redo)
              }
              IconButton(
                onClick = { viewModel.saveActiveTab { showSaveAsDialog = true } },
                modifier = Modifier.testTag("save_btn"),
              ) {
                Icon(
                  Icons.Default.Save,
                  contentDescription = strings.save,
                  tint = if (activeTab?.isDirty == true) palette.accent else palette.textPrimary,
                )
              }
              IconButton(
                onClick = { viewModel.toggleSearchPanel() },
                modifier = Modifier.testTag("search_btn"),
              ) {
                Icon(Icons.Default.Search, contentDescription = strings.findReplace)
              }
              if (isPreviewable) {
                IconButton(
                  onClick = { showLivePreview = true },
                  modifier = Modifier.testTag("live_preview_btn"),
                ) {
                  Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = strings.preview,
                    tint = palette.accent,
                  )
                }
              }
              IconButton(
                onClick = { overflowOpen = true },
                modifier = Modifier.testTag("more_actions_btn"),
              ) {
                Icon(Icons.Default.MoreVert, contentDescription = "More tools")
              }
            },
            colors =
              TopAppBarDefaults.topAppBarColors(
                containerColor = palette.surface,
                titleContentColor = palette.textPrimary,
              ),
          )
        }
      },
      containerColor = palette.background,
    ) { innerPadding ->
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(innerPadding)
      ) {
        Column(modifier = Modifier.fillMaxSize()) {
          if (!uiState.settings.isFocusMode) {
            TabBar(
              tabs = uiState.tabs,
              activeTabId = uiState.activeTabId,
              onSelectTab = viewModel::selectTab,
              onCloseTab = viewModel::requestCloseTab,
              onNewTab = viewModel::createNewTab,
              onMoveTab = viewModel::moveTab,
            )
          }

          AnimatedVisibility(visible = uiState.searchOptions.isVisible && !uiState.settings.isFocusMode) {
            FindReplaceBar(
              options = uiState.searchOptions,
              matchCount = uiState.searchMatches.size,
              regexError = uiState.searchRegexError,
              isReadOnly = activeTab?.isReadOnly == true,
              onOptionsChange = viewModel::updateSearchOptions,
              onPrevMatch = viewModel::prevMatch,
              onNextMatch = viewModel::nextMatch,
              onReplace = viewModel::replaceCurrent,
              onReplaceAll = viewModel::replaceAll,
              onClose = { viewModel.toggleSearchPanel(false) },
            )
          }

          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            CodeEditorArea(
              value = uiState.activeTextFieldValue,
              onValueChange = viewModel::onEditorValueChange,
              language = activeTab?.language ?: CodeLanguage.PLAIN_TEXT,
              font = uiState.settings.font,
              fontSizeSp = uiState.settings.fontSizeSp,
              wordWrap = uiState.settings.wordWrap,
              showInvisibles = uiState.settings.showInvisibles,
              isReadOnly = activeTab?.isReadOnly == true,
              bracketPair = uiState.bracketPair,
              searchMatches = uiState.searchMatches,
              activeMatchIndex = uiState.searchOptions.activeMatchIndex,
              foldBlocks = uiState.foldBlocks,
              foldedStartLines = activeTab?.foldedStartLines ?: emptySet(),
              syntaxIssues = uiState.syntaxIssues,
              onToggleFold = viewModel::toggleFold,
              onPinchZoom = viewModel::scaleFontByPinch,
            )
          }

          if (!uiState.settings.isFocusMode) {
            AnimatedVisibility(visible = uiState.syntaxIssues.isNotEmpty()) {
              QuickFixBanner(
                issues = uiState.syntaxIssues,
                activeIndex = uiState.activeIssueIndex,
                isReadOnly = activeTab?.isReadOnly == true,
                onJumpToIssue = viewModel::jumpToIssue,
                onPrevIssue = viewModel::prevIssue,
                onNextIssue = viewModel::nextIssue,
                onApplyFix = viewModel::applyQuickFix,
                onApplyAllFixes = viewModel::applyAllQuickFixes,
              )
            }

            EditorStatusBar(
              line = currentLine,
              col = currentCol,
              language = activeTab?.language ?: CodeLanguage.PLAIN_TEXT,
              encodingLabel = activeTab?.encoding?.displayName ?: "UTF-8",
              lineEndingLabel = if (activeTab?.lineEnding?.id == "crlf") "CRLF" else "LF",
              indentLabel = uiState.settings.indentMode.label,
              isReadOnly = activeTab?.isReadOnly == true,
              onGoToLine = { showGoToLine = true },
              onOpenEncodingLanguage = { showEncodingLanguage = true },
              onOpenSettings = { showSettings = true },
              onOpenAbout = { showAbout = true },
            )

            QuickSymbolBar(
              symbols = uiState.settings.quickSymbols,
              onInsertTab = viewModel::insertTabIndent,
              onInsertSymbol = viewModel::insertSymbol,
              onStepCursor = viewModel::moveCursorStep,
              onOpenCustomize = { showSymbolCustomizer = true },
            )
          }
        }

        if (uiState.settings.isFocusMode) {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.surface.copy(alpha = 0.92f),
            tonalElevation = 6.dp,
            modifier =
              Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .clickable { viewModel.setFocusMode(false) }
                .testTag("exit_focus_btn"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                Icons.Default.FullscreenExit,
                contentDescription = strings.exitFocus,
                tint = palette.accent,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(strings.exitFocus, color = palette.textPrimary, fontSize = 12.5.sp)
            }
          }
        }
      }
    }
  }

  // Unsaved Changes Prompt
  if (uiState.pendingCloseTabId != null) {
    AlertDialog(
      onDismissRequest = viewModel::dismissClosePrompt,
      title = { Text(strings.unsavedChangesTitle) },
      text = { Text(strings.unsavedChangesMessage) },
      confirmButton = {
        Button(onClick = viewModel::confirmCloseTabSaveFirst) { Text(strings.save) }
      },
      dismissButton = {
        Row {
          TextButton(onClick = viewModel::confirmCloseTabDiscard) { Text(strings.discard) }
          TextButton(onClick = viewModel::dismissClosePrompt) { Text(strings.cancel) }
        }
      },
    )
  }

  // Save As Dialog (Workspace OR Device SAF)
  if (showSaveAsDialog) {
    SaveAsDialog(
      initialName = activeTab?.title ?: "untitled.txt",
      onSaveToWorkspace = { name ->
        showSaveAsDialog = false
        viewModel.saveAsWorkspaceFile(name)
      },
      onExportToDevice = { name ->
        showSaveAsDialog = false
        onLaunchCreateDocument(name)
      },
      onDismiss = { showSaveAsDialog = false },
    )
  }

  if (showRenameTabDialog && activeTab != null) {
    SingleInputDialog(
      title = strings.rename,
      placeholder = strings.enterName,
      initialValue = activeTab.title,
      onDismiss = { showRenameTabDialog = false },
      onConfirm = { newName ->
        showRenameTabDialog = false
        viewModel.renameActiveTab(newName)
      },
    )
  }

  if (showGoToLine) {
    GoToLineDialog(
      totalLines = lineStarts.size,
      onDismiss = { showGoToLine = false },
      onJump = viewModel::jumpToLine,
    )
  }

  if (showStatistics) {
    StatisticsDialog(
      stats = viewModel.computeActiveStats(),
      encoding = activeTab?.encoding ?: com.example.domain.model.TextEncoding.UTF_8,
      lineEnding = activeTab?.lineEnding ?: com.example.domain.model.LineEnding.LF,
      onDismiss = { showStatistics = false },
    )
  }

  if (showSnippets) {
    SnippetsDialog(
      snippets = uiState.snippets,
      activeLanguage = activeTab?.language ?: CodeLanguage.PLAIN_TEXT,
      onInsertSnippet = viewModel::insertSnippet,
      onSaveSnippet = viewModel::saveSnippet,
      onDeleteSnippet = viewModel::deleteSnippet,
      onDismiss = { showSnippets = false },
    )
  }

  if (showColorPicker) {
    ColorPickerAndPaletteDialog(
      detectedColors = uiState.detectedColors,
      onInsertOrReplaceColor = viewModel::insertOrReplaceColor,
      onJumpToColor = viewModel::jumpToColor,
      onDismiss = { showColorPicker = false },
    )
  }

  if (showSymbolCustomizer) {
    CustomizeSymbolBarDialog(
      currentSymbols = uiState.settings.quickSymbols,
      onSave = viewModel::updateQuickSymbols,
      onDismiss = { showSymbolCustomizer = false },
    )
  }

  if (showEncodingLanguage && activeTab != null) {
    EncodingAndLanguageDialog(
      currentLanguage = activeTab.language,
      currentEncoding = activeTab.encoding,
      currentLineEnding = activeTab.lineEnding,
      hasFileBacking = activeTab.filePath != null || activeTab.safUri != null,
      onSelectLanguage = viewModel::setTabLanguage,
      onSelectEncoding = viewModel::setTabEncoding,
      onSelectLineEnding = viewModel::setTabLineEnding,
      onDismiss = { showEncodingLanguage = false },
    )
  }

  if (showLineToolsDialog) {
    LineAndTransformToolsDialog(
      onToggleComment = viewModel::toggleLineComment,
      onMoveUp = { viewModel.moveLine(-1) },
      onMoveDown = { viewModel.moveLine(1) },
      onDuplicateLine = viewModel::duplicateLine,
      onDeleteLine = viewModel::deleteLine,
      onUpper = { viewModel.transformCase(TextCaseMode.UPPER) },
      onLower = { viewModel.transformCase(TextCaseMode.LOWER) },
      onTitle = { viewModel.transformCase(TextCaseMode.TITLE) },
      onSortAsc = { viewModel.sortLines(descending = false) },
      onSortDesc = { viewModel.sortLines(descending = true) },
      onDeduplicate = viewModel::removeDuplicateLines,
      onTrimWhitespace = viewModel::trimWhitespace,
      onDismiss = { showLineToolsDialog = false },
    )
  }

  if (showThemePicker) {
    ThemePickerDialog(
      themes = uiState.availableThemes,
      activeThemeId = uiState.activeTheme.id,
      onSelectTheme = viewModel::setActiveTheme,
      onSaveCustomTheme = viewModel::saveCustomTheme,
      onDeleteCustomTheme = viewModel::deleteCustomTheme,
      onDismiss = { showThemePicker = false },
    )
  }

  if (showSettings) {
    SettingsDialog(
      settings = uiState.settings,
      onSetFont = viewModel::setFont,
      onSetFontSize = viewModel::setFontSize,
      onSetIndentMode = viewModel::setIndentMode,
      onToggleWordWrap = viewModel::toggleWordWrap,
      onSetAutoClose = viewModel::setAutoClosePairs,
      onSetAutoIndent = viewModel::setAutoIndent,
      onSetShowInvisibles = viewModel::setShowInvisibles,
      onSetHighlightBrackets = viewModel::setHighlightBrackets,
      onSetAppLanguage = viewModel::setAppLanguage,
      onOpenAbout = { showAbout = true },
      onDismiss = { showSettings = false },
    )
  }

  if (showAbout) {
    AboutVersionDialog(onDismiss = { showAbout = false })
  }

  uiState.zipBrowser?.let { zipState ->
    ZipBrowserDialog(
      state = zipState,
      onOpenEntry = viewModel::openZipEntryInTab,
      onExtractAll = viewModel::extractZipToWorkspace,
      onDismiss = viewModel::dismissZipBrowser,
    )
  }

  if (showLivePreview && activeTab != null) {
    val baseTitle = activeTab.title.substringBeforeLast('.')
    LivePreviewModal(
      title = activeTab.title,
      content = text,
      language = activeTab.language,
      isDarkTheme = uiState.activeTheme.isDark,
      onExportHtml = { onLaunchExportHtml("$baseTitle.html") },
      onExportPdf = { onLaunchExportPdf("$baseTitle.pdf") },
      onDismiss = { showLivePreview = false },
    )
  }

  if (overflowOpen) {
    EditorToolsSheet(
      activeFileTitle = activeTab?.title ?: strings.appName,
      activeThemeName = uiState.activeTheme.name,
      isReadOnly = activeTab?.isReadOnly == true,
      wordWrap = uiState.settings.wordWrap,
      showInvisibles = uiState.settings.showInvisibles,
      language = activeTab?.language ?: CodeLanguage.PLAIN_TEXT,
      onDismiss = { overflowOpen = false },
      onOpenFile = onLaunchOpenDocument,
      onSaveAs = { showSaveAsDialog = true },
      onDuplicate = viewModel::duplicateActiveTab,
      onRename = { showRenameTabDialog = true },
      onLivePreview = { showLivePreview = true },
      onToggleComment = viewModel::toggleLineComment,
      onFormatJsonPretty = { viewModel.formatJson(minify = false) },
      onMinifyJson = { viewModel.formatJson(minify = true) },
      onFormatXmlHtml = viewModel::formatXmlOrHtml,
      onOpenLineTools = { showLineToolsDialog = true },
      onExpandAllFolds = viewModel::expandAllFolds,
      onCollapseAllFolds = viewModel::collapseAllFolds,
      onGoToLine = { showGoToLine = true },
      onSnippets = { showSnippets = true },
      onColorPicker = { showColorPicker = true },
      onStats = { showStatistics = true },
      onToggleReadOnly = viewModel::toggleReadOnly,
      onToggleFocusMode = viewModel::toggleFocusMode,
      onToggleWordWrap = viewModel::toggleWordWrap,
      onToggleInvisibles = { viewModel.setShowInvisibles(!uiState.settings.showInvisibles) },
      onOpenThemes = { showThemePicker = true },
      onOpenSettings = { showSettings = true },
      onOpenAbout = { showAbout = true },
    )
  }
}

@Composable
private fun QuickFixBanner(
  issues: List<SyntaxIssue>,
  activeIndex: Int,
  isReadOnly: Boolean,
  onJumpToIssue: (Int) -> Unit,
  onPrevIssue: () -> Unit,
  onNextIssue: () -> Unit,
  onApplyFix: (SyntaxIssue) -> Unit,
  onApplyAllFixes: () -> Unit,
) {
  if (issues.isEmpty()) return
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current
  val safeIndex = activeIndex.coerceIn(0, issues.lastIndex)
  val issue = issues[safeIndex]
  val fixableCount = issues.count { it.quickFix != null }
  val errorColor = if (palette.isDark) Color(0xFFFF6B6B) else Color(0xFFDC2626)

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(palette.surfaceVariant)
        .testTag("quick_fix_banner")
  ) {
    HorizontalDivider(thickness = 1.dp, color = errorColor.copy(alpha = 0.35f))
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(errorColor.copy(alpha = 0.08f))
          .padding(horizontal = 8.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier =
          Modifier
            .weight(1f)
            .clip(RoundedCornerShape(6.dp))
            .clickable { onJumpToIssue(safeIndex) }
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .testTag("issue_message_btn"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Icon(
          imageVector = Icons.Default.ErrorOutline,
          contentDescription = strings.syntaxIssuesFound,
          tint = errorColor,
          modifier = Modifier.size(15.dp),
        )
        if (issues.size > 1) {
          Text(
            text = "${safeIndex + 1}/${issues.size}",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = errorColor,
          )
        }
        Text(
          text = "L${issue.lineNumber} • ${issue.message}",
          fontSize = 11.5.sp,
          color = palette.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (issues.size > 1) {
        Icon(
          imageVector = Icons.Default.KeyboardArrowUp,
          contentDescription = "Previous issue",
          tint = palette.textSecondary,
          modifier =
            Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable(onClick = onPrevIssue)
              .padding(4.dp)
              .size(18.dp)
              .testTag("prev_issue_btn"),
        )
        Icon(
          imageVector = Icons.Default.KeyboardArrowDown,
          contentDescription = "Next issue",
          tint = palette.textSecondary,
          modifier =
            Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable(onClick = onNextIssue)
              .padding(4.dp)
              .size(18.dp)
              .testTag("next_issue_btn"),
        )
      }

      if (!isReadOnly && issue.quickFix != null) {
        Row(
          modifier =
            Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(palette.accent.copy(alpha = 0.18f))
              .clickable { onApplyFix(issue) }
              .padding(horizontal = 9.dp, vertical = 5.dp)
              .testTag("quick_fix_btn"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Default.AutoFixHigh,
            contentDescription = strings.quickFixPrefix,
            tint = palette.accent,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = "${strings.quickFixPrefix}: ${issue.quickFix.label}",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (!isReadOnly && fixableCount > 1) {
        Text(
          text = strings.fixAll,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.textPrimary,
          modifier =
            Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(palette.surface.copy(alpha = 0.9f))
              .clickable(onClick = onApplyAllFixes)
              .padding(horizontal = 8.dp, vertical = 5.dp)
              .testTag("fix_all_btn"),
        )
      }
    }
  }
}

@Composable
private fun EditorStatusBar(
  line: Int,
  col: Int,
  language: CodeLanguage,
  encodingLabel: String,
  lineEndingLabel: String,
  indentLabel: String,
  isReadOnly: Boolean,
  onGoToLine: () -> Unit,
  onOpenEncodingLanguage: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenAbout: () -> Unit,
) {
  val palette = LocalEditorPalette.current
  val strings = LocalStrings.current
  val scroll = rememberScrollState()
  val compactIndent =
    when {
      indentLabel.startsWith("2") -> "2 Spc"
      indentLabel.startsWith("4") -> "4 Spc"
      else -> "Tab"
    }

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(palette.surfaceVariant)
        .horizontalScroll(scroll)
        .padding(horizontal = 8.dp, vertical = 5.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    StatusPill(
      text = "Ln $line:$col",
      textColor = palette.textPrimary,
      onClick = onGoToLine,
      modifier = Modifier.testTag("status_ln_col"),
    )
    StatusPill(
      text = language.displayName,
      textColor = palette.accent,
      bold = true,
      onClick = onOpenEncodingLanguage,
      modifier = Modifier.testTag("status_language"),
    )
    StatusPill(
      text = encodingLabel,
      textColor = palette.textSecondary,
      onClick = onOpenEncodingLanguage,
    )
    StatusPill(
      text = lineEndingLabel,
      textColor = palette.textSecondary,
      onClick = onOpenEncodingLanguage,
    )
    StatusPill(
      text = compactIndent,
      textColor = palette.textSecondary,
      onClick = onOpenSettings,
    )
    if (isReadOnly) {
      StatusPill(
        text = strings.statusReadOnly,
        textColor = palette.operatorColor,
        bold = true,
        onClick = {},
      )
    }
    StatusPill(
      text = "v.${BuildConfig.VERSION_NAME}",
      textColor = palette.textSecondary,
      onClick = onOpenAbout,
      modifier = Modifier.testTag("status_version"),
    )
  }
}

@Composable
private fun StatusPill(
  text: String,
  textColor: androidx.compose.ui.graphics.Color,
  bold: Boolean = false,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = LocalEditorPalette.current
  Text(
    text = text,
    fontSize = 11.sp,
    fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium,
    color = textColor,
    modifier =
      modifier
        .clip(RoundedCornerShape(6.dp))
        .background(palette.surface.copy(alpha = 0.7f))
        .clickable(onClick = onClick)
        .padding(horizontal = 7.dp, vertical = 2.dp),
  )
}

@Composable
private fun SaveAsDialog(
  initialName: String,
  onSaveToWorkspace: (String) -> Unit,
  onExportToDevice: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  var filename by remember(initialName) { mutableStateOf(initialName) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.saveAs) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = filename,
          onValueChange = { filename = it },
          label = { Text(strings.enterName) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
          onClick = { if (filename.isNotBlank()) onExportToDevice(filename.trim()) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(strings.exportToDevice)
        }
      }
    },
    confirmButton = {
      Button(onClick = { if (filename.isNotBlank()) onSaveToWorkspace(filename.trim()) }) {
        Text(strings.saveToWorkspace)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } },
  )
}

@Composable
private fun LineAndTransformToolsDialog(
  onToggleComment: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onDuplicateLine: () -> Unit,
  onDeleteLine: () -> Unit,
  onUpper: () -> Unit,
  onLower: () -> Unit,
  onTitle: () -> Unit,
  onSortAsc: () -> Unit,
  onSortDesc: () -> Unit,
  onDeduplicate: () -> Unit,
  onTrimWhitespace: () -> Unit,
  onDismiss: () -> Unit,
) {
  val strings = LocalStrings.current
  val palette = LocalEditorPalette.current

  val items =
    listOf(
      strings.toggleComment to onToggleComment,
      strings.moveLineUp to onMoveUp,
      strings.moveLineDown to onMoveDown,
      strings.duplicateLine to onDuplicateLine,
      strings.deleteLine to onDeleteLine,
      strings.toUppercase to onUpper,
      strings.toLowercase to onLower,
      strings.toTitleCase to onTitle,
      strings.sortLinesAsc to onSortAsc,
      strings.sortLinesDesc to onSortDesc,
      strings.removeDuplicateLines to onDeduplicate,
      strings.trimWhitespace to onTrimWhitespace,
    )

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.lineActions) },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(items.size) { idx ->
          val (label, action) = items[idx]
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surfaceVariant.copy(alpha = 0.55f))
                .clickable {
                  action()
                  onDismiss()
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Text(label, fontSize = 13.5.sp, color = palette.textPrimary)
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(strings.close) } },
  )
}
