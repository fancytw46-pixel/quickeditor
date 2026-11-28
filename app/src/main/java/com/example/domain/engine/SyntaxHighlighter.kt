package com.example.domain.engine

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import com.example.domain.model.CodeLanguage
import com.example.domain.model.ColorOccurrence
import com.example.domain.model.EditorThemePalette
import com.example.domain.model.FoldBlock
import com.example.domain.model.SearchMatch

object SyntaxHighlighter {

  private val KOTLIN_KEYWORDS =
    setOf(
      "package", "import", "class", "interface", "object", "fun", "val", "var", "if", "else",
      "when", "for", "while", "do", "return", "break", "continue", "try", "catch", "finally",
      "throw", "in", "is", "as", "null", "true", "false", "this", "super", "private", "public",
      "protected", "internal", "open", "abstract", "override", "data", "sealed", "enum", "companion",
      "suspend", "inline", "lateinit", "by", "init", "constructor", "typealias", "vararg", "out",
    )

  private val JAVA_KEYWORDS =
    setOf(
      "package", "import", "class", "interface", "enum", "extends", "implements", "public",
      "private", "protected", "static", "final", "abstract", "synchronized", "volatile", "void",
      "boolean", "byte", "short", "int", "long", "float", "double", "char", "if", "else", "switch",
      "case", "default", "for", "while", "do", "return", "break", "continue", "try", "catch",
      "finally", "throw", "throws", "new", "this", "super", "null", "true", "false", "instanceof",
    )

  private val PYTHON_KEYWORDS =
    setOf(
      "def", "class", "if", "elif", "else", "for", "while", "break", "continue", "return", "yield",
      "import", "from", "as", "pass", "try", "except", "finally", "raise", "with", "lambda", "and",
      "or", "not", "in", "is", "None", "True", "False", "global", "nonlocal", "assert", "async",
      "await", "del",
    )

  private val JS_KEYWORDS =
    setOf(
      "const", "let", "var", "function", "return", "if", "else", "switch", "case", "default", "for",
      "while", "do", "break", "continue", "try", "catch", "finally", "throw", "class", "extends",
      "super", "new", "this", "import", "export", "from", "async", "await", "yield", "typeof",
      "instanceof", "in", "of", "null", "undefined", "true", "false", "interface", "type",
    )

  private val SQL_KEYWORDS =
    setOf(
      "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE",
      "TABLE", "ALTER", "DROP", "INDEX", "VIEW", "JOIN", "INNER", "LEFT", "RIGHT", "FULL", "ON",
      "GROUP", "BY", "ORDER", "ASC", "DESC", "HAVING", "LIMIT", "OFFSET", "UNION", "ALL", "AS",
      "AND", "OR", "NOT", "NULL", "IS", "IN", "LIKE", "BETWEEN", "EXISTS", "DISTINCT", "COUNT",
      "SUM", "AVG", "MIN", "MAX", "PRIMARY", "KEY", "FOREIGN", "REFERENCES", "DEFAULT", "BEGIN",
      "COMMIT", "ROLLBACK",
    )

  private val CSS_AT_OR_KEYWORDS =
    setOf(
      "important", "media", "import", "keyframes", "font-face", "supports", "root", "hover",
      "active", "focus", "before", "after", "flex", "grid", "block", "inline", "none", "auto",
      "solid", "relative", "absolute", "fixed", "sticky", "center", "inherit", "transparent",
    )

  private val HEX_COLOR_REGEX = Regex("#(?:[0-9a-fA-F]{8}|[0-9a-fA-F]{6}|[0-9a-fA-F]{3})\\b")

  fun findMatchingBracketPair(text: String, cursorOffset: Int): Pair<Int, Int>? {
    if (text.isEmpty()) return null
    val candidates = listOf(cursorOffset - 1, cursorOffset).filter { it in text.indices }
    for (pos in candidates) {
      val ch = text[pos]
      val match =
        when (ch) {
          '(' -> findForward(text, pos, '(', ')')
          '[' -> findForward(text, pos, '[', ']')
          '{' -> findForward(text, pos, '{', '}')
          '<' -> findForward(text, pos, '<', '>')
          ')' -> findBackward(text, pos, '(', ')')
          ']' -> findBackward(text, pos, '[', ']')
          '}' -> findBackward(text, pos, '{', '}')
          '>' -> findBackward(text, pos, '<', '>')
          else -> null
        }
      if (match != null) return pos to match
    }
    return null
  }

  private fun findForward(text: String, start: Int, open: Char, close: Char): Int? {
    var depth = 0
    val limit = minOf(text.length, start + 20_000)
    for (i in start until limit) {
      when (text[i]) {
        open -> depth++
        close -> {
          depth--
          if (depth == 0) return i
        }
      }
    }
    return null
  }

  private fun findBackward(text: String, start: Int, open: Char, close: Char): Int? {
    var depth = 0
    val limit = maxOf(0, start - 20_000)
    for (i in start downTo limit) {
      when (text[i]) {
        close -> depth++
        open -> {
          depth--
          if (depth == 0) return i
        }
      }
    }
    return null
  }

  fun detectColors(text: String): List<ColorOccurrence> {
    val lineStarts = buildLineStarts(text)
    return HEX_COLOR_REGEX.findAll(text).mapNotNull { m ->
      val parsed = parseHexColor(m.value) ?: return@mapNotNull null
      val line = findLineForOffset(lineStarts, m.range.first) + 1
      ColorOccurrence(
        hexText = m.value,
        color = parsed,
        startOffset = m.range.first,
        endOffset = m.range.last + 1,
        lineNumber = line,
      )
    }.toList()
  }

  fun parseHexColor(hex: String): Color? {
    val clean = hex.removePrefix("#")
    return try {
      when (clean.length) {
        3 -> {
          val r = clean[0].toString().repeat(2).toInt(16)
          val g = clean[1].toString().repeat(2).toInt(16)
          val b = clean[2].toString().repeat(2).toInt(16)
          Color(r, g, b, 255)
        }
        6 -> {
          val value = clean.toLong(16) or 0xFF000000L
          Color(value)
        }
        8 -> {
          val value = clean.toLong(16)
          Color(value)
        }
        else -> null
      }
    } catch (_: NumberFormatException) {
      null
    }
  }

  fun highlight(
    text: String,
    language: CodeLanguage,
    palette: EditorThemePalette,
    showInvisibles: Boolean,
    bracketPair: Pair<Int, Int>?,
    searchMatches: List<SearchMatch>,
    activeMatchIndex: Int,
    syntaxIssues: List<SyntaxIssue> = emptyList(),
  ): AnnotatedString {
    val displayChars =
      if (!showInvisibles) {
        text
      } else {
        buildString(text.length) {
          for (ch in text) {
            when (ch) {
              ' ' -> append('·')
              '\t' -> append('→')
              else -> append(ch)
            }
          }
        }
      }

    return buildAnnotatedString {
      append(displayChars)

      if (showInvisibles) {
        val invisibleColor = palette.gutterText.copy(alpha = 0.55f)
        for (i in text.indices) {
          if (text[i] == ' ' || text[i] == '\t') {
            addStyle(SpanStyle(color = invisibleColor), i, i + 1)
          }
        }
      }

      if (text.length <= 150_000) {
        applyLanguageTokens(text, language, palette, this)
      }

      // Inline hex color preview badges
      for (match in HEX_COLOR_REGEX.findAll(text)) {
        val parsed = parseHexColor(match.value) ?: continue
        val fg = if (parsed.luminance() > 0.55f) Color.Black else Color.White
        addStyle(
          SpanStyle(
            background = parsed,
            color = fg,
            fontWeight = FontWeight.Medium,
          ),
          match.range.first,
          match.range.last + 1,
        )
      }

      // Matching bracket highlight
      if (bracketPair != null) {
        val (first, second) = bracketPair
        val style =
          SpanStyle(
            background = palette.bracketMatchBackground,
            color = palette.accent,
            fontWeight = FontWeight.Bold,
            textDecoration = TextDecoration.Underline,
          )
        if (first in text.indices) addStyle(style, first, first + 1)
        if (second in text.indices) addStyle(style, second, second + 1)
      }

      // Syntax error span highlight (only the erroneous part, never the whole document)
      val errorTextColor = if (palette.isDark) Color(0xFFFF6B6B) else Color(0xFFDC2626)
      val errorBgColor = Color(0x36EF4444)
      for (issue in syntaxIssues) {
        if (issue.startOffset in 0 until issue.endOffset && issue.endOffset <= text.length) {
          addStyle(
            SpanStyle(
              color = errorTextColor,
              background = errorBgColor,
              textDecoration = TextDecoration.Underline,
              fontWeight = FontWeight.Medium,
            ),
            issue.startOffset,
            issue.endOffset,
          )
        }
      }

      // Search matches highlight
      searchMatches.forEachIndexed { idx, m ->
        if (m.start in 0 until m.end && m.end <= text.length) {
          val bg =
            if (idx == activeMatchIndex) palette.accent.copy(alpha = 0.45f)
            else palette.operatorColor.copy(alpha = 0.25f)
          addStyle(SpanStyle(background = bg), m.start, m.end)
        }
      }
    }
  }

  private fun applyLanguageTokens(
    text: String,
    language: CodeLanguage,
    palette: EditorThemePalette,
    builder: AnnotatedString.Builder,
  ) {
    when (language) {
      CodeLanguage.PLAIN_TEXT -> Unit
      CodeLanguage.MARKDOWN -> highlightMarkdown(text, palette, builder)
      CodeLanguage.HTML, CodeLanguage.XML -> highlightMarkup(text, palette, builder)
      CodeLanguage.JSON -> highlightJson(text, palette, builder)
      CodeLanguage.CSS -> highlightCss(text, palette, builder)
      CodeLanguage.SQL -> highlightCode(text, SQL_KEYWORDS, palette, builder, sqlMode = true)
      CodeLanguage.PYTHON -> highlightCode(text, PYTHON_KEYWORDS, palette, builder, pythonMode = true)
      CodeLanguage.KOTLIN -> highlightCode(text, KOTLIN_KEYWORDS, palette, builder)
      CodeLanguage.JAVA -> highlightCode(text, JAVA_KEYWORDS, palette, builder)
      CodeLanguage.JAVASCRIPT -> highlightCode(text, JS_KEYWORDS, palette, builder)
    }
  }

  private fun highlightCode(
    text: String,
    keywords: Set<String>,
    palette: EditorThemePalette,
    builder: AnnotatedString.Builder,
    pythonMode: Boolean = false,
    sqlMode: Boolean = false,
  ) {
    val n = text.length
    var i = 0
    while (i < n) {
      val ch = text[i]

      // Line comments
      if ((!pythonMode && !sqlMode && ch == '/' && i + 1 < n && text[i + 1] == '/') ||
        (pythonMode && ch == '#') ||
        (sqlMode && ch == '-' && i + 1 < n && text[i + 1] == '-')
      ) {
        val end = text.indexOf('\n', i).let { if (it == -1) n else it }
        builder.addStyle(
          SpanStyle(color = palette.commentColor, fontStyle = FontStyle.Italic),
          i,
          end,
        )
        i = end
        continue
      }

      // Block comments /* ... */
      if (!pythonMode && ch == '/' && i + 1 < n && text[i + 1] == '*') {
        val end = text.indexOf("*/", i + 2).let { if (it == -1) n else it + 2 }
        builder.addStyle(
          SpanStyle(color = palette.commentColor, fontStyle = FontStyle.Italic),
          i,
          end,
        )
        i = end
        continue
      }

      // Annotations / decorators
      if (ch == '@') {
        var j = i + 1
        while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
        if (j > i + 1) {
          builder.addStyle(SpanStyle(color = palette.operatorColor), i, j)
          i = j
          continue
        }
      }

      // Strings ("...", '...', `...`)
      if (ch == '"' || ch == '\'' || ch == '`') {
        val quote = ch
        // Triple quote support
        if (i + 2 < n && text[i + 1] == quote && text[i + 2] == quote) {
          val triple = "$quote$quote$quote"
          val closeIdx = text.indexOf(triple, i + 3)
          val end = if (closeIdx == -1) n else closeIdx + 3
          builder.addStyle(SpanStyle(color = palette.stringColor), i, end)
          i = end
          continue
        }
        var j = i + 1
        while (j < n) {
          val c = text[j]
          if (c == '\\' && j + 1 < n) {
            j += 2
            continue
          }
          if (c == quote || (c == '\n' && quote != '`')) {
            if (c == quote) j++
            break
          }
          j++
        }
        builder.addStyle(SpanStyle(color = palette.stringColor), i, j)
        i = j
        continue
      }

      // Numbers
      if (ch.isDigit() && (i == 0 || !text[i - 1].isLetterOrDigit())) {
        var j = i + 1
        while (
          j < n &&
            (text[j].isLetterOrDigit() || text[j] == '.' || text[j] == '_' || text[j] == 'x')
        ) {
          j++
        }
        builder.addStyle(SpanStyle(color = palette.numberColor), i, j)
        i = j
        continue
      }

      // Identifiers / Keywords / Types / Function calls
      if (ch.isLetter() || ch == '_') {
        var j = i + 1
        while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
        val word = text.substring(i, j)
        val isKeyword = if (sqlMode) word.uppercase() in keywords else word in keywords
        when {
          isKeyword -> {
            builder.addStyle(
              SpanStyle(color = palette.keywordColor, fontWeight = FontWeight.SemiBold),
              i,
              j,
            )
          }
          j < n && text[j] == '(' -> {
            builder.addStyle(SpanStyle(color = palette.functionColor), i, j)
          }
          word.first().isUpperCase() -> {
            builder.addStyle(SpanStyle(color = palette.typeColor), i, j)
          }
        }
        i = j
        continue
      }

      // Operators
      if (ch in "+-*/%=!<>&|^~?:") {
        builder.addStyle(SpanStyle(color = palette.operatorColor), i, i + 1)
      }
      i++
    }
  }

  private fun highlightJson(
    text: String,
    palette: EditorThemePalette,
    builder: AnnotatedString.Builder,
  ) {
    val n = text.length
    var i = 0
    while (i < n) {
      val ch = text[i]
      if (ch == '"') {
        var j = i + 1
        while (j < n) {
          if (text[j] == '\\' && j + 1 < n) {
            j += 2
            continue
          }
          if (text[j] == '"') {
            j++
            break
          }
          if (text[j] == '\n') break
          j++
        }
        var k = j
        while (k < n && text[k].isWhitespace()) k++
        val isKey = k < n && text[k] == ':'
        val color = if (isKey) palette.typeColor else palette.stringColor
        builder.addStyle(SpanStyle(color = color), i, j)
        i = j
        continue
      }
      if (ch.isDigit() || (ch == '-' && i + 1 < n && text[i + 1].isDigit())) {
        var j = i + 1
        while (j < n && (text[j].isDigit() || text[j] in ".eE+-")) j++
        builder.addStyle(SpanStyle(color = palette.numberColor), i, j)
        i = j
        continue
      }
      if (ch.isLetter()) {
        var j = i + 1
        while (j < n && text[j].isLetter()) j++
        val word = text.substring(i, j)
        if (word == "true" || word == "false" || word == "null") {
          builder.addStyle(
            SpanStyle(color = palette.keywordColor, fontWeight = FontWeight.SemiBold),
            i,
            j,
          )
        }
        i = j
        continue
      }
      i++
    }
  }

  private fun highlightMarkup(
    text: String,
    palette: EditorThemePalette,
    builder: AnnotatedString.Builder,
  ) {
    val n = text.length
    var i = 0
    while (i < n) {
      if (text.startsWith("<!--", i)) {
        val end = text.indexOf("-->", i + 4).let { if (it == -1) n else it + 3 }
        builder.addStyle(
          SpanStyle(color = palette.commentColor, fontStyle = FontStyle.Italic),
          i,
          end,
        )
        i = end
        continue
      }
      if (text[i] == '<') {
        val close = text.indexOf('>', i + 1).let { if (it == -1) n else it + 1 }
        // Tag brackets and tag name
        var j = i + 1
        if (j < close && (text[j] == '/' || text[j] == '!' || text[j] == '?')) j++
        val nameStart = j
        while (j < close && !text[j].isWhitespace() && text[j] !in "/>") j++
        builder.addStyle(SpanStyle(color = palette.gutterText), i, nameStart)
        if (j > nameStart) {
          builder.addStyle(
            SpanStyle(color = palette.tagColor, fontWeight = FontWeight.SemiBold),
            nameStart,
            j,
          )
        }
        // Attributes & quoted values inside tag
        var k = j
        while (k < close) {
          val c = text[k]
          if (c == '"' || c == '\'') {
            val q = c
            var qEnd = k + 1
            while (qEnd < close && text[qEnd] != q) qEnd++
            if (qEnd < close) qEnd++
            builder.addStyle(SpanStyle(color = palette.stringColor), k, qEnd)
            k = qEnd
            continue
          }
          if (c.isLetter() || c == ':' || c == '-') {
            var aEnd = k + 1
            while (aEnd < close && (text[aEnd].isLetterOrDigit() || text[aEnd] in ":-_")) aEnd++
            builder.addStyle(SpanStyle(color = palette.typeColor), k, aEnd)
            k = aEnd
            continue
          }
          k++
        }
        i = close
        continue
      }
      i++
    }
  }

  private fun highlightCss(
    text: String,
    palette: EditorThemePalette,
    builder: AnnotatedString.Builder,
  ) {
    val n = text.length
    var i = 0
    while (i < n) {
      val ch = text[i]
      if (ch == '/' && i + 1 < n && text[i + 1] == '*') {
        val end = text.indexOf("*/", i + 2).let { if (it == -1) n else it + 2 }
        builder.addStyle(
          SpanStyle(color = palette.commentColor, fontStyle = FontStyle.Italic),
          i,
          end,
        )
        i = end
        continue
      }
      if (ch == '"' || ch == '\'') {
        val q = ch
        var j = i + 1
        while (j < n && text[j] != q && text[j] != '\n') j++
        if (j < n && text[j] == q) j++
        builder.addStyle(SpanStyle(color = palette.stringColor), i, j)
        i = j
        continue
      }
      if (ch == '.' || ch == '#' || ch == '@') {
        var j = i + 1
        while (j < n && (text[j].isLetterOrDigit() || text[j] in "-_")) j++
        if (j > i + 1 && !(ch == '#' && HEX_COLOR_REGEX.matches(text.substring(i, j)))) {
          builder.addStyle(SpanStyle(color = palette.functionColor), i, j)
          i = j
          continue
        }
      }
      if (ch.isDigit()) {
        var j = i + 1
        while (j < n && (text[j].isLetterOrDigit() || text[j] in ".%")) j++
        builder.addStyle(SpanStyle(color = palette.numberColor), i, j)
        i = j
        continue
      }
      if (ch.isLetter() || ch == '-') {
        var j = i + 1
        while (j < n && (text[j].isLetterOrDigit() || text[j] == '-')) j++
        val word = text.substring(i, j)
        var k = j
        while (k < n && text[k] == ' ') k++
        when {
          k < n && text[k] == ':' -> builder.addStyle(SpanStyle(color = palette.typeColor), i, j)
          word in CSS_AT_OR_KEYWORDS -> builder.addStyle(SpanStyle(color = palette.keywordColor), i, j)
        }
        i = j
        continue
      }
      i++
    }
  }

  private fun highlightMarkdown(
    text: String,
    palette: EditorThemePalette,
    builder: AnnotatedString.Builder,
  ) {
    var idx = 0
    var inFence = false
    val lines = text.split('\n')
    for (line in lines) {
      val lineStart = idx
      val lineEnd = lineStart + line.length
      val trimmed = line.trimStart()
      when {
        trimmed.startsWith("```") -> {
          inFence = !inFence
          builder.addStyle(SpanStyle(color = palette.commentColor), lineStart, lineEnd)
        }
        inFence -> {
          builder.addStyle(SpanStyle(color = palette.stringColor), lineStart, lineEnd)
        }
        trimmed.startsWith("#") -> {
          builder.addStyle(
            SpanStyle(color = palette.keywordColor, fontWeight = FontWeight.Bold),
            lineStart,
            lineEnd,
          )
        }
        trimmed.startsWith(">") -> {
          builder.addStyle(
            SpanStyle(color = palette.commentColor, fontStyle = FontStyle.Italic),
            lineStart,
            lineEnd,
          )
        }
        trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.matches(Regex("^\\d+\\.\\s.*")) -> {
          val markerEnd = lineStart + (line.length - trimmed.length) + 2
          builder.addStyle(
            SpanStyle(color = palette.operatorColor, fontWeight = FontWeight.Bold),
            lineStart,
            minOf(markerEnd, lineEnd),
          )
        }
      }
      // Inline code `...`
      if (!inFence) {
        Regex("`[^`]+`").findAll(line).forEach { m ->
          builder.addStyle(
            SpanStyle(color = palette.stringColor, background = palette.surfaceVariant),
            lineStart + m.range.first,
            lineStart + m.range.last + 1,
          )
        }
        Regex("\\*\\*[^*]+\\*\\*").findAll(line).forEach { m ->
          builder.addStyle(
            SpanStyle(fontWeight = FontWeight.Bold, color = palette.functionColor),
            lineStart + m.range.first,
            lineStart + m.range.last + 1,
          )
        }
        Regex("\\[[^\\]]+\\]\\([^)]+\\)").findAll(line).forEach { m ->
          builder.addStyle(
            SpanStyle(color = palette.typeColor, textDecoration = TextDecoration.Underline),
            lineStart + m.range.first,
            lineStart + m.range.last + 1,
          )
        }
      }
      idx = lineEnd + 1
    }
  }

  fun buildLineStarts(text: String): IntArray {
    val count = text.count { it == '\n' } + 1
    val starts = IntArray(count)
    var line = 0
    starts[0] = 0
    for (i in text.indices) {
      if (text[i] == '\n') {
        line++
        starts[line] = i + 1
      }
    }
    return starts
  }

  fun findLineForOffset(lineStarts: IntArray, offset: Int): Int {
    var lo = 0
    var hi = lineStarts.lastIndex
    while (lo <= hi) {
      val mid = (lo + hi) ushr 1
      if (lineStarts[mid] <= offset) {
        lo = mid + 1
      } else {
        hi = mid - 1
      }
    }
    return maxOf(0, hi)
  }
}

class EditorVisualTransformation(
  private val language: CodeLanguage,
  private val palette: EditorThemePalette,
  private val showInvisibles: Boolean,
  private val bracketPair: Pair<Int, Int>?,
  private val searchMatches: List<SearchMatch>,
  private val activeMatchIndex: Int,
  private val foldBlocks: List<FoldBlock>,
  private val foldedStartLines: Set<Int>,
  private val syntaxIssues: List<SyntaxIssue> = emptyList(),
) : VisualTransformation {

  override fun filter(text: AnnotatedString): TransformedText {
    val raw = text.text
    val highlighted =
      SyntaxHighlighter.highlight(
        text = raw,
        language = language,
        palette = palette,
        showInvisibles = showInvisibles,
        bracketPair = bracketPair,
        searchMatches = searchMatches,
        activeMatchIndex = activeMatchIndex,
        syntaxIssues = syntaxIssues,
      )

    if (foldedStartLines.isEmpty() || foldBlocks.isEmpty()) {
      return TransformedText(highlighted, OffsetMapping.Identity)
    }

    val collapsed = resolveNonOverlappingCollapsed(foldBlocks, foldedStartLines)
    if (collapsed.isEmpty()) {
      return TransformedText(highlighted, OffsetMapping.Identity)
    }

    val lineStarts = SyntaxHighlighter.buildLineStarts(raw)
    val segments = mutableListOf<FoldSegment>()
    val resultBuilder = AnnotatedString.Builder()
    var cursor = 0

    for (block in collapsed) {
      if (block.startLine !in lineStarts.indices || block.endLine !in lineStarts.indices) continue
      // Hide from end of startLine (starting at the '\n' after startLine) through end of endLine
      val startLineNextStart =
        if (block.startLine + 1 < lineStarts.size) lineStarts[block.startLine + 1] else raw.length
      val hideStart = (startLineNextStart - 1).coerceIn(0, raw.length)
      val hideEnd =
        if (block.endLine + 1 < lineStarts.size) (lineStarts[block.endLine + 1] - 1).coerceIn(0, raw.length)
        else raw.length

      if (hideStart < cursor || hideEnd <= hideStart) continue

      if (hideStart > cursor) {
        resultBuilder.append(highlighted.subSequence(cursor, hideStart))
      }

      val hiddenLines = block.endLine - block.startLine
      val placeholder = "  ⋯ [$hiddenLines lines]"
      val tStart = resultBuilder.length
      resultBuilder.pushStyle(
        SpanStyle(
          color = palette.accent,
          background = palette.surfaceVariant,
          fontWeight = FontWeight.Medium,
        )
      )
      resultBuilder.append(placeholder)
      resultBuilder.pop()
      val tEnd = resultBuilder.length

      segments.add(
        FoldSegment(
          origStart = hideStart,
          origEnd = hideEnd,
          transStart = tStart,
          transEnd = tEnd,
        )
      )
      cursor = hideEnd
    }

    if (cursor < raw.length) {
      resultBuilder.append(highlighted.subSequence(cursor, raw.length))
    }

    val transformed = resultBuilder.toAnnotatedString()
    val mapping = FoldOffsetMapping(raw.length, transformed.length, segments)
    return TransformedText(transformed, mapping)
  }

  private fun resolveNonOverlappingCollapsed(
    blocks: List<FoldBlock>,
    foldedStartLines: Set<Int>,
  ): List<FoldBlock> {
    val active = blocks.filter { it.startLine in foldedStartLines }.sortedBy { it.startLine }
    val out = mutableListOf<FoldBlock>()
    var coveredUntil = -1
    for (b in active) {
      if (b.startLine > coveredUntil) {
        out.add(b)
        coveredUntil = b.endLine
      }
    }
    return out
  }

  data class FoldSegment(
    val origStart: Int,
    val origEnd: Int,
    val transStart: Int,
    val transEnd: Int,
  )

  class FoldOffsetMapping(
    private val origLength: Int,
    private val transLength: Int,
    private val segments: List<FoldSegment>,
  ) : OffsetMapping {

    override fun originalToTransformed(offset: Int): Int {
      val clamped = offset.coerceIn(0, origLength)
      var delta = 0
      for (seg in segments) {
        if (clamped < seg.origStart) {
          return (clamped + delta).coerceIn(0, transLength)
        }
        if (clamped <= seg.origEnd) {
          return if (clamped == seg.origStart) seg.transStart.coerceIn(0, transLength)
          else seg.transEnd.coerceIn(0, transLength)
        }
        delta += (seg.transEnd - seg.transStart) - (seg.origEnd - seg.origStart)
      }
      return (clamped + delta).coerceIn(0, transLength)
    }

    override fun transformedToOriginal(offset: Int): Int {
      val clamped = offset.coerceIn(0, transLength)
      var delta = 0
      for (seg in segments) {
        if (clamped < seg.transStart) {
          return (clamped - delta).coerceIn(0, origLength)
        }
        if (clamped <= seg.transEnd) {
          return if (clamped == seg.transEnd) seg.origEnd.coerceIn(0, origLength)
          else seg.origStart.coerceIn(0, origLength)
        }
        delta += (seg.transEnd - seg.transStart) - (seg.origEnd - seg.origStart)
      }
      return (clamped - delta).coerceIn(0, origLength)
    }
  }
}
