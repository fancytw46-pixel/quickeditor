package com.example.domain.engine

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.domain.model.CodeLanguage
import com.example.domain.model.EditorStats
import com.example.domain.model.FoldBlock
import com.example.domain.model.IndentMode
import com.example.domain.model.SearchMatch
import com.example.domain.model.SearchOptions
import com.example.domain.model.TextEncoding
import org.json.JSONArray
import org.json.JSONObject
import java.io.StringReader
import java.io.StringWriter
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.xml.sax.InputSource
import kotlin.math.ceil

data class EditSnapshot(
  val text: String,
  val selectionStart: Int,
  val selectionEnd: Int,
  val timestampMs: Long = System.currentTimeMillis(),
)

class UndoRedoHistory {
  private val undoStack = ArrayDeque<EditSnapshot>()
  private val redoStack = ArrayDeque<EditSnapshot>()

  val canUndo: Boolean
    get() = undoStack.isNotEmpty()

  val canRedo: Boolean
    get() = redoStack.isNotEmpty()

  fun recordChange(previous: EditSnapshot, current: EditSnapshot, forceSeparate: Boolean = false) {
    if (previous.text == current.text) return
    redoStack.clear()
    val last = undoStack.lastOrNull()
    val isSingleCharDelta = kotlin.math.abs(current.text.length - previous.text.length) <= 1
    val shouldCoalesce =
      !forceSeparate &&
        last != null &&
        isSingleCharDelta &&
        (current.timestampMs - last.timestampMs) < 600L &&
        !current.text.endsWith('\n')
    if (shouldCoalesce && last != null) {
      // Keep original snapshot before burst, just update timestamp on a sentinel or keep last
      undoStack.removeLast()
      undoStack.addLast(last.copy(timestampMs = current.timestampMs))
    } else {
      undoStack.addLast(previous)
    }
  }

  fun undo(current: EditSnapshot): EditSnapshot? {
    val target = undoStack.removeLastOrNull() ?: return null
    redoStack.addLast(current)
    return target
  }

  fun redo(current: EditSnapshot): EditSnapshot? {
    val target = redoStack.removeLastOrNull() ?: return null
    undoStack.addLast(current)
    return target
  }

  fun clear() {
    undoStack.clear()
    redoStack.clear()
  }
}

enum class TextCaseMode {
  UPPER,
  LOWER,
  TITLE,
}

object CodeTransformEngine {

  private val OPENING_PAIRS =
    mapOf('(' to ')', '[' to ']', '{' to '}', '"' to '"', '\'' to '\'', '`' to '`')
  private val CLOSING_CHARS = setOf(')', ']', '}', '"', '\'', '`')

  /**
   * Handles smart auto-indent on newline and auto-closing pairs/skip-over/pair-backspace.
   */
  fun applySmartTyping(
    oldValue: TextFieldValue,
    newValue: TextFieldValue,
    autoClosePairs: Boolean,
    autoIndent: Boolean,
    indentUnit: String,
    language: CodeLanguage,
  ): TextFieldValue {
    val oldText = oldValue.text
    val newText = newValue.text
    if (oldText == newText) return newValue

    val delta = newText.length - oldText.length
    val oldCursor = oldValue.selection.start.coerceIn(0, oldText.length)

    // Backspace deleted 1 char inside an empty pair -> remove matching closer too
    if (autoClosePairs && delta == -1 && oldValue.selection.collapsed && oldCursor > 0 && oldCursor < oldText.length) {
      val deletedChar = oldText[oldCursor - 1]
      val nextChar = oldText[oldCursor]
      if (OPENING_PAIRS[deletedChar] == nextChar) {
        val pos = (oldCursor - 1).coerceIn(0, newText.length)
        if (pos < newText.length && newText[pos] == nextChar) {
          val updated = newText.removeRange(pos, pos + 1)
          return TextFieldValue(updated, TextRange(pos))
        }
      }
    }

    // Inserted exactly 1 character
    if (delta == 1 && oldValue.selection.collapsed) {
      val insertPos = newValue.selection.start - 1
      if (insertPos in newText.indices) {
        val typed = newText[insertPos]

        // Auto-indent on Enter
        if (autoIndent && typed == '\n') {
          val lineStart = oldText.lastIndexOf('\n', (insertPos - 1).coerceAtLeast(0)).let { if (it == -1) 0 else it + 1 }
          val currentLine = oldText.substring(lineStart, insertPos.coerceAtLeast(lineStart))
          val leadingIndent = currentLine.takeWhile { it == ' ' || it == '\t' }
          val trimmed = currentLine.trimEnd()
          val shouldIncrease =
            trimmed.endsWith("{") ||
              trimmed.endsWith("(") ||
              trimmed.endsWith("[") ||
              (language == CodeLanguage.PYTHON && trimmed.endsWith(":"))

          val nextIndent = if (shouldIncrease) leadingIndent + indentUnit else leadingIndent

          // If cursor was right between `{` and `}`, split into indented inner line + closing line
          val nextCharAfter = if (insertPos + 1 < newText.length) newText[insertPos + 1] else null
          if (trimmed.endsWith("{") && nextCharAfter == '}') {
            val inserted = "$leadingIndent$indentUnit\n$leadingIndent"
            val updated = StringBuilder(newText).insert(insertPos + 1, inserted).toString()
            val newCaret = insertPos + 1 + leadingIndent.length + indentUnit.length
            return TextFieldValue(updated, TextRange(newCaret))
          }

          if (nextIndent.isNotEmpty()) {
            val updated = StringBuilder(newText).insert(insertPos + 1, nextIndent).toString()
            return TextFieldValue(updated, TextRange(insertPos + 1 + nextIndent.length))
          }
        }

        // Skip over closing bracket/quote if already right in front of it
        if (autoClosePairs && typed in CLOSING_CHARS) {
          val nextAfter = if (insertPos + 1 < newText.length) newText[insertPos + 1] else null
          if (nextAfter == typed && (typed !in setOf('"', '\'', '`') || oldText.getOrNull(oldCursor) == typed)) {
            val updated = newText.removeRange(insertPos, insertPos + 1)
            return TextFieldValue(updated, TextRange((insertPos + 1).coerceAtMost(updated.length)))
          }
        }

        // Auto-insert matching closer
        if (autoClosePairs && typed in OPENING_PAIRS) {
          val prevChar = if (insertPos > 0) newText[insertPos - 1] else null
          // Don't auto-close quote directly after identifier letter/digit
          val isQuote = typed in setOf('"', '\'', '`')
          if (!isQuote || prevChar == null || !prevChar.isLetterOrDigit()) {
            val closer = OPENING_PAIRS[typed]!!
            val updated = StringBuilder(newText).insert(insertPos + 1, closer).toString()
            return TextFieldValue(updated, TextRange(insertPos + 1))
          }
        }
      }
    }

    return newValue
  }

  fun toggleLineComment(value: TextFieldValue, language: CodeLanguage): TextFieldValue {
    val linePrefix = language.lineCommentPrefix
    val blockStart = language.blockCommentStart
    val blockEnd = language.blockCommentEnd
    if (linePrefix == null && (blockStart == null || blockEnd == null)) return value

    val text = value.text
    val lines = text.split('\n').toMutableList()
    val lineRange = selectedLineRange(text, value.selection)

    if (linePrefix != null) {
      val allCommented =
        (lineRange.first..lineRange.last).all { idx ->
          val t = lines[idx].trimStart()
          t.isEmpty() || t.startsWith(linePrefix)
        }
      for (idx in lineRange) {
        val line = lines[idx]
        if (line.isBlank()) continue
        if (allCommented) {
          val leading = line.takeWhile { it == ' ' || it == '\t' }
          val rest = line.drop(leading.length)
          val stripped =
            when {
              rest.startsWith("$linePrefix ") -> rest.removePrefix("$linePrefix ")
              rest.startsWith(linePrefix) -> rest.removePrefix(linePrefix)
              else -> rest
            }
          lines[idx] = leading + stripped
        } else {
          val leading = line.takeWhile { it == ' ' || it == '\t' }
          lines[idx] = "$leading$linePrefix ${line.drop(leading.length)}"
        }
      }
    } else if (blockStart != null && blockEnd != null) {
      val allCommented =
        (lineRange.first..lineRange.last).all { idx ->
          val t = lines[idx].trim()
          t.isEmpty() || (t.startsWith(blockStart) && t.endsWith(blockEnd))
        }
      for (idx in lineRange) {
        val line = lines[idx]
        if (line.isBlank()) continue
        val leading = line.takeWhile { it == ' ' || it == '\t' }
        val content = line.drop(leading.length).trimEnd()
        lines[idx] =
          if (allCommented) {
            leading + content.removePrefix(blockStart).removeSuffix(blockEnd).trim()
          } else {
            "$leading$blockStart $content $blockEnd"
          }
      }
    }

    val updated = lines.joinToString("\n")
    val newStart = lineStartOffset(updated, lineRange.first)
    return TextFieldValue(updated, TextRange(newStart.coerceIn(0, updated.length)))
  }

  fun formatJson(text: String, indentMode: IndentMode, minify: Boolean): Result<String> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return Result.success("")
    return try {
      val formatted =
        when {
          trimmed.startsWith("{") -> {
            val obj = JSONObject(trimmed)
            if (minify) obj.toString() else formatWithIndent(obj.toString(2), indentMode)
          }
          trimmed.startsWith("[") -> {
            val arr = JSONArray(trimmed)
            if (minify) arr.toString() else formatWithIndent(arr.toString(2), indentMode)
          }
          else -> return Result.failure(IllegalArgumentException("JSON must start with { or ["))
        }
      Result.success(formatted)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private fun formatWithIndent(twoSpaceJson: String, indentMode: IndentMode): String {
    if (indentMode == IndentMode.SPACES_2) return twoSpaceJson
    return twoSpaceJson.lines().joinToString("\n") { line ->
      val spaces = line.takeWhile { it == ' ' }.length
      val level = spaces / 2
      indentMode.unit.repeat(level) + line.drop(level * 2)
    }
  }

  fun formatXmlOrHtml(text: String, indentMode: IndentMode): Result<String> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return Result.success("")
    // First try strict DOM pretty-printer for valid XML; fall back to tolerant HTML tag indenter
    return try {
      val factory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
      }
      val builder = factory.newDocumentBuilder()
      val doc = builder.parse(InputSource(StringReader(trimmed)))
      val transformer = TransformerFactory.newInstance().newTransformer().apply {
        setOutputProperty(OutputKeys.INDENT, "yes")
        setOutputProperty("{http://xml.apache.org/xslt}indent-amount", indentMode.width.toString())
        if (!trimmed.startsWith("<?xml")) {
          setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes")
        }
      }
      val writer = StringWriter()
      transformer.transform(DOMSource(doc), StreamResult(writer))
      var res = writer.toString().trimEnd()
      if (indentMode == IndentMode.TAB) {
        res =
          res.lines().joinToString("\n") { line ->
            val spaces = line.takeWhile { it == ' ' }.length
            val level = spaces / indentMode.width
            "\t".repeat(level) + line.drop(level * indentMode.width)
          }
      }
      Result.success(res)
    } catch (_: Exception) {
      Result.success(tolerantMarkupIndent(trimmed, indentMode.unit))
    }
  }

  private fun tolerantMarkupIndent(input: String, indentUnit: String): String {
    val voidTags =
      setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr")
    val tokenized =
      input
        .replace(Regex(">\\s+<"), ">\n<")
        .replace(Regex("(<[^!?/][^>]*>)([^<\\n]+)(</[^>]+>)")) { m ->
          "${m.groupValues[1]}${m.groupValues[2].trim()}${m.groupValues[3]}"
        }
    val out = mutableListOf<String>()
    var depth = 0
    for (rawLine in tokenized.lines()) {
      val line = rawLine.trim()
      if (line.isEmpty()) continue
      val isClosing = line.startsWith("</")
      if (isClosing) depth = maxOf(0, depth - 1)
      out.add(indentUnit.repeat(depth) + line)

      val singleLinePair = Regex("^<([a-zA-Z0-9:-]+)\\b[^>]*>.*</\\1>$").matches(line)
      val isCommentOrDecl = line.startsWith("<!") || line.startsWith("<?")
      val isSelfClosing = line.endsWith("/>")
      val tagName = Regex("^<([a-zA-Z0-9:-]+)").find(line)?.groupValues?.get(1)?.lowercase()
      val isVoid = tagName != null && tagName in voidTags
      if (!isClosing && line.startsWith("<") && !singleLinePair && !isCommentOrDecl && !isSelfClosing && !isVoid) {
        depth++
      }
    }
    return out.joinToString("\n")
  }

  fun moveSelectedLines(value: TextFieldValue, direction: Int): TextFieldValue {
    val text = value.text
    val lines = text.split('\n').toMutableList()
    val range = selectedLineRange(text, value.selection)
    if (direction < 0 && range.first == 0) return value
    if (direction > 0 && range.last >= lines.lastIndex) return value

    if (direction < 0) {
      val above = lines.removeAt(range.first - 1)
      lines.add(range.last, above)
    } else {
      val below = lines.removeAt(range.last + 1)
      lines.add(range.first, below)
    }

    val updated = lines.joinToString("\n")
    val newLineIndex = (range.first + direction).coerceIn(0, lines.lastIndex)
    val newPos = lineStartOffset(updated, newLineIndex)
    return TextFieldValue(updated, TextRange(newPos))
  }

  fun duplicateSelectedLines(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val lines = text.split('\n').toMutableList()
    val range = selectedLineRange(text, value.selection)
    val copied = lines.subList(range.first, range.last + 1).toList()
    lines.addAll(range.last + 1, copied)
    val updated = lines.joinToString("\n")
    val newPos = lineStartOffset(updated, range.last + 1)
    return TextFieldValue(updated, TextRange(newPos))
  }

  fun deleteSelectedLines(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val lines = text.split('\n').toMutableList()
    val range = selectedLineRange(text, value.selection)
    for (i in range.last downTo range.first) {
      lines.removeAt(i)
    }
    if (lines.isEmpty()) lines.add("")
    val updated = lines.joinToString("\n")
    val targetLine = range.first.coerceIn(0, lines.lastIndex)
    val newPos = lineStartOffset(updated, targetLine)
    return TextFieldValue(updated, TextRange(newPos))
  }

  fun transformCase(value: TextFieldValue, mode: TextCaseMode): TextFieldValue {
    val text = value.text
    val start = minOf(value.selection.start, value.selection.end).coerceIn(0, text.length)
    val end = maxOf(value.selection.start, value.selection.end).coerceIn(0, text.length)
    val (targetStart, targetEnd) =
      if (start == end) {
        // Apply to current line if no selection
        val range = selectedLineRange(text, value.selection)
        val ls = lineStartOffset(text, range.first)
        val le = lineEndOffset(text, range.last)
        ls to le
      } else {
        start to end
      }
    val slice = text.substring(targetStart, targetEnd)
    val converted =
      when (mode) {
        TextCaseMode.UPPER -> slice.uppercase()
        TextCaseMode.LOWER -> slice.lowercase()
        TextCaseMode.TITLE ->
          slice.lowercase().replace(Regex("\\b\\p{L}")) { it.value.uppercase() }
      }
    val updated = text.replaceRange(targetStart, targetEnd, converted)
    return TextFieldValue(updated, TextRange(targetStart, targetStart + converted.length))
  }

  fun sortLines(value: TextFieldValue, descending: Boolean = false): TextFieldValue {
    return transformSelectedOrAllLines(value) { targetLines ->
      if (descending) targetLines.sortedWith(String.CASE_INSENSITIVE_ORDER).reversed()
      else targetLines.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }
  }

  fun removeDuplicateLines(value: TextFieldValue): TextFieldValue {
    return transformSelectedOrAllLines(value) { targetLines ->
      targetLines.distinct()
    }
  }

  fun trimWhitespace(value: TextFieldValue): TextFieldValue {
    return transformSelectedOrAllLines(value) { targetLines ->
      targetLines.map { it.trim() }
    }
  }

  private fun transformSelectedOrAllLines(
    value: TextFieldValue,
    transform: (List<String>) -> List<String>,
  ): TextFieldValue {
    val text = value.text
    val lines = text.split('\n')
    val range =
      if (value.selection.collapsed) 0..lines.lastIndex
      else selectedLineRange(text, value.selection)
    val before = lines.subList(0, range.first)
    val middle = transform(lines.subList(range.first, range.last + 1))
    val after = lines.subList(range.last + 1, lines.size)
    val updated = (before + middle + after).joinToString("\n")
    return TextFieldValue(updated, TextRange(lineStartOffset(updated, range.first).coerceIn(0, updated.length)))
  }

  fun findMatches(text: String, options: SearchOptions): Result<List<SearchMatch>> {
    if (options.query.isEmpty()) return Result.success(emptyList())
    return try {
      val regexOptions =
        if (options.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
      val pattern =
        when {
          options.useRegex && options.wholeWord -> "\\b(?:${options.query})\\b"
          options.useRegex -> options.query
          options.wholeWord -> "\\b${Regex.escape(options.query)}\\b"
          else -> Regex.escape(options.query)
        }
      val regex = Regex(pattern, regexOptions)
      val matches =
        regex.findAll(text).mapNotNull { m ->
          if (m.range.first <= m.range.last) SearchMatch(m.range.first, m.range.last + 1) else null
        }.toList()
      Result.success(matches)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun replaceSingleMatch(
    text: String,
    match: SearchMatch,
    options: SearchOptions,
  ): Pair<String, Int> {
    val replacement =
      if (options.useRegex) {
        val regexOptions =
          if (options.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        val regex = Regex(options.query, regexOptions)
        val slice = text.substring(match.start, match.end)
        regex.replaceFirst(slice, options.replacement)
      } else {
        options.replacement
      }
    val updated = text.replaceRange(match.start, match.end, replacement)
    return updated to (match.start + replacement.length)
  }

  fun replaceAllMatches(text: String, options: SearchOptions): Result<Pair<String, Int>> {
    if (options.query.isEmpty()) return Result.success(text to 0)
    return try {
      val regexOptions =
        if (options.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
      val pattern =
        when {
          options.useRegex && options.wholeWord -> "\\b(?:${options.query})\\b"
          options.useRegex -> options.query
          options.wholeWord -> "\\b${Regex.escape(options.query)}\\b"
          else -> Regex.escape(options.query)
        }
      val regex = Regex(pattern, regexOptions)
      val count = regex.findAll(text).count()
      val updated =
        if (options.useRegex) {
          regex.replace(text, options.replacement)
        } else {
          regex.replace(text) { Regex.escapeReplacement(options.replacement) }
        }
      Result.success(updated to count)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun computeFoldBlocks(text: String, language: CodeLanguage): List<FoldBlock> {
    val lines = text.split('\n')
    if (lines.size < 2) return emptyList()
    return when (language) {
      CodeLanguage.PYTHON -> computeIndentFoldBlocks(lines)
      CodeLanguage.HTML, CodeLanguage.XML -> computeBraceOrTagFoldBlocks(lines, preferTags = true)
      else -> computeBraceOrTagFoldBlocks(lines, preferTags = false)
    }
  }

  private fun computeBraceOrTagFoldBlocks(lines: List<String>, preferTags: Boolean): List<FoldBlock> {
    val blocks = mutableListOf<FoldBlock>()
    val stack = ArrayDeque<Int>()
    for (lineIdx in lines.indices) {
      val line = lines[lineIdx]
      if (preferTags) {
        val trimmed = line.trim()
        if (trimmed.startsWith("<") &&
          !trimmed.startsWith("</") &&
          !trimmed.startsWith("<!") &&
          !trimmed.startsWith("<?") &&
          !trimmed.endsWith("/>") &&
          !trimmed.contains("</")
        ) {
          stack.addLast(lineIdx)
          continue
        }
        if (trimmed.startsWith("</") && stack.isNotEmpty()) {
          val start = stack.removeLast()
          if (lineIdx > start) {
            blocks.add(FoldBlock(start, lineIdx, lines[start].trim().take(28)))
          }
          continue
        }
      }
      for (ch in line) {
        if (ch == '{') {
          stack.addLast(lineIdx)
        } else if (ch == '}' && stack.isNotEmpty()) {
          val start = stack.removeLast()
          if (lineIdx > start) {
            blocks.add(FoldBlock(start, lineIdx, lines[start].trim().take(28)))
          }
        }
      }
    }
    return blocks.distinctBy { it.startLine }.sortedBy { it.startLine }
  }

  private fun computeIndentFoldBlocks(lines: List<String>): List<FoldBlock> {
    val blocks = mutableListOf<FoldBlock>()
    for (i in lines.indices) {
      val trimmed = lines[i].trimEnd()
      if (!trimmed.endsWith(":")) continue
      val baseIndent = lines[i].takeWhile { it == ' ' || it == '\t' }.length
      var end = i
      for (j in (i + 1) until lines.size) {
        if (lines[j].isBlank()) continue
        val indent = lines[j].takeWhile { it == ' ' || it == '\t' }.length
        if (indent <= baseIndent) break
        end = j
      }
      if (end > i) {
        blocks.add(FoldBlock(i, end, trimmed.trim().take(28)))
      }
    }
    return blocks
  }

  fun computeStats(text: String, encoding: TextEncoding): EditorStats {
    val linesList = if (text.isEmpty()) listOf("") else text.split('\n')
    val totalLines = linesList.size
    val blankLines = linesList.count { it.isBlank() }
    val codeLines = totalLines - blankLines
    val words =
      if (text.isBlank()) 0
      else text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
    val charsWithSpaces = text.length
    val charsWithoutSpaces = text.count { !it.isWhitespace() }
    val paragraphs =
      if (text.isBlank()) 0
      else text.trim().split(Regex("(?:\\r?\\n){2,}")).count { it.isNotBlank() }
    val bytes = text.toByteArray(encoding.charset).size
    val totalSeconds = ceil((words / 200.0) * 60.0).toInt()
    val readingTime =
      when {
        words == 0 -> "0 sec"
        totalSeconds < 60 -> "$totalSeconds sec"
        else -> {
          val min = totalSeconds / 60
          val sec = totalSeconds % 60
          if (sec == 0) "$min min" else "$min min $sec sec"
        }
      }
    return EditorStats(
      lines = totalLines,
      blankLines = blankLines,
      codeLines = codeLines,
      words = words,
      charsWithSpaces = charsWithSpaces,
      charsWithoutSpaces = charsWithoutSpaces,
      paragraphs = paragraphs,
      byteCount = bytes,
      readingTimeText = readingTime,
    )
  }

  fun selectedLineRange(text: String, selection: TextRange): IntRange {
    val lineStarts = SyntaxHighlighter.buildLineStarts(text)
    val s = minOf(selection.start, selection.end).coerceIn(0, text.length)
    val e = maxOf(selection.start, selection.end).coerceIn(0, text.length)
    val startLine = SyntaxHighlighter.findLineForOffset(lineStarts, s)
    val endOffset = if (e > s && text.getOrNull(e - 1) == '\n') e - 1 else e
    val endLine = SyntaxHighlighter.findLineForOffset(lineStarts, endOffset)
    return startLine..maxOf(startLine, endLine)
  }

  fun lineStartOffset(text: String, lineIndex: Int): Int {
    if (lineIndex <= 0) return 0
    var current = 0
    for (i in text.indices) {
      if (text[i] == '\n') {
        current++
        if (current == lineIndex) return i + 1
      }
    }
    return text.length
  }

  fun lineEndOffset(text: String, lineIndex: Int): Int {
    val start = lineStartOffset(text, lineIndex)
    val nextNl = text.indexOf('\n', start)
    return if (nextNl == -1) text.length else nextNl
  }
}
