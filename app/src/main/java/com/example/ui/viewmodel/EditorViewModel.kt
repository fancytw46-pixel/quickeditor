package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.FileHistoryEntity
import com.example.data.local.SnippetEntity
import com.example.data.repository.EditorRepository
import com.example.domain.engine.CodeTransformEngine
import com.example.domain.engine.EditSnapshot
import com.example.domain.engine.MarkdownAndPdfEngine
import com.example.domain.engine.SyntaxDiagnosticsEngine
import com.example.domain.engine.SyntaxHighlighter
import com.example.domain.engine.SyntaxIssue
import com.example.domain.engine.TextCaseMode
import com.example.domain.engine.UndoRedoHistory
import com.example.domain.model.AppLanguage
import com.example.domain.model.BuiltInThemes
import com.example.domain.model.CodeLanguage
import com.example.domain.model.ColorOccurrence
import com.example.domain.model.EditorFont
import com.example.domain.model.EditorSettings
import com.example.domain.model.EditorStats
import com.example.domain.model.EditorTab
import com.example.domain.model.EditorThemePalette
import com.example.domain.model.FoldBlock
import com.example.domain.model.IndentMode
import com.example.domain.model.LineEnding
import com.example.domain.model.SearchMatch
import com.example.domain.model.SearchOptions
import com.example.domain.model.TextEncoding
import com.example.domain.model.WorkspaceEntry
import com.example.domain.model.ZipEntryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

enum class ExplorerSection {
  FILES,
  RECENT,
  STARRED,
  TRASH,
}

data class ZipBrowserState(
  val uri: Uri,
  val archiveName: String,
  val entries: List<ZipEntryItem>,
)

data class EditorUiState(
  val tabs: List<EditorTab> = emptyList(),
  val activeTabId: String? = null,
  val activeTextFieldValue: TextFieldValue = TextFieldValue(""),
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  val settings: EditorSettings = EditorSettings(),
  val availableThemes: List<EditorThemePalette> = BuiltInThemes.all,
  val activeTheme: EditorThemePalette = BuiltInThemes.VS_CODE_DARK,
  val searchOptions: SearchOptions = SearchOptions(),
  val searchMatches: List<SearchMatch> = emptyList(),
  val searchRegexError: String? = null,
  val foldBlocks: List<FoldBlock> = emptyList(),
  val bracketPair: Pair<Int, Int>? = null,
  val detectedColors: List<ColorOccurrence> = emptyList(),
  val syntaxIssues: List<SyntaxIssue> = emptyList(),
  val activeIssueIndex: Int = 0,
  val explorerSection: ExplorerSection = ExplorerSection.FILES,
  val currentWorkspaceFolder: String = "",
  val workspaceEntries: List<WorkspaceEntry> = emptyList(),
  val trashEntries: List<WorkspaceEntry> = emptyList(),
  val recentFiles: List<FileHistoryEntity> = emptyList(),
  val starredFiles: List<FileHistoryEntity> = emptyList(),
  val snippets: List<SnippetEntity> = emptyList(),
  val pendingCloseTabId: String? = null,
  val zipBrowser: ZipBrowserState? = null,
  val isLoading: Boolean = true,
) {
  val activeTab: EditorTab?
    get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
}

class EditorViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = EditorRepository(application)
  private val undoHistories = mutableMapOf<String, UndoRedoHistory>()
  private var persistJob: Job? = null
  private var diagnosticsJob: Job? = null
  private var untitledCounter = 1

  private val _uiState = MutableStateFlow(EditorUiState())
  val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

  private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val snackbarMessages = _snackbarMessages.asSharedFlow()

  val customThemesFlow = repository.customThemes.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = emptyList(),
  )

  init {
    initializeEditor()
    observeFlows()
  }

  private fun initializeEditor() {
    viewModelScope.launch {
      repository.seedInitialDataIfNeeded()
      val restoredTabs = repository.loadSavedTabs()
      val tabs =
        if (restoredTabs.isNotEmpty()) {
          restoredTabs
        } else {
          // Open Main.kt by default on fresh install so user sees syntax highlighting & features right away
          val sampleFile = File(repository.workspaceDir, "Main.kt")
          if (sampleFile.exists()) {
            val (content, lineEnding, encoding) =
              repository.readFileWithEncoding(sampleFile.absolutePath, TextEncoding.UTF_8)
            listOf(
              EditorTab(
                title = sampleFile.name,
                content = content,
                savedContent = content,
                filePath = sampleFile.absolutePath,
                language = CodeLanguage.KOTLIN,
                encoding = encoding,
                lineEnding = lineEnding,
              )
            )
          } else {
            listOf(createBlankTab())
          }
        }

      val savedActiveId = repository.getActiveTabId()
      val activeTab = tabs.firstOrNull { it.id == savedActiveId } ?: tabs.first()
      val tfv =
        TextFieldValue(
          text = activeTab.content,
          selection =
            TextRange(
              activeTab.cursorStart.coerceIn(0, activeTab.content.length),
              activeTab.cursorEnd.coerceIn(0, activeTab.content.length),
            ),
        )

      _uiState.value =
        _uiState.value.copy(
          tabs = tabs,
          activeTabId = activeTab.id,
          activeTextFieldValue = tfv,
          isLoading = false,
        )
      recomputeDerivedState()
      scheduleDiagnostics(delayMs = 150L)
      refreshExplorer()
    }
  }

  private fun observeFlows() {
    viewModelScope.launch {
      combine(
        repository.settings,
        repository.customThemes,
        repository.fileHistory,
        repository.snippets,
      ) { settings, customThemes, history, snippets ->
        Quad(settings, customThemes, history, snippets)
      }.collectLatest { (settings, customThemes, history, snippets) ->
        val allThemes = BuiltInThemes.all + customThemes
        val activeTheme =
          allThemes.firstOrNull { it.id == settings.activeThemeId } ?: BuiltInThemes.VS_CODE_DARK
        val starredPaths = history.filter { it.isStarred }.map { it.path }.toSet()
        _uiState.value =
          _uiState.value.copy(
            settings = settings,
            availableThemes = allThemes,
            activeTheme = activeTheme,
            recentFiles = history,
            starredFiles = history.filter { it.isStarred },
            snippets = snippets,
          )
        refreshExplorer(starredPaths)
        recomputeDerivedState()
      }
    }
  }

  private fun createBlankTab(): EditorTab {
    val num = untitledCounter++
    return EditorTab(
      title = "untitled_$num.txt",
      content = "",
      savedContent = "",
      language = CodeLanguage.PLAIN_TEXT,
    )
  }

  fun createNewTab() {
    val tab = createBlankTab()
    val updatedTabs = _uiState.value.tabs + tab
    switchToTab(tab, updatedTabs)
    schedulePersistTabs()
  }

  fun selectTab(tabId: String) {
    val current = _uiState.value
    if (current.activeTabId == tabId) return
    val syncedTabs = syncActiveTfvIntoTabs(current)
    val target = syncedTabs.firstOrNull { it.id == tabId } ?: return
    switchToTab(target, syncedTabs)
    schedulePersistTabs()
  }

  private fun switchToTab(target: EditorTab, tabs: List<EditorTab>) {
    val tfv =
      TextFieldValue(
        text = target.content,
        selection =
          TextRange(
            target.cursorStart.coerceIn(0, target.content.length),
            target.cursorEnd.coerceIn(0, target.content.length),
          ),
      )
    val history = undoHistories.getOrPut(target.id) { UndoRedoHistory() }
    _uiState.value =
      _uiState.value.copy(
        tabs = tabs,
        activeTabId = target.id,
        activeTextFieldValue = tfv,
        canUndo = history.canUndo,
        canRedo = history.canRedo,
        syntaxIssues = emptyList(),
        activeIssueIndex = 0,
      )
    recomputeDerivedState()
    scheduleDiagnostics(delayMs = 150L)
  }

  fun moveTab(fromIndex: Int, toIndex: Int) {
    val list = _uiState.value.tabs.toMutableList()
    if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
    val item = list.removeAt(fromIndex)
    list.add(toIndex, item)
    _uiState.value = _uiState.value.copy(tabs = list)
    schedulePersistTabs()
  }

  fun requestCloseTab(tabId: String) {
    val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
    if (tab.isDirty) {
      _uiState.value = _uiState.value.copy(pendingCloseTabId = tabId)
    } else {
      closeTabForce(tabId)
    }
  }

  fun dismissClosePrompt() {
    _uiState.value = _uiState.value.copy(pendingCloseTabId = null)
  }

  fun confirmCloseTabSaveFirst() {
    val tabId = _uiState.value.pendingCloseTabId ?: return
    _uiState.value = _uiState.value.copy(pendingCloseTabId = null)
    viewModelScope.launch {
      val tab = _uiState.value.tabs.firstOrNull { it.id == tabId }
      if (tab != null) {
        saveTabInternal(tab)
      }
      closeTabForce(tabId)
    }
  }

  fun confirmCloseTabDiscard() {
    val tabId = _uiState.value.pendingCloseTabId ?: return
    _uiState.value = _uiState.value.copy(pendingCloseTabId = null)
    closeTabForce(tabId)
  }

  private fun closeTabForce(tabId: String) {
    val current = _uiState.value
    val oldIndex = current.tabs.indexOfFirst { it.id == tabId }
    if (oldIndex == -1) return
    undoHistories.remove(tabId)
    val remaining = current.tabs.toMutableList().apply { removeAt(oldIndex) }
    if (remaining.isEmpty()) {
      val blank = createBlankTab()
      switchToTab(blank, listOf(blank))
    } else if (current.activeTabId == tabId) {
      val nextIndex = oldIndex.coerceAtMost(remaining.lastIndex)
      switchToTab(remaining[nextIndex], remaining)
    } else {
      _uiState.value = current.copy(tabs = remaining)
    }
    schedulePersistTabs()
  }

  fun onEditorValueChange(incoming: TextFieldValue) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val oldTfv = state.activeTextFieldValue

    if (tab.isReadOnly) {
      // Allow selection/cursor change in read-only mode, reject text modification
      if (incoming.text == oldTfv.text) {
        applyNewTfv(incoming, recordHistory = false)
      }
      return
    }

    val processed =
      if (incoming.text != oldTfv.text) {
        CodeTransformEngine.applySmartTyping(
          oldValue = oldTfv,
          newValue = incoming,
          autoClosePairs = state.settings.autoClosePairs,
          autoIndent = state.settings.autoIndent,
          indentUnit = state.settings.indentMode.unit,
          language = tab.language,
        )
      } else {
        incoming
      }

    applyNewTfv(processed, recordHistory = processed.text != oldTfv.text)
  }

  private fun applyNewTfv(
    newTfv: TextFieldValue,
    recordHistory: Boolean,
    forceSeparateUndo: Boolean = false,
  ) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val oldTfv = state.activeTextFieldValue
    val history = undoHistories.getOrPut(tab.id) { UndoRedoHistory() }

    if (recordHistory && oldTfv.text != newTfv.text) {
      history.recordChange(
        previous = EditSnapshot(oldTfv.text, oldTfv.selection.start, oldTfv.selection.end),
        current = EditSnapshot(newTfv.text, newTfv.selection.start, newTfv.selection.end),
        forceSeparate = forceSeparateUndo,
      )
    }

    val updatedTab =
      tab.copy(
        content = newTfv.text,
        cursorStart = newTfv.selection.start,
        cursorEnd = newTfv.selection.end,
      )
    val updatedTabs = state.tabs.map { if (it.id == tab.id) updatedTab else it }

    val textChanged = oldTfv.text != newTfv.text
    _uiState.value =
      state.copy(
        tabs = updatedTabs,
        activeTextFieldValue = newTfv,
        canUndo = history.canUndo,
        canRedo = history.canRedo,
        syntaxIssues = if (textChanged) emptyList() else state.syntaxIssues,
      )
    recomputeDerivedState()
    if (textChanged) {
      scheduleDiagnostics(delayMs = 450L)
    }
    if (recordHistory || oldTfv.selection != newTfv.selection) {
      schedulePersistTabs()
    }
  }

  fun undo() {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    if (tab.isReadOnly) return
    val history = undoHistories.getOrPut(tab.id) { UndoRedoHistory() }
    val cur = state.activeTextFieldValue
    val snap =
      history.undo(EditSnapshot(cur.text, cur.selection.start, cur.selection.end)) ?: return
    val restored =
      TextFieldValue(
        text = snap.text,
        selection =
          TextRange(
            snap.selectionStart.coerceIn(0, snap.text.length),
            snap.selectionEnd.coerceIn(0, snap.text.length),
          ),
      )
    applyNewTfv(restored, recordHistory = false)
  }

  fun redo() {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    if (tab.isReadOnly) return
    val history = undoHistories.getOrPut(tab.id) { UndoRedoHistory() }
    val cur = state.activeTextFieldValue
    val snap =
      history.redo(EditSnapshot(cur.text, cur.selection.start, cur.selection.end)) ?: return
    val restored =
      TextFieldValue(
        text = snap.text,
        selection =
          TextRange(
            snap.selectionStart.coerceIn(0, snap.text.length),
            snap.selectionEnd.coerceIn(0, snap.text.length),
          ),
      )
    applyNewTfv(restored, recordHistory = false)
  }

  fun insertSymbol(symbol: String) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    if (tab.isReadOnly) return
    val tfv = state.activeTextFieldValue
    val start = minOf(tfv.selection.start, tfv.selection.end).coerceIn(0, tfv.text.length)
    val end = maxOf(tfv.selection.start, tfv.selection.end).coerceIn(0, tfv.text.length)
    val autoClose = state.settings.autoClosePairs
    val insertText =
      if (autoClose && start == end) {
        when (symbol) {
          "{" -> "{}"
          "(" -> "()"
          "[" -> "[]"
          "\"" -> "\"\""
          "'" -> "''"
          else -> symbol
        }
      } else {
        symbol
      }
    val cursorOffset =
      if (autoClose && start == end && insertText.length == 2 && symbol in setOf("{", "(", "[", "\"", "'")) {
        start + 1
      } else {
        start + insertText.length
      }
    val nextText = tfv.text.replaceRange(start, end, insertText)
    applyNewTfv(
      TextFieldValue(nextText, TextRange(cursorOffset)),
      recordHistory = true,
      forceSeparateUndo = true,
    )
  }

  fun insertTabIndent() {
    val unit = _uiState.value.settings.indentMode.unit
    insertTextAtCursor(unit)
  }

  fun moveCursorStep(delta: Int) {
    val tfv = _uiState.value.activeTextFieldValue
    val nextPos = (tfv.selection.start + delta).coerceIn(0, tfv.text.length)
    applyNewTfv(tfv.copy(selection = TextRange(nextPos)), recordHistory = false)
  }

  private fun insertTextAtCursor(insertion: String, cursorInsideOffset: Int? = null) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    if (tab.isReadOnly) return
    val tfv = state.activeTextFieldValue
    val start = minOf(tfv.selection.start, tfv.selection.end).coerceIn(0, tfv.text.length)
    val end = maxOf(tfv.selection.start, tfv.selection.end).coerceIn(0, tfv.text.length)
    val nextText = tfv.text.replaceRange(start, end, insertion)
    val nextCaret = start + (cursorInsideOffset ?: insertion.length)
    applyNewTfv(
      TextFieldValue(nextText, TextRange(nextCaret.coerceIn(0, nextText.length))),
      recordHistory = true,
      forceSeparateUndo = true,
    )
  }

  fun jumpToLine(oneBasedLine: Int) {
    val tfv = _uiState.value.activeTextFieldValue
    val offset = CodeTransformEngine.lineStartOffset(tfv.text, (oneBasedLine - 1).coerceAtLeast(0))
    applyNewTfv(tfv.copy(selection = TextRange(offset)), recordHistory = false)
  }

  fun toggleFold(startLine: Int) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val nextFolds =
      if (startLine in tab.foldedStartLines) tab.foldedStartLines - startLine
      else tab.foldedStartLines + startLine
    val updated = tab.copy(foldedStartLines = nextFolds)
    _uiState.value = state.copy(tabs = state.tabs.map { if (it.id == tab.id) updated else it })
  }

  fun expandAllFolds() {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val updated = tab.copy(foldedStartLines = emptySet())
    _uiState.value = state.copy(tabs = state.tabs.map { if (it.id == tab.id) updated else it })
  }

  fun collapseAllFolds() {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val allStarts = state.foldBlocks.map { it.startLine }.toSet()
    val updated = tab.copy(foldedStartLines = allStarts)
    _uiState.value = state.copy(tabs = state.tabs.map { if (it.id == tab.id) updated else it })
  }

  fun toggleReadOnly() {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val updated = tab.copy(isReadOnly = !tab.isReadOnly)
    _uiState.value = state.copy(tabs = state.tabs.map { if (it.id == tab.id) updated else it })
    schedulePersistTabs()
  }

  fun toggleFocusMode() {
    repository.updateSettings { it.copy(isFocusMode = !it.isFocusMode) }
  }

  fun setFocusMode(enabled: Boolean) {
    repository.updateSettings { it.copy(isFocusMode = enabled) }
  }

  fun toggleLineComment() {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    if (tab.isReadOnly) return
    val next = CodeTransformEngine.toggleLineComment(state.activeTextFieldValue, tab.language)
    applyNewTfv(next, recordHistory = true, forceSeparateUndo = true)
  }

  fun formatJson(minify: Boolean) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    if (tab.isReadOnly) return
    val result =
      CodeTransformEngine.formatJson(
        state.activeTextFieldValue.text,
        state.settings.indentMode,
        minify,
      )
    result.onSuccess { formatted ->
      applyNewTfv(
        TextFieldValue(formatted, TextRange(0)),
        recordHistory = true,
        forceSeparateUndo = true,
      )
    }.onFailure { err ->
      emitMessage(err.message ?: "Invalid JSON")
    }
  }

  fun formatXmlOrHtml() {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    if (tab.isReadOnly) return
    val result =
      CodeTransformEngine.formatXmlOrHtml(
        state.activeTextFieldValue.text,
        state.settings.indentMode,
      )
    result.onSuccess { formatted ->
      applyNewTfv(
        TextFieldValue(formatted, TextRange(0)),
        recordHistory = true,
        forceSeparateUndo = true,
      )
    }.onFailure { err ->
      emitMessage(err.message ?: "Formatting error")
    }
  }

  fun moveLine(direction: Int) {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val next = CodeTransformEngine.moveSelectedLines(state.activeTextFieldValue, direction)
    applyNewTfv(next, recordHistory = true, forceSeparateUndo = true)
  }

  fun duplicateLine() {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val next = CodeTransformEngine.duplicateSelectedLines(state.activeTextFieldValue)
    applyNewTfv(next, recordHistory = true, forceSeparateUndo = true)
  }

  fun deleteLine() {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val next = CodeTransformEngine.deleteSelectedLines(state.activeTextFieldValue)
    applyNewTfv(next, recordHistory = true, forceSeparateUndo = true)
  }

  fun transformCase(mode: TextCaseMode) {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val next = CodeTransformEngine.transformCase(state.activeTextFieldValue, mode)
    applyNewTfv(next, recordHistory = true, forceSeparateUndo = true)
  }

  fun sortLines(descending: Boolean = false) {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val next = CodeTransformEngine.sortLines(state.activeTextFieldValue, descending)
    applyNewTfv(next, recordHistory = true, forceSeparateUndo = true)
  }

  fun removeDuplicateLines() {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val next = CodeTransformEngine.removeDuplicateLines(state.activeTextFieldValue)
    applyNewTfv(next, recordHistory = true, forceSeparateUndo = true)
  }

  fun trimWhitespace() {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val next = CodeTransformEngine.trimWhitespace(state.activeTextFieldValue)
    applyNewTfv(next, recordHistory = true, forceSeparateUndo = true)
  }

  fun insertSnippet(snippet: SnippetEntity) {
    val marker = "\$CURSOR"
    val idx = snippet.body.indexOf(marker)
    val cleanBody = snippet.body.replace(marker, "")
    insertTextAtCursor(cleanBody, if (idx >= 0) idx else cleanBody.length)
  }

  fun insertOrReplaceColor(hex: String, occurrence: ColorOccurrence? = null) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    if (tab.isReadOnly) return
    val tfv = state.activeTextFieldValue
    if (occurrence != null && occurrence.endOffset <= tfv.text.length) {
      val updated = tfv.text.replaceRange(occurrence.startOffset, occurrence.endOffset, hex)
      applyNewTfv(
        TextFieldValue(updated, TextRange(occurrence.startOffset + hex.length)),
        recordHistory = true,
        forceSeparateUndo = true,
      )
    } else {
      insertTextAtCursor(hex)
    }
  }

  fun jumpToColor(occurrence: ColorOccurrence) {
    val tfv = _uiState.value.activeTextFieldValue
    if (occurrence.endOffset <= tfv.text.length) {
      applyNewTfv(
        tfv.copy(selection = TextRange(occurrence.startOffset, occurrence.endOffset)),
        recordHistory = false,
      )
    }
  }

  // Search & Replace
  fun toggleSearchPanel(show: Boolean? = null) {
    val current = _uiState.value.searchOptions
    val nextVisible = show ?: !current.isVisible
    val selectedText =
      if (nextVisible) {
        val tfv = _uiState.value.activeTextFieldValue
        val s = minOf(tfv.selection.start, tfv.selection.end)
        val e = maxOf(tfv.selection.start, tfv.selection.end)
        if (e > s && (e - s) < 80) tfv.text.substring(s, e) else current.query
      } else {
        current.query
      }
    updateSearchOptions(current.copy(isVisible = nextVisible, query = selectedText))
  }

  fun updateSearchOptions(options: SearchOptions) {
    _uiState.value = _uiState.value.copy(searchOptions = options)
    recomputeDerivedState()
  }

  fun nextMatch() {
    val matches = _uiState.value.searchMatches
    if (matches.isEmpty()) return
    val nextIdx = (_uiState.value.searchOptions.activeMatchIndex + 1) % matches.size
    jumpToMatch(nextIdx)
  }

  fun prevMatch() {
    val matches = _uiState.value.searchMatches
    if (matches.isEmpty()) return
    val prevIdx =
      (_uiState.value.searchOptions.activeMatchIndex - 1 + matches.size) % matches.size
    jumpToMatch(prevIdx)
  }

  private fun jumpToMatch(index: Int) {
    val matches = _uiState.value.searchMatches
    if (index !in matches.indices) return
    val match = matches[index]
    _uiState.value =
      _uiState.value.copy(
        searchOptions = _uiState.value.searchOptions.copy(activeMatchIndex = index)
      )
    val tfv = _uiState.value.activeTextFieldValue
    if (match.end <= tfv.text.length) {
      applyNewTfv(tfv.copy(selection = TextRange(match.start, match.end)), recordHistory = false)
    }
  }

  fun replaceCurrent() {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val matches = state.searchMatches
    if (matches.isEmpty()) return
    val idx = state.searchOptions.activeMatchIndex.coerceIn(0, matches.lastIndex)
    val match = matches[idx]
    val (updated, caret) =
      CodeTransformEngine.replaceSingleMatch(
        state.activeTextFieldValue.text,
        match,
        state.searchOptions,
      )
    applyNewTfv(
      TextFieldValue(updated, TextRange(caret.coerceIn(0, updated.length))),
      recordHistory = true,
      forceSeparateUndo = true,
    )
  }

  fun replaceAll() {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val res = CodeTransformEngine.replaceAllMatches(state.activeTextFieldValue.text, state.searchOptions)
    res.onSuccess { (updated, count) ->
      if (count > 0) {
        applyNewTfv(
          TextFieldValue(updated, TextRange(0)),
          recordHistory = true,
          forceSeparateUndo = true,
        )
      }
      emitMessage("Replaced $count occurrence(s)")
    }.onFailure { err ->
      emitMessage(err.message ?: "Invalid regex")
    }
  }

  // Language, Encoding, Line Endings
  fun setTabLanguage(language: CodeLanguage) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val updated = tab.copy(language = language)
    _uiState.value = state.copy(
      tabs = state.tabs.map { if (it.id == tab.id) updated else it },
      syntaxIssues = emptyList(),
      activeIssueIndex = 0,
    )
    recomputeDerivedState()
    scheduleDiagnostics(delayMs = 150L)
    schedulePersistTabs()
  }

  fun setTabEncoding(encoding: TextEncoding, reloadFromDisk: Boolean) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    viewModelScope.launch {
      if (reloadFromDisk && tab.filePath != null) {
        val (text, lineEnding, _) = repository.readFileWithEncoding(tab.filePath, encoding)
        val updated =
          tab.copy(
            content = text,
            savedContent = text,
            encoding = encoding,
            lineEnding = lineEnding,
          )
        switchToTab(updated, state.tabs.map { if (it.id == tab.id) updated else it })
      } else if (reloadFromDisk && tab.safUri != null) {
        val (_, text, lineEnding) = repository.readSafUri(Uri.parse(tab.safUri), encoding)
        val updated =
          tab.copy(
            content = text,
            savedContent = text,
            encoding = encoding,
            lineEnding = lineEnding,
          )
        switchToTab(updated, state.tabs.map { if (it.id == tab.id) updated else it })
      } else {
        val updated = tab.copy(encoding = encoding)
        _uiState.value =
          _uiState.value.copy(tabs = state.tabs.map { if (it.id == tab.id) updated else it })
      }
      schedulePersistTabs()
      emitMessage("Encoding: ${encoding.displayName}")
    }
  }

  fun setTabLineEnding(lineEnding: LineEnding) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val updated = tab.copy(lineEnding = lineEnding)
    _uiState.value = state.copy(tabs = state.tabs.map { if (it.id == tab.id) updated else it })
    schedulePersistTabs()
    emitMessage("Line ending: ${lineEnding.label}")
  }

  // File Save / Open / Explorer
  fun saveActiveTab(onNeedSaveAs: () -> Unit) {
    val tab = _uiState.value.activeTab ?: return
    if (tab.filePath == null && tab.safUri == null) {
      onNeedSaveAs()
      return
    }
    viewModelScope.launch {
      saveTabInternal(tab)
    }
  }

  private suspend fun saveTabInternal(tab: EditorTab) {
    val currentText =
      if (_uiState.value.activeTabId == tab.id) _uiState.value.activeTextFieldValue.text
      else tab.content

    when {
      tab.filePath != null -> {
        repository.writeFileWithEncoding(tab.filePath, currentText, tab.encoding, tab.lineEnding)
        repository.recordRecent(tab.filePath, tab.title, null)
      }
      tab.safUri != null -> {
        repository.writeSafUri(
          Uri.parse(tab.safUri),
          currentText,
          tab.encoding,
          tab.lineEnding,
        )
        repository.recordRecent(tab.safUri, tab.title, tab.safUri)
      }
      else -> {
        val created =
          repository.createWorkspaceFile(_uiState.value.currentWorkspaceFolder, tab.title, currentText)
        val updated =
          tab.copy(
            filePath = created.absolutePath,
            savedContent = currentText,
            content = currentText,
          )
        _uiState.value =
          _uiState.value.copy(tabs = _uiState.value.tabs.map { if (it.id == tab.id) updated else it })
        refreshExplorer()
        schedulePersistTabs()
        emitMessage("Saved ${created.name}")
        return
      }
    }

    val updated = tab.copy(content = currentText, savedContent = currentText)
    _uiState.value =
      _uiState.value.copy(tabs = _uiState.value.tabs.map { if (it.id == tab.id) updated else it })
    refreshExplorer()
    schedulePersistTabs()
    emitMessage("Saved ${tab.title}")
  }

  fun saveAsWorkspaceFile(filename: String) {
    val clean = filename.trim()
    if (clean.isEmpty()) return
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val currentText = state.activeTextFieldValue.text
    viewModelScope.launch {
      val created = repository.createWorkspaceFile(state.currentWorkspaceFolder, clean, "")
      repository.writeFileWithEncoding(created.absolutePath, currentText, tab.encoding, tab.lineEnding)
      val detectedLang = CodeLanguage.detectFromFilename(created.name)
      val updated =
        tab.copy(
          title = created.name,
          content = currentText,
          savedContent = currentText,
          filePath = created.absolutePath,
          safUri = null,
          language = detectedLang,
        )
      _uiState.value =
        _uiState.value.copy(tabs = _uiState.value.tabs.map { if (it.id == tab.id) updated else it })
      refreshExplorer()
      recomputeDerivedState()
      schedulePersistTabs()
      emitMessage("Saved as ${created.name}")
    }
  }

  fun exportActiveTabToUri(uri: Uri) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val text = state.activeTextFieldValue.text
    viewModelScope.launch {
      repository.writeSafUri(uri, text, tab.encoding, tab.lineEnding)
      emitMessage("Exported ${tab.title}")
    }
  }

  fun exportMarkdownAsHtmlToUri(uri: Uri) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    viewModelScope.launch {
      val html =
        MarkdownAndPdfEngine.markdownToFullHtml(
          tab.title,
          state.activeTextFieldValue.text,
          state.activeTheme.isDark,
        )
      repository.writeBytesToSafUri(uri, html.toByteArray(Charsets.UTF_8))
      emitMessage("HTML exported")
    }
  }

  fun exportMarkdownAsPdfToUri(uri: Uri) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    viewModelScope.launch {
      val baos = ByteArrayOutputStream()
      MarkdownAndPdfEngine.writeMarkdownPdfToStream(
        tab.title,
        state.activeTextFieldValue.text,
        baos,
      )
      repository.writeBytesToSafUri(uri, baos.toByteArray())
      emitMessage("PDF saved")
    }
  }

  fun duplicateActiveTab() {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val content = state.activeTextFieldValue.text
    viewModelScope.launch {
      if (tab.filePath != null) {
        val dup = repository.duplicateWorkspaceFile(tab.filePath)
        if (dup != null) {
          openWorkspaceFile(dup.absolutePath)
          refreshExplorer()
          emitMessage("Duplicated as ${dup.name}")
        }
      } else {
        val base = tab.title.substringBeforeLast('.')
        val ext = tab.title.substringAfterLast('.', "")
        val copyName = if (ext.isNotEmpty() && ext != tab.title) "${base}_copy.$ext" else "${tab.title}_copy"
        val dupTab =
          EditorTab(
            title = copyName,
            content = content,
            savedContent = "",
            language = tab.language,
            encoding = tab.encoding,
            lineEnding = tab.lineEnding,
          )
        switchToTab(dupTab, state.tabs + dupTab)
        schedulePersistTabs()
      }
    }
  }

  fun openWorkspaceFile(absolutePath: String) {
    val existing = _uiState.value.tabs.firstOrNull { it.filePath == absolutePath }
    if (existing != null) {
      selectTab(existing.id)
      return
    }
    val file = File(absolutePath)
    if (!file.exists() || file.isDirectory) return
    viewModelScope.launch {
      val (text, lineEnding, encoding) =
        repository.readFileWithEncoding(absolutePath, TextEncoding.UTF_8)
      repository.recordRecent(absolutePath, file.name, null)
      val newTab =
        EditorTab(
          title = file.name,
          content = text,
          savedContent = text,
          filePath = absolutePath,
          language = CodeLanguage.detectFromFilename(file.name),
          encoding = encoding,
          lineEnding = lineEnding,
        )
      val synced = syncActiveTfvIntoTabs(_uiState.value)
      switchToTab(newTab, synced + newTab)
      schedulePersistTabs()
    }
  }

  fun openSafDocument(uri: Uri) {
    val uriStr = uri.toString()
    val existing = _uiState.value.tabs.firstOrNull { it.safUri == uriStr }
    if (existing != null) {
      selectTab(existing.id)
      return
    }
    viewModelScope.launch {
      val (name, text, lineEnding) = repository.readSafUri(uri)
      repository.recordRecent(uriStr, name, uriStr)
      val newTab =
        EditorTab(
          title = name,
          content = text,
          savedContent = text,
          safUri = uriStr,
          language = CodeLanguage.detectFromFilename(name),
          lineEnding = lineEnding,
        )
      val synced = syncActiveTfvIntoTabs(_uiState.value)
      switchToTab(newTab, synced + newTab)
      schedulePersistTabs()
    }
  }

  fun openRecentEntry(entry: FileHistoryEntity) {
    if (entry.safUri != null) {
      openSafDocument(Uri.parse(entry.safUri))
    } else {
      val file = File(entry.path)
      if (file.exists()) {
        openWorkspaceFile(entry.path)
      } else {
        emitMessage("File not found on disk")
      }
    }
  }

  fun setExplorerSection(section: ExplorerSection) {
    _uiState.value = _uiState.value.copy(explorerSection = section)
    refreshExplorer()
  }

  fun openWorkspaceFolder(relativePath: String) {
    _uiState.value = _uiState.value.copy(currentWorkspaceFolder = relativePath)
    refreshExplorer()
  }

  fun navigateUpFolder() {
    val current = _uiState.value.currentWorkspaceFolder
    if (current.isBlank()) return
    val parent = current.substringBeforeLast('/', "")
    openWorkspaceFolder(parent)
  }

  fun createWorkspaceFileAndOpen(name: String) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val file = repository.createWorkspaceFile(_uiState.value.currentWorkspaceFolder, clean, "")
      refreshExplorer()
      openWorkspaceFile(file.absolutePath)
    }
  }

  fun createWorkspaceFolder(name: String) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      repository.createWorkspaceFolder(_uiState.value.currentWorkspaceFolder, clean)
      refreshExplorer()
    }
  }

  fun renameWorkspaceEntry(absolutePath: String, newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val renamed = repository.renameWorkspaceFile(absolutePath, clean)
      if (renamed != null) {
        val updatedTabs =
          _uiState.value.tabs.map { tab ->
            if (tab.filePath == absolutePath) {
              tab.copy(
                title = renamed.name,
                filePath = renamed.absolutePath,
                language = CodeLanguage.detectFromFilename(renamed.name),
              )
            } else tab
          }
        _uiState.value = _uiState.value.copy(tabs = updatedTabs)
        refreshExplorer()
        recomputeDerivedState()
        schedulePersistTabs()
        emitMessage("Renamed to ${renamed.name}")
      } else {
        emitMessage("Rename failed or name already exists")
      }
    }
  }

  fun renameActiveTab(newName: String) {
    val clean = newName.trim()
    if (clean.isEmpty()) return
    val tab = _uiState.value.activeTab ?: return
    if (tab.filePath != null) {
      renameWorkspaceEntry(tab.filePath, clean)
    } else {
      val updated =
        tab.copy(
          title = clean,
          language = CodeLanguage.detectFromFilename(clean),
        )
      _uiState.value =
        _uiState.value.copy(tabs = _uiState.value.tabs.map { if (it.id == tab.id) updated else it })
      recomputeDerivedState()
      schedulePersistTabs()
    }
  }

  fun duplicateWorkspaceEntry(absolutePath: String) {
    viewModelScope.launch {
      val copy = repository.duplicateWorkspaceFile(absolutePath)
      if (copy != null) {
        refreshExplorer()
        emitMessage("Created ${copy.name}")
      }
    }
  }

  fun moveEntryToTrash(absolutePath: String) {
    viewModelScope.launch {
      if (repository.moveToTrash(absolutePath)) {
        val tabToClose = _uiState.value.tabs.firstOrNull { it.filePath == absolutePath }
        if (tabToClose != null) {
          closeTabForce(tabToClose.id)
        }
        refreshExplorer()
        emitMessage("Moved to Trash")
      }
    }
  }

  fun restoreTrashEntry(trashPath: String) {
    viewModelScope.launch {
      val restored = repository.restoreFromTrash(trashPath)
      if (restored != null) {
        refreshExplorer()
        emitMessage("Restored ${restored.name}")
      }
    }
  }

  fun deleteTrashPermanently(trashPath: String) {
    viewModelScope.launch {
      repository.deletePermanently(trashPath)
      refreshExplorer()
    }
  }

  fun emptyTrash() {
    viewModelScope.launch {
      repository.emptyTrash()
      refreshExplorer()
      emitMessage("Trash emptied")
    }
  }

  fun toggleStar(path: String, name: String, safUri: String?) {
    viewModelScope.launch {
      repository.toggleStar(path, name, safUri)
    }
  }

  fun clearRecentHistory() {
    viewModelScope.launch {
      repository.clearRecentHistory()
    }
  }

  // ZIP Tools
  fun openZipArchive(uri: Uri) {
    viewModelScope.launch {
      val entries = repository.listZipEntries(uri)
      val name = uri.lastPathSegment?.substringAfterLast('/') ?: "archive.zip"
      _uiState.value = _uiState.value.copy(zipBrowser = ZipBrowserState(uri, name, entries))
    }
  }

  fun dismissZipBrowser() {
    _uiState.value = _uiState.value.copy(zipBrowser = null)
  }

  fun openZipEntryInTab(entryName: String) {
    val browser = _uiState.value.zipBrowser ?: return
    viewModelScope.launch {
      val result = repository.readTextFromZipEntry(browser.uri, entryName)
      if (result != null) {
        val (text, lineEnding) = result
        val title = entryName.substringAfterLast('/')
        val newTab =
          EditorTab(
            title = title,
            content = text,
            savedContent = text,
            language = CodeLanguage.detectFromFilename(title),
            lineEnding = lineEnding,
          )
        val synced = syncActiveTfvIntoTabs(_uiState.value)
        _uiState.value = _uiState.value.copy(zipBrowser = null)
        switchToTab(newTab, synced + newTab)
        schedulePersistTabs()
      } else {
        emitMessage("Could not read ZIP entry")
      }
    }
  }

  fun extractZipToWorkspace() {
    val browser = _uiState.value.zipBrowser ?: return
    viewModelScope.launch {
      val count = repository.extractZipToWorkspace(browser.uri)
      _uiState.value = _uiState.value.copy(zipBrowser = null)
      refreshExplorer()
      emitMessage("Extracted $count file(s) to Workspace")
    }
  }

  fun exportActiveTabAsZip(uri: Uri) {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val syncedTab = tab.copy(content = state.activeTextFieldValue.text)
    viewModelScope.launch {
      val bytes = repository.createZipBytesForSingleTab(syncedTab)
      repository.writeBytesToSafUri(uri, bytes)
      emitMessage("ZIP exported")
    }
  }

  fun exportWorkspaceAsZip(uri: Uri) {
    viewModelScope.launch {
      val bytes = repository.createZipBytesForWorkspace()
      repository.writeBytesToSafUri(uri, bytes)
      emitMessage("Workspace ZIP exported")
    }
  }

  // Settings & Customizations
  fun setFont(font: EditorFont) = repository.updateSettings { it.copy(font = font) }

  fun setFontSize(sizeSp: Float) =
    repository.updateSettings { it.copy(fontSizeSp = sizeSp.coerceIn(10f, 32f)) }

  fun scaleFontByPinch(zoomFactor: Float) {
    val current = _uiState.value.settings.fontSizeSp
    val next = (current * zoomFactor).coerceIn(10f, 32f)
    repository.updateSettings { it.copy(fontSizeSp = next) }
  }

  fun setIndentMode(mode: IndentMode) = repository.updateSettings { it.copy(indentMode = mode) }

  fun toggleWordWrap() = repository.updateSettings { it.copy(wordWrap = !it.wordWrap) }

  fun setAutoClosePairs(enabled: Boolean) =
    repository.updateSettings { it.copy(autoClosePairs = enabled) }

  fun setAutoIndent(enabled: Boolean) = repository.updateSettings { it.copy(autoIndent = enabled) }

  fun setShowInvisibles(enabled: Boolean) =
    repository.updateSettings { it.copy(showInvisibles = enabled) }

  fun setHighlightBrackets(enabled: Boolean) =
    repository.updateSettings { it.copy(highlightMatchingBrackets = enabled) }

  fun setActiveTheme(themeId: String) =
    repository.updateSettings { it.copy(activeThemeId = themeId) }

  fun setAppLanguage(language: AppLanguage) =
    repository.updateSettings { it.copy(appLanguage = language) }

  fun updateQuickSymbols(symbols: List<String>) {
    repository.updateSettings {
      it.copy(quickSymbols = symbols.ifEmpty { EditorSettings.DEFAULT_QUICK_SYMBOLS })
    }
  }

  fun saveSnippet(id: String?, title: String, languageId: String, body: String) {
    viewModelScope.launch {
      repository.saveSnippet(
        SnippetEntity(
          id = id ?: "user_${UUID.randomUUID()}",
          title = title.trim(),
          languageId = languageId,
          body = body,
          isBuiltIn = false,
        )
      )
      emitMessage("Snippet saved")
    }
  }

  fun deleteSnippet(id: String) {
    viewModelScope.launch { repository.deleteSnippet(id) }
  }

  fun saveCustomTheme(palette: EditorThemePalette) {
    viewModelScope.launch {
      val themeWithId =
        palette.copy(
          id = if (palette.id.isBlank()) "custom_${UUID.randomUUID()}" else palette.id,
          isCustom = true,
        )
      repository.saveCustomTheme(themeWithId)
      repository.updateSettings { it.copy(activeThemeId = themeWithId.id) }
      emitMessage("Theme '${themeWithId.name}' saved")
    }
  }

  fun deleteCustomTheme(id: String) {
    viewModelScope.launch {
      repository.deleteCustomTheme(id)
      if (_uiState.value.settings.activeThemeId == id) {
        repository.updateSettings { it.copy(activeThemeId = BuiltInThemes.VS_CODE_DARK.id) }
      }
    }
  }

  fun computeActiveStats(): EditorStats {
    val state = _uiState.value
    val encoding = state.activeTab?.encoding ?: TextEncoding.UTF_8
    return CodeTransformEngine.computeStats(state.activeTextFieldValue.text, encoding)
  }

  fun persistSessionNow() {
    val state = _uiState.value
    if (state.isLoading) return
    val synced = syncActiveTfvIntoTabs(state)
    viewModelScope.launch {
      repository.persistOpenTabs(synced, state.activeTabId)
    }
  }

  private fun schedulePersistTabs() {
    persistJob?.cancel()
    persistJob =
      viewModelScope.launch {
        delay(350L)
        val state = _uiState.value
        val synced = syncActiveTfvIntoTabs(state)
        repository.persistOpenTabs(synced, state.activeTabId)
      }
  }

  private fun syncActiveTfvIntoTabs(state: EditorUiState): List<EditorTab> {
    val activeId = state.activeTabId ?: return state.tabs
    val tfv = state.activeTextFieldValue
    return state.tabs.map { tab ->
      if (tab.id == activeId) {
        tab.copy(
          content = tfv.text,
          cursorStart = tfv.selection.start,
          cursorEnd = tfv.selection.end,
        )
      } else {
        tab
      }
    }
  }

  private fun recomputeDerivedState() {
    val state = _uiState.value
    val tab = state.activeTab ?: return
    val text = state.activeTextFieldValue.text
    val cursor = state.activeTextFieldValue.selection.start

    val bracketPair =
      if (state.settings.highlightMatchingBrackets) {
        SyntaxHighlighter.findMatchingBracketPair(text, cursor)
      } else {
        null
      }

    val foldBlocks = CodeTransformEngine.computeFoldBlocks(text, tab.language)
    val colors = SyntaxHighlighter.detectColors(text)

    val searchRes =
      if (state.searchOptions.isVisible && state.searchOptions.query.isNotEmpty()) {
        CodeTransformEngine.findMatches(text, state.searchOptions)
      } else {
        Result.success(emptyList())
      }

    val matches = searchRes.getOrElse { emptyList() }
    val regexErr = searchRes.exceptionOrNull()?.message
    val clampedIndex =
      if (matches.isEmpty()) 0
      else state.searchOptions.activeMatchIndex.coerceIn(0, matches.lastIndex)

    _uiState.value =
      state.copy(
        bracketPair = bracketPair,
        foldBlocks = foldBlocks,
        detectedColors = colors,
        searchMatches = matches,
        searchRegexError = regexErr,
        searchOptions = state.searchOptions.copy(activeMatchIndex = clampedIndex),
      )
  }

  fun jumpToIssue(index: Int) {
    val issues = _uiState.value.syntaxIssues
    if (index !in issues.indices) return
    val issue = issues[index]
    _uiState.value = _uiState.value.copy(activeIssueIndex = index)
    val tfv = _uiState.value.activeTextFieldValue
    val start = issue.startOffset.coerceIn(0, tfv.text.length)
    val end = issue.endOffset.coerceIn(start, tfv.text.length)
    applyNewTfv(tfv.copy(selection = TextRange(start, end)), recordHistory = false)
  }

  fun nextIssue() {
    val issues = _uiState.value.syntaxIssues
    if (issues.isEmpty()) return
    jumpToIssue((_uiState.value.activeIssueIndex + 1) % issues.size)
  }

  fun prevIssue() {
    val issues = _uiState.value.syntaxIssues
    if (issues.isEmpty()) return
    jumpToIssue((_uiState.value.activeIssueIndex - 1 + issues.size) % issues.size)
  }

  fun applyQuickFix(issue: SyntaxIssue) {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val fix = issue.quickFix ?: return
    val text = state.activeTextFieldValue.text
    val s = fix.replaceStart.coerceIn(0, text.length)
    val e = fix.replaceEnd.coerceIn(s, text.length)
    val updated = text.replaceRange(s, e, fix.replacement)
    val caret = (fix.newCursorOffset ?: (s + fix.replacement.length)).coerceIn(0, updated.length)
    applyNewTfv(
      TextFieldValue(updated, TextRange(caret)),
      recordHistory = true,
      forceSeparateUndo = true,
    )
    scheduleDiagnostics(delayMs = 100L)
  }

  fun applyAllQuickFixes() {
    val state = _uiState.value
    if (state.activeTab?.isReadOnly == true) return
    val fixable = state.syntaxIssues.mapNotNull { it.quickFix }.sortedByDescending { it.replaceStart }
    if (fixable.isEmpty()) return
    var updated = state.activeTextFieldValue.text
    var lastRangeEnd = Int.MAX_VALUE
    var appliedCount = 0
    for (fix in fixable) {
      if (fix.replaceEnd > lastRangeEnd) continue
      val s = fix.replaceStart.coerceIn(0, updated.length)
      val e = fix.replaceEnd.coerceIn(s, updated.length)
      updated = updated.replaceRange(s, e, fix.replacement)
      lastRangeEnd = s
      appliedCount++
    }
    if (appliedCount > 0) {
      applyNewTfv(
        TextFieldValue(updated, TextRange(0)),
        recordHistory = true,
        forceSeparateUndo = true,
      )
      scheduleDiagnostics(delayMs = 100L)
      emitMessage("Applied $appliedCount fix(es)")
    }
  }

  private fun scheduleDiagnostics(delayMs: Long) {
    diagnosticsJob?.cancel()
    diagnosticsJob =
      viewModelScope.launch {
        delay(delayMs)
        val state = _uiState.value
        val tab = state.activeTab ?: return@launch
        val textSnapshot = state.activeTextFieldValue.text
        val langSnapshot = tab.language
        val tabIdSnapshot = tab.id
        val issues =
          withContext(Dispatchers.Default) {
            SyntaxDiagnosticsEngine.analyze(textSnapshot, langSnapshot)
          }
        val latest = _uiState.value
        if (latest.activeTabId == tabIdSnapshot && latest.activeTextFieldValue.text == textSnapshot) {
          _uiState.value =
            latest.copy(
              syntaxIssues = issues,
              activeIssueIndex = if (issues.isEmpty()) 0 else latest.activeIssueIndex.coerceIn(0, issues.lastIndex),
            )
        }
      }
  }

  private fun refreshExplorer(
    starredOverride: Set<String>? = null,
  ) {
    viewModelScope.launch {
      val starred =
        starredOverride ?: _uiState.value.starredFiles.map { it.path }.toSet()
      val entries = repository.listWorkspace(_uiState.value.currentWorkspaceFolder, starred)
      val trash = repository.listTrash()
      _uiState.value = _uiState.value.copy(workspaceEntries = entries, trashEntries = trash)
    }
  }

  private fun emitMessage(msg: String) {
    _snackbarMessages.tryEmit(msg)
  }

  private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
