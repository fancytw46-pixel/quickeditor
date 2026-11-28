package com.example.domain.engine

import com.example.domain.model.CodeLanguage

data class SyntaxQuickFix(
  val label: String,
  val replaceStart: Int,
  val replaceEnd: Int,
  val replacement: String,
  val newCursorOffset: Int? = null,
)

data class SyntaxIssue(
  val id: String,
  val startOffset: Int,
  val endOffset: Int,
  val lineNumber: Int,
  val message: String,
  val quickFix: SyntaxQuickFix? = null,
)

object SyntaxDiagnosticsEngine {

  private val KOTLIN_TYPOS =
    mapOf(
      "fucn" to "fun",
      "retrun" to "return",
      "retun" to "return",
      "improt" to "import",
      "pacakge" to "package",
      "calss" to "class",
      "pritnln" to "println",
      "printn" to "println",
      "pritn" to "print",
      "ovveride" to "override",
      "overide" to "override",
      "compnaion" to "companion",
      "ture" to "true",
      "flase" to "false",
    )

  private val JAVA_TYPOS =
    mapOf(
      "pubilc" to "public",
      "pubic" to "public",
      "privte" to "private",
      "statci" to "static",
      "voide" to "void",
      "retrun" to "return",
      "retun" to "return",
      "improt" to "import",
      "pacakge" to "package",
      "calss" to "class",
      "Sring" to "String",
      "Strign" to "String",
      "pritnln" to "println",
      "printn" to "println",
      "ture" to "true",
      "flase" to "false",
    )

  private val JS_TYPOS =
    mapOf(
      "fucntion" to "function",
      "funciton" to "function",
      "functoin" to "function",
      "funtion" to "function",
      "cosnt" to "const",
      "cnst" to "const",
      "consle" to "console",
      "consoel" to "console",
      "retrun" to "return",
      "retun" to "return",
      "improt" to "import",
      "exprot" to "export",
      "documnet" to "document",
      "windwo" to "window",
      "undefiend" to "undefined",
      "ture" to "true",
      "flase" to "false",
    )

  private val PYTHON_TYPOS =
    mapOf(
      "dfe" to "def",
      "improt" to "import",
      "retrun" to "return",
      "retun" to "return",
      "pritn" to "print",
      "prnit" to "print",
      "calss" to "class",
      "ture" to "True",
      "flase" to "False",
      "true" to "True",
      "false" to "False",
      "null" to "None",
    )

  private val SQL_TYPOS =
    mapOf(
      "SLECT" to "SELECT",
      "SELET" to "SELECT",
      "SELCT" to "SELECT",
      "FRMO" to "FROM",
      "FOMR" to "FROM",
      "WHER" to "WHERE",
      "WHRE" to "WHERE",
      "INSRET" to "INSERT",
      "INSRT" to "INSERT",
      "UPADTE" to "UPDATE",
      "UPDAT" to "UPDATE",
      "DELET" to "DELETE",
      "DELTE" to "DELETE",
      "GROPU" to "GROUP",
      "ORDR" to "ORDER",
      "TABEL" to "TABLE",
      "CREAT" to "CREATE",
      "VALUSE" to "VALUES",
    )

  private val HTML_VOID_TAGS =
    setOf(
      "area", "base", "br", "col", "embed", "hr", "img", "input",
      "link", "meta", "param", "source", "track", "wbr",
    )

  fun analyze(text: String, language: CodeLanguage): List<SyntaxIssue> {
    if (text.isBlank() || text.length > 150_000) return emptyList()
    val lineStarts = SyntaxHighlighter.buildLineStarts(text)
    val rawIssues =
      when (language) {
        CodeLanguage.PLAIN_TEXT -> emptyList()
        CodeLanguage.JSON -> analyzeJson(text, lineStarts)
        CodeLanguage.KOTLIN -> analyzeCStyle(text, lineStarts, KOTLIN_TYPOS, requireSemicolons = false)
        CodeLanguage.JAVA -> analyzeCStyle(text, lineStarts, JAVA_TYPOS, requireSemicolons = true)
        CodeLanguage.JAVASCRIPT -> analyzeCStyle(text, lineStarts, JS_TYPOS, requireSemicolons = false)
        CodeLanguage.PYTHON -> analyzePython(text, lineStarts)
        CodeLanguage.HTML -> analyzeMarkup(text, lineStarts, isHtml = true)
        CodeLanguage.XML -> analyzeMarkup(text, lineStarts, isHtml = false)
        CodeLanguage.CSS -> analyzeCss(text, lineStarts)
        CodeLanguage.SQL -> analyzeSql(text, lineStarts)
        CodeLanguage.MARKDOWN -> analyzeMarkdown(text, lineStarts)
      }
    return rawIssues
      .map { issue ->
        val start = issue.startOffset.coerceIn(0, text.length)
        val end = issue.endOffset.coerceIn(start, text.length)
        // Ensure a visible 1-char span when an error points at EOF/empty position
        val visualStart =
          if (start == end && start > 0) start - 1 else start
        val visualEnd =
          if (visualStart == end && end < text.length) end + 1 else end
        issue.copy(startOffset = visualStart, endOffset = visualEnd)
      }
      .distinctBy { it.startOffset to it.endOffset }
      .sortedBy { it.startOffset }
      .take(40)
  }

  private fun analyzeCStyle(
    text: String,
    lineStarts: IntArray,
    typoMap: Map<String, String>,
    requireSemicolons: Boolean,
  ): List<SyntaxIssue> {
    val issues = mutableListOf<SyntaxIssue>()
    val n = text.length
    val bracketStack = ArrayDeque<Pair<Char, Int>>()
    var i = 0

    while (i < n) {
      val ch = text[i]

      // Line comment
      if (ch == '/' && i + 1 < n && text[i + 1] == '/') {
        val end = text.indexOf('\n', i).let { if (it == -1) n else it }
        i = end + 1
        continue
      }

      // Block comment
      if (ch == '/' && i + 1 < n && text[i + 1] == '*') {
        val close = text.indexOf("*/", i + 2)
        if (close == -1) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "block_comment_$i",
              startOffset = i,
              endOffset = i + 2,
              lineNumber = line,
              message = "Unclosed block comment '/*'",
              quickFix =
                SyntaxQuickFix(
                  label = "Close with '*/'",
                  replaceStart = n,
                  replaceEnd = n,
                  replacement = " */",
                ),
            )
          )
          break
        }
        i = close + 2
        continue
      }

      // Strings / chars
      if (ch == '"' || ch == '\'' || ch == '`') {
        val quote = ch
        if (i + 2 < n && text[i + 1] == quote && text[i + 2] == quote) {
          val triple = "$quote$quote$quote"
          val close = text.indexOf(triple, i + 3)
          if (close == -1) {
            val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
            issues.add(
              SyntaxIssue(
                id = "triple_str_$i",
                startOffset = i,
                endOffset = minOf(n, i + 3),
                lineNumber = line,
                message = "Unclosed multiline string $triple",
                quickFix =
                  SyntaxQuickFix(
                    label = "Close with $triple",
                    replaceStart = n,
                    replaceEnd = n,
                    replacement = triple,
                  ),
              )
            )
            break
          }
          i = close + 3
          continue
        }

        var j = i + 1
        var closed = false
        while (j < n) {
          val c = text[j]
          if (c == '\\' && j + 1 < n) {
            j += 2
            continue
          }
          if (c == quote) {
            closed = true
            j++
            break
          }
          if (c == '\n' && quote != '`') {
            break
          }
          j++
        }
        if (!closed) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          val tokenEnd = j.coerceAtLeast(i + 1)
          issues.add(
            SyntaxIssue(
              id = "unclosed_str_$i",
              startOffset = i,
              endOffset = tokenEnd,
              lineNumber = line,
              message = "Unclosed string literal ($quote)",
              quickFix =
                SyntaxQuickFix(
                  label = "Close with $quote",
                  replaceStart = tokenEnd,
                  replaceEnd = tokenEnd,
                  replacement = quote.toString(),
                ),
            )
          )
        }
        i = j
        continue
      }

      // Brackets
      if (ch == '(' || ch == '[' || ch == '{') {
        bracketStack.addLast(ch to i)
        i++
        continue
      }
      if (ch == ')' || ch == ']' || ch == '}') {
        val expectedOpen =
          when (ch) {
            ')' -> '('
            ']' -> '['
            else -> '{'
          }
        val top = bracketStack.lastOrNull()
        if (top != null && top.first == expectedOpen) {
          bracketStack.removeLast()
        } else {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "extra_close_$i",
              startOffset = i,
              endOffset = i + 1,
              lineNumber = line,
              message = "Unexpected '$ch'",
              quickFix =
                SyntaxQuickFix(
                  label = "Remove '$ch'",
                  replaceStart = i,
                  replaceEnd = i + 1,
                  replacement = "",
                ),
            )
          )
        }
        i++
        continue
      }

      // Word / keyword typo check
      if (ch.isLetter() || ch == '_') {
        var j = i + 1
        while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
        val word = text.substring(i, j)
        val suggestion = typoMap[word]
        if (suggestion != null) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "typo_${i}_$word",
              startOffset = i,
              endOffset = j,
              lineNumber = line,
              message = "Unknown '$word' — did you mean '$suggestion'?",
              quickFix =
                SyntaxQuickFix(
                  label = "Change to '$suggestion'",
                  replaceStart = i,
                  replaceEnd = j,
                  replacement = suggestion,
                ),
            )
          )
        }
        i = j
        continue
      }

      i++
    }

    // Remaining unclosed openers
    for ((openChar, pos) in bracketStack) {
      val closer =
        when (openChar) {
          '(' -> ')'
          '[' -> ']'
          else -> '}'
        }
      val line = SyntaxHighlighter.findLineForOffset(lineStarts, pos) + 1
      issues.add(
        SyntaxIssue(
          id = "unclosed_open_$pos",
          startOffset = pos,
          endOffset = pos + 1,
          lineNumber = line,
          message = "Unclosed '$openChar' (missing '$closer')",
          quickFix =
            SyntaxQuickFix(
              label = "Insert '$closer'",
              replaceStart = n,
              replaceEnd = n,
              replacement = if (openChar == '{') "\n$closer" else closer.toString(),
            ),
        )
      )
    }

    // Java missing semicolon check on complete statement lines
    if (requireSemicolons) {
      val lines = text.split('\n')
      var offset = 0
      lines.forEachIndexed { lineIdx, rawLine ->
        val trimmed = rawLine.trimEnd()
        val clean = trimmed.trimStart()
        val lineEndOffset = offset + trimmed.length
        if (clean.isNotEmpty() &&
          !clean.startsWith("//") &&
          !clean.startsWith("/*") &&
          !clean.startsWith("*") &&
          !clean.startsWith("@")
        ) {
          val last = clean.last()
          val startsControl =
            Regex("^(if|else|for|while|switch|try|catch|finally|class|interface|enum|public|private|protected|record)\\b")
              .containsMatchIn(clean)
          val looksLikeMethodOrBlockHeader = startsControl && !clean.startsWith("package ") && !clean.startsWith("import ")
          val endsValidly = last in setOf(';', '{', '}', ':', ',', '(', '[', '\\', '>', '=', '+', '-', '*', '/', '&', '|', '?', '.')
          val nextLine = lines.drop(lineIdx + 1).firstOrNull { it.isNotBlank() }?.trimStart().orEmpty()
          val nextContinues =
            nextLine.startsWith(".") ||
              nextLine.startsWith("{") ||
              nextLine.startsWith("&&") ||
              nextLine.startsWith("||") ||
              nextLine.startsWith("?") ||
              nextLine.startsWith(":")
          if (!endsValidly &&
            !looksLikeMethodOrBlockHeader &&
            !nextContinues &&
            (last.isLetterOrDigit() || last == ')' || last == '"' || last == '\'' || last == ']')
          ) {
            val tokenStart = (lineEndOffset - 1).coerceAtLeast(offset)
            issues.add(
              SyntaxIssue(
                id = "java_semi_$lineIdx",
                startOffset = tokenStart,
                endOffset = lineEndOffset,
                lineNumber = lineIdx + 1,
                message = "Missing ';' at end of statement",
                quickFix =
                  SyntaxQuickFix(
                    label = "Add ';'",
                    replaceStart = lineEndOffset,
                    replaceEnd = lineEndOffset,
                    replacement = ";",
                  ),
              )
            )
          }
        }
        offset += rawLine.length + 1
      }
    }

    return issues
  }

  private fun analyzePython(text: String, lineStarts: IntArray): List<SyntaxIssue> {
    val issues = mutableListOf<SyntaxIssue>()
    val n = text.length
    val bracketStack = ArrayDeque<Pair<Char, Int>>()
    var i = 0

    while (i < n) {
      val ch = text[i]
      if (ch == '#') {
        val end = text.indexOf('\n', i).let { if (it == -1) n else it }
        i = end + 1
        continue
      }
      if (ch == '"' || ch == '\'') {
        val quote = ch
        if (i + 2 < n && text[i + 1] == quote && text[i + 2] == quote) {
          val triple = "$quote$quote$quote"
          val close = text.indexOf(triple, i + 3)
          if (close == -1) {
            val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
            issues.add(
              SyntaxIssue(
                id = "py_triple_$i",
                startOffset = i,
                endOffset = minOf(n, i + 3),
                lineNumber = line,
                message = "Unclosed docstring $triple",
                quickFix =
                  SyntaxQuickFix("Close with $triple", n, n, triple),
              )
            )
            break
          }
          i = close + 3
          continue
        }
        var j = i + 1
        var closed = false
        while (j < n) {
          val c = text[j]
          if (c == '\\' && j + 1 < n) {
            j += 2
            continue
          }
          if (c == quote) {
            closed = true
            j++
            break
          }
          if (c == '\n') break
          j++
        }
        if (!closed) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "py_str_$i",
              startOffset = i,
              endOffset = j.coerceAtLeast(i + 1),
              lineNumber = line,
              message = "Unclosed string literal ($quote)",
              quickFix = SyntaxQuickFix("Close with $quote", j, j, quote.toString()),
            )
          )
        }
        i = j
        continue
      }

      if (ch == '(' || ch == '[' || ch == '{') {
        bracketStack.addLast(ch to i)
        i++
        continue
      }
      if (ch == ')' || ch == ']' || ch == '}') {
        val expected = when (ch) { ')' -> '('; ']' -> '['; else -> '{' }
        val top = bracketStack.lastOrNull()
        if (top != null && top.first == expected) {
          bracketStack.removeLast()
        } else {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "py_extra_$i",
              startOffset = i,
              endOffset = i + 1,
              lineNumber = line,
              message = "Unexpected '$ch'",
              quickFix = SyntaxQuickFix("Remove '$ch'", i, i + 1, ""),
            )
          )
        }
        i++
        continue
      }

      if (ch.isLetter() || ch == '_') {
        var j = i + 1
        while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
        val word = text.substring(i, j)
        val suggestion = PYTHON_TYPOS[word]
        if (suggestion != null) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "py_typo_$i",
              startOffset = i,
              endOffset = j,
              lineNumber = line,
              message = "Did you mean '$suggestion' instead of '$word'?",
              quickFix = SyntaxQuickFix("Change to '$suggestion'", i, j, suggestion),
            )
          )
        }
        i = j
        continue
      }
      i++
    }

    for ((openChar, pos) in bracketStack) {
      val closer = when (openChar) { '(' -> ')'; '[' -> ']'; else -> '}' }
      val line = SyntaxHighlighter.findLineForOffset(lineStarts, pos) + 1
      issues.add(
        SyntaxIssue(
          id = "py_open_$pos",
          startOffset = pos,
          endOffset = pos + 1,
          lineNumber = line,
          message = "Unclosed '$openChar' (missing '$closer')",
          quickFix = SyntaxQuickFix("Insert '$closer'", n, n, closer.toString()),
        )
      )
    }

    // Missing colon on Python block headers + mixed tabs/spaces check
    val headerRegex = Regex("^(def|class|if|elif|else|for|while|try|except|finally|with)\\b.*")
    val lines = text.split('\n')
    var offset = 0
    var parenBalance = 0
    lines.forEachIndexed { idx, line ->
      val codePart = line.substringBefore('#').trimEnd()
      val clean = codePart.trimStart()
      val opensBefore = parenBalance
      for (c in codePart) {
        if (c == '(' || c == '[' || c == '{') parenBalance++
        else if (c == ')' || c == ']' || c == '}') parenBalance = (parenBalance - 1).coerceAtLeast(0)
      }
      if (opensBefore == 0 &&
        parenBalance == 0 &&
        clean.isNotEmpty() &&
        headerRegex.matches(clean) &&
        !clean.endsWith(":") &&
        !clean.endsWith("\\") &&
        !clean.endsWith(",") &&
        !clean.endsWith("(")
      ) {
        val codeEnd = offset + codePart.length
        val highlightStart = (codeEnd - 1).coerceAtLeast(offset)
        issues.add(
          SyntaxIssue(
            id = "py_colon_$idx",
            startOffset = highlightStart,
            endOffset = codeEnd,
            lineNumber = idx + 1,
            message = "Expected ':' at end of Python block header",
            quickFix = SyntaxQuickFix("Add ':'", codeEnd, codeEnd, ":"),
          )
        )
      }
      val indent = line.takeWhile { it == ' ' || it == '\t' }
      if (indent.contains('\t') && indent.contains(' ')) {
        issues.add(
          SyntaxIssue(
            id = "py_indent_$idx",
            startOffset = offset,
            endOffset = offset + indent.length,
            lineNumber = idx + 1,
            message = "Mixed tabs and spaces in indentation",
            quickFix =
              SyntaxQuickFix(
                label = "Convert tabs to 4 spaces",
                replaceStart = offset,
                replaceEnd = offset + indent.length,
                replacement = indent.replace("\t", "    "),
              ),
          )
        )
      }
      offset += line.length + 1
    }

    return issues
  }

  private fun analyzeJson(text: String, lineStarts: IntArray): List<SyntaxIssue> {
    val issues = mutableListOf<SyntaxIssue>()
    val n = text.length
    val stack = ArrayDeque<Pair<Char, Int>>()
    var expectKeyOrClose = false
    var i = 0

    while (i < n) {
      val ch = text[i]

      if (ch.isWhitespace()) {
        i++
        continue
      }

      // Double-quoted JSON string
      if (ch == '"') {
        var j = i + 1
        var closed = false
        while (j < n) {
          if (text[j] == '\\' && j + 1 < n) {
            j += 2
            continue
          }
          if (text[j] == '"') {
            closed = true
            j++
            break
          }
          if (text[j] == '\n') break
          j++
        }
        if (!closed) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "json_str_$i",
              startOffset = i,
              endOffset = j.coerceAtLeast(i + 1),
              lineNumber = line,
              message = "Unterminated JSON string",
              quickFix = SyntaxQuickFix("Close with '\"'", j, j, "\""),
            )
          )
        }
        expectKeyOrClose = false
        i = j
        continue
      }

      // Single-quoted string (invalid in JSON)
      if (ch == '\'') {
        var j = i + 1
        var closed = false
        while (j < n) {
          if (text[j] == '\\' && j + 1 < n) {
            j += 2
            continue
          }
          if (text[j] == '\'') {
            closed = true
            j++
            break
          }
          if (text[j] == '\n') break
          j++
        }
        val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
        if (closed) {
          val inner = text.substring(i + 1, j - 1).replace("\"", "\\\"")
          issues.add(
            SyntaxIssue(
              id = "json_sq_$i",
              startOffset = i,
              endOffset = j,
              lineNumber = line,
              message = "JSON requires double quotes \"...\"",
              quickFix = SyntaxQuickFix("Convert to double quotes", i, j, "\"$inner\""),
            )
          )
        } else {
          val inner = text.substring(i + 1, j).replace("\"", "\\\"")
          issues.add(
            SyntaxIssue(
              id = "json_sq_$i",
              startOffset = i,
              endOffset = j.coerceAtLeast(i + 1),
              lineNumber = line,
              message = "JSON requires double quotes \"...\"",
              quickFix = SyntaxQuickFix("Convert to double quotes", i, j, "\"$inner\""),
            )
          )
        }
        expectKeyOrClose = false
        i = j
        continue
      }

      // Trailing comma check outside strings
      if (ch == ',') {
        var k = i + 1
        while (k < n && text[k].isWhitespace()) k++
        if (k < n && (text[k] == '}' || text[k] == ']')) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "json_trailing_$i",
              startOffset = i,
              endOffset = i + 1,
              lineNumber = line,
              message = "Trailing comma is not allowed in JSON",
              quickFix = SyntaxQuickFix("Remove trailing comma", i, i + 1, ""),
            )
          )
        }
        expectKeyOrClose = stack.lastOrNull()?.first == '{'
        i++
        continue
      }

      if (ch == '{' || ch == '[') {
        stack.addLast(ch to i)
        expectKeyOrClose = ch == '{'
        i++
        continue
      }

      if (ch == '}' || ch == ']') {
        val expected = if (ch == '}') '{' else '['
        if (stack.lastOrNull()?.first == expected) {
          stack.removeLast()
        } else {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "json_extra_$i",
              startOffset = i,
              endOffset = i + 1,
              lineNumber = line,
              message = "Unexpected '$ch' in JSON",
              quickFix = SyntaxQuickFix("Remove '$ch'", i, i + 1, ""),
            )
          )
        }
        expectKeyOrClose = false
        i++
        continue
      }

      // Unquoted object key check outside strings
      if (expectKeyOrClose && (ch.isLetter() || ch == '_')) {
        var j = i + 1
        while (j < n && (text[j].isLetterOrDigit() || text[j] == '_' || text[j] == '-')) j++
        var k = j
        while (k < n && text[k].isWhitespace()) k++
        if (k < n && text[k] == ':') {
          val key = text.substring(i, j)
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "json_unquoted_$i",
              startOffset = i,
              endOffset = j,
              lineNumber = line,
              message = "Unquoted JSON key '$key'",
              quickFix = SyntaxQuickFix("Quote \"$key\"", i, j, "\"$key\""),
            )
          )
        }
        expectKeyOrClose = false
        i = j
        continue
      }

      expectKeyOrClose = false
      i++
    }

    for ((openChar, pos) in stack) {
      val closer = if (openChar == '{') '}' else ']'
      val line = SyntaxHighlighter.findLineForOffset(lineStarts, pos) + 1
      issues.add(
        SyntaxIssue(
          id = "json_open_$pos",
          startOffset = pos,
          endOffset = pos + 1,
          lineNumber = line,
          message = "Unclosed '$openChar' (missing '$closer')",
          quickFix = SyntaxQuickFix("Insert '$closer'", n, n, closer.toString()),
        )
      )
    }

    // 5. Pure-Kotlin recursive descent JSON grammar check (no Android org.json dependency)
    if (issues.isEmpty()) {
      validateJsonGrammar(text, lineStarts)?.let { issues.add(it) }
    }

    return issues
  }

  private fun validateJsonGrammar(text: String, lineStarts: IntArray): SyntaxIssue? {
    val n = text.length
    var idx = 0

    fun skipWs() {
      while (idx < n && text[idx].isWhitespace()) idx++
    }

    fun issueAt(pos: Int, end: Int, msg: String, fix: SyntaxQuickFix? = null): SyntaxIssue {
      val safePos = pos.coerceIn(0, (n - 1).coerceAtLeast(0))
      val safeEnd = end.coerceIn(safePos + 1, n.coerceAtLeast(safePos + 1)).coerceAtMost(n)
      val line = SyntaxHighlighter.findLineForOffset(lineStarts, safePos) + 1
      return SyntaxIssue(
        id = "json_parse_$safePos",
        startOffset = safePos,
        endOffset = safeEnd,
        lineNumber = line,
        message = msg,
        quickFix = fix,
      )
    }

    fun parseString(): SyntaxIssue? {
      val start = idx
      idx++ // skip '"'
      while (idx < n) {
        val c = text[idx]
        if (c == '\\') {
          idx += 2
          continue
        }
        if (c == '"') {
          idx++
          return null
        }
        if (c < ' ') {
          return issueAt(idx, idx + 1, "Unescaped control character in JSON string")
        }
        idx++
      }
      return issueAt(start, n, "Unterminated JSON string", SyntaxQuickFix("Close with '\"'", n, n, "\""))
    }

    fun parseNumber(): SyntaxIssue? {
      val start = idx
      if (text[idx] == '-') idx++
      if (idx >= n || !text[idx].isDigit()) {
        return issueAt(start, (idx + 1).coerceAtMost(n), "Invalid JSON number")
      }
      if (text[idx] == '0') {
        idx++
      } else {
        while (idx < n && text[idx].isDigit()) idx++
      }
      if (idx < n && text[idx] == '.') {
        idx++
        if (idx >= n || !text[idx].isDigit()) {
          return issueAt(start, idx, "Expected digit after decimal point")
        }
        while (idx < n && text[idx].isDigit()) idx++
      }
      if (idx < n && (text[idx] == 'e' || text[idx] == 'E')) {
        idx++
        if (idx < n && (text[idx] == '+' || text[idx] == '-')) idx++
        if (idx >= n || !text[idx].isDigit()) {
          return issueAt(start, idx, "Invalid exponent in JSON number")
        }
        while (idx < n && text[idx].isDigit()) idx++
      }
      return null
    }

    fun parseValue(): SyntaxIssue? {
      skipWs()
      if (idx >= n) {
        return issueAt(n - 1, n, "Unexpected end of JSON")
      }
      when (text[idx]) {
        '"' -> return parseString()
        '-', in '0'..'9' -> return parseNumber()
        '{' -> {
          idx++
          skipWs()
          if (idx < n && text[idx] == '}') {
            idx++
            return null
          }
          while (true) {
            skipWs()
            if (idx >= n || text[idx] != '"') {
              return issueAt(idx, idx + 1, "Expected quoted JSON property name")
            }
            parseString()?.let { return it }
            skipWs()
            if (idx >= n || text[idx] != ':') {
              return issueAt(
                idx,
                idx + 1,
                "Expected ':' after JSON key",
                SyntaxQuickFix("Insert ':'", idx.coerceAtMost(n), idx.coerceAtMost(n), ": "),
              )
            }
            idx++
            parseValue()?.let { return it }
            skipWs()
            if (idx >= n) return issueAt(n - 1, n, "Expected '}' or ','")
            if (text[idx] == '}') {
              idx++
              return null
            }
            if (text[idx] == ',') {
              idx++
              continue
            }
            return issueAt(
              idx,
              idx + 1,
              "Expected ',' or '}' after JSON property",
              SyntaxQuickFix("Insert ','", idx, idx, ","),
            )
          }
        }
        '[' -> {
          idx++
          skipWs()
          if (idx < n && text[idx] == ']') {
            idx++
            return null
          }
          while (true) {
            parseValue()?.let { return it }
            skipWs()
            if (idx >= n) return issueAt(n - 1, n, "Expected ']' or ','")
            if (text[idx] == ']') {
              idx++
              return null
            }
            if (text[idx] == ',') {
              idx++
              continue
            }
            return issueAt(
              idx,
              idx + 1,
              "Expected ',' or ']' in JSON array",
              SyntaxQuickFix("Insert ','", idx, idx, ","),
            )
          }
        }
        else -> {
          var end = idx + 1
          while (end < n && !text[end].isWhitespace() && text[end] !in charArrayOf(',', '}', ']')) end++
          val len = end - idx
          return when {
            len == 4 && text.startsWith("true", idx) -> { idx = end; null }
            len == 5 && text.startsWith("false", idx) -> { idx = end; null }
            len == 4 && text.startsWith("null", idx) -> { idx = end; null }
            else -> issueAt(idx, end, "Invalid JSON token '${text.substring(idx, end)}'")
          }
        }
      }
    }

    skipWs()
    if (idx < n && text[idx] != '{' && text[idx] != '[') {
      val trimmed = text.trim()
      return SyntaxIssue(
        id = "json_root",
        startOffset = idx,
        endOffset = minOf(n, idx + 6),
        lineNumber = SyntaxHighlighter.findLineForOffset(lineStarts, idx) + 1,
        message = "JSON must start with '{' or '['",
        quickFix = SyntaxQuickFix("Wrap in { ... }", 0, n, "{\n  \"value\": $trimmed\n}"),
      )
    }

    parseValue()?.let { return it }
    skipWs()
    if (idx < n) {
      return issueAt(idx, n, "Unexpected trailing content in JSON")
    }
    return null
  }

  private fun analyzeMarkup(
    text: String,
    lineStarts: IntArray,
    isHtml: Boolean,
  ): List<SyntaxIssue> {
    val issues = mutableListOf<SyntaxIssue>()
    val n = text.length
    val tagStack = ArrayDeque<Triple<String, Int, Int>>() // name, start, end
    var i = 0

    while (i < n) {
      if (text.startsWith("<!--", i)) {
        val close = text.indexOf("-->", i + 4)
        if (close == -1) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "markup_comment_$i",
              startOffset = i,
              endOffset = minOf(n, i + 4),
              lineNumber = line,
              message = "Unclosed comment '<!--'",
              quickFix = SyntaxQuickFix("Close with '-->'", n, n, " -->"),
            )
          )
          break
        }
        i = close + 3
        continue
      }

      if (text[i] == '<') {
        if (i + 1 < n && (text[i + 1] == '!' || text[i + 1] == '?')) {
          val close = text.indexOf('>', i + 1)
          i = if (close == -1) n else close + 1
          continue
        }
        // Find '>' respecting quotes
        var j = i + 1
        var inQuote: Char? = null
        var foundClose = false
        while (j < n) {
          val c = text[j]
          if (inQuote != null) {
            if (c == inQuote) inQuote = null
          } else {
            if (c == '"' || c == '\'') inQuote = c
            else if (c == '>') {
              foundClose = true
              break
            } else if (c == '<') {
              break
            }
          }
          j++
        }

        if (!foundClose) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          val snippetEnd = text.indexOf('\n', i).let { if (it == -1) j else minOf(it, j) }
          issues.add(
            SyntaxIssue(
              id = "markup_gt_$i",
              startOffset = i,
              endOffset = snippetEnd.coerceAtLeast(i + 1),
              lineNumber = line,
              message = if (inQuote != null) "Unclosed attribute quote & tag" else "Missing '>' to close tag",
              quickFix =
                SyntaxQuickFix(
                  label = if (inQuote != null) "Close with $inQuote>" else "Add '>'",
                  replaceStart = snippetEnd,
                  replaceEnd = snippetEnd,
                  replacement = if (inQuote != null) "$inQuote>" else ">",
                ),
            )
          )
          i = snippetEnd.coerceAtLeast(i + 1)
          continue
        }

        val tagEnd = j + 1
        val inside = text.substring(i + 1, j).trim()
        val isClosing = inside.startsWith("/")
        val isSelfClosing = inside.endsWith("/")
        val rawName =
          inside
            .removePrefix("/")
            .removeSuffix("/")
            .trim()
            .takeWhile { !it.isWhitespace() && it != '/' }
        val lowerName = rawName.lowercase()

        if (rawName.isNotEmpty()) {
          if (isClosing) {
            val top = tagStack.lastOrNull()
            if (top != null && top.first.equals(rawName, ignoreCase = isHtml)) {
              tagStack.removeLast()
            } else if (top != null) {
              val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
              issues.add(
                SyntaxIssue(
                  id = "markup_mismatch_$i",
                  startOffset = i,
                  endOffset = tagEnd,
                  lineNumber = line,
                  message = "Mismatched closing tag '</$rawName>' (expected '</${top.first}>')",
                  quickFix =
                    SyntaxQuickFix(
                      label = "Change to '</${top.first}>'",
                      replaceStart = i,
                      replaceEnd = tagEnd,
                      replacement = "</${top.first}>",
                    ),
                )
              )
              tagStack.removeLast()
            } else {
              val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
              issues.add(
                SyntaxIssue(
                  id = "markup_extra_close_$i",
                  startOffset = i,
                  endOffset = tagEnd,
                  lineNumber = line,
                  message = "Unexpected closing tag '</$rawName>'",
                  quickFix = SyntaxQuickFix("Remove '</$rawName>'", i, tagEnd, ""),
                )
              )
            }
          } else if (!isSelfClosing && !(isHtml && lowerName in HTML_VOID_TAGS)) {
            tagStack.addLast(Triple(rawName, i, tagEnd))
          }
        }

        // Skip raw content inside <script> or <style>
        if (isHtml && !isClosing && (lowerName == "script" || lowerName == "style")) {
          val endTagIdx = text.indexOf("</$lowerName", tagEnd, ignoreCase = true)
          if (endTagIdx != -1) {
            i = endTagIdx
            continue
          }
        }

        i = tagEnd
        continue
      }
      i++
    }

    for ((tagName, start, end) in tagStack) {
      val line = SyntaxHighlighter.findLineForOffset(lineStarts, start) + 1
      issues.add(
        SyntaxIssue(
          id = "markup_unclosed_$start",
          startOffset = start,
          endOffset = end,
          lineNumber = line,
          message = "Unclosed tag '<$tagName>'",
          quickFix = SyntaxQuickFix("Add '</$tagName>'", n, n, "\n</$tagName>"),
        )
      )
    }

    return issues
  }

  private fun analyzeCss(text: String, lineStarts: IntArray): List<SyntaxIssue> {
    val issues = mutableListOf<SyntaxIssue>()
    val n = text.length
    val braceStack = ArrayDeque<Int>()
    var i = 0

    while (i < n) {
      val ch = text[i]
      if (ch == '/' && i + 1 < n && text[i + 1] == '*') {
        val close = text.indexOf("*/", i + 2)
        if (close == -1) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "css_comment_$i",
              startOffset = i,
              endOffset = i + 2,
              lineNumber = line,
              message = "Unclosed CSS comment '/*'",
              quickFix = SyntaxQuickFix("Close with '*/'", n, n, " */"),
            )
          )
          break
        }
        i = close + 2
        continue
      }
      if (ch == '"' || ch == '\'') {
        val q = ch
        var j = i + 1
        var closed = false
        while (j < n && text[j] != '\n') {
          if (text[j] == q) {
            closed = true
            j++
            break
          }
          j++
        }
        if (!closed) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "css_str_$i",
              startOffset = i,
              endOffset = j,
              lineNumber = line,
              message = "Unclosed CSS string",
              quickFix = SyntaxQuickFix("Close with $q", j, j, q.toString()),
            )
          )
        }
        i = j
        continue
      }
      if (ch == '{') {
        braceStack.addLast(i)
      } else if (ch == '}') {
        if (braceStack.isNotEmpty()) {
          braceStack.removeLast()
        } else {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "css_extra_brace_$i",
              startOffset = i,
              endOffset = i + 1,
              lineNumber = line,
              message = "Unexpected '}'",
              quickFix = SyntaxQuickFix("Remove '}'", i, i + 1, ""),
            )
          )
        }
      }
      i++
    }

    for (pos in braceStack) {
      val line = SyntaxHighlighter.findLineForOffset(lineStarts, pos) + 1
      issues.add(
        SyntaxIssue(
          id = "css_open_brace_$pos",
          startOffset = pos,
          endOffset = pos + 1,
          lineNumber = line,
          message = "Unclosed '{' rule block",
          quickFix = SyntaxQuickFix("Insert '}'", n, n, "\n}"),
        )
      )
    }

    // Missing semicolon on property declaration lines inside blocks
    val propLineRegex = Regex("^\\s*[a-zA-Z-]+\\s*:\\s*[^;{}\n]+$")
    val lines = text.split('\n')
    var offset = 0
    var depth = 0
    lines.forEachIndexed { idx, rawLine ->
      val clean = rawLine.trim()
      if (depth > 0 && propLineRegex.matches(rawLine) && !clean.endsWith("{") && !clean.endsWith(",") && !clean.startsWith("/*")) {
        val endOff = offset + rawLine.trimEnd().length
        val startOff = (endOff - 1).coerceAtLeast(offset)
        issues.add(
          SyntaxIssue(
            id = "css_semi_$idx",
            startOffset = startOff,
            endOffset = endOff,
            lineNumber = idx + 1,
            message = "Missing ';' after CSS property",
            quickFix = SyntaxQuickFix("Add ';'", endOff, endOff, ";"),
          )
        )
      }
      depth += rawLine.count { it == '{' } - rawLine.count { it == '}' }
      offset += rawLine.length + 1
    }

    return issues
  }

  private fun analyzeSql(text: String, lineStarts: IntArray): List<SyntaxIssue> {
    val issues = mutableListOf<SyntaxIssue>()
    val n = text.length
    val parenStack = ArrayDeque<Int>()
    var i = 0

    while (i < n) {
      val ch = text[i]
      if (ch == '-' && i + 1 < n && text[i + 1] == '-') {
        val end = text.indexOf('\n', i).let { if (it == -1) n else it }
        i = end + 1
        continue
      }
      if (ch == '/' && i + 1 < n && text[i + 1] == '*') {
        val close = text.indexOf("*/", i + 2)
        if (close == -1) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "sql_comment_$i",
              startOffset = i,
              endOffset = i + 2,
              lineNumber = line,
              message = "Unclosed SQL comment '/*'",
              quickFix = SyntaxQuickFix("Close with '*/'", n, n, " */"),
            )
          )
          break
        }
        i = close + 2
        continue
      }
      if (ch == '\'') {
        var j = i + 1
        var closed = false
        while (j < n) {
          if (text[j] == '\'') {
            if (j + 1 < n && text[j + 1] == '\'') {
              j += 2
              continue
            }
            closed = true
            j++
            break
          }
          j++
        }
        if (!closed) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "sql_str_$i",
              startOffset = i,
              endOffset = n,
              lineNumber = line,
              message = "Unclosed SQL string literal",
              quickFix = SyntaxQuickFix("Close with '''", n, n, "'"),
            )
          )
          break
        }
        i = j
        continue
      }
      if (ch == '(') {
        parenStack.addLast(i)
      } else if (ch == ')') {
        if (parenStack.isNotEmpty()) {
          parenStack.removeLast()
        } else {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "sql_extra_paren_$i",
              startOffset = i,
              endOffset = i + 1,
              lineNumber = line,
              message = "Unexpected ')'",
              quickFix = SyntaxQuickFix("Remove ')'", i, i + 1, ""),
            )
          )
        }
      }
      if (ch.isLetter()) {
        var j = i + 1
        while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
        val word = text.substring(i, j)
        val suggestion = SQL_TYPOS[word.uppercase()]
        if (suggestion != null) {
          val line = SyntaxHighlighter.findLineForOffset(lineStarts, i) + 1
          issues.add(
            SyntaxIssue(
              id = "sql_typo_$i",
              startOffset = i,
              endOffset = j,
              lineNumber = line,
              message = "SQL keyword typo '$word' — did you mean '$suggestion'?",
              quickFix = SyntaxQuickFix("Change to '$suggestion'", i, j, suggestion),
            )
          )
        }
        i = j
        continue
      }
      i++
    }

    for (pos in parenStack) {
      val line = SyntaxHighlighter.findLineForOffset(lineStarts, pos) + 1
      issues.add(
        SyntaxIssue(
          id = "sql_open_paren_$pos",
          startOffset = pos,
          endOffset = pos + 1,
          lineNumber = line,
          message = "Unclosed '(' (missing ')')",
          quickFix = SyntaxQuickFix("Insert ')'", n, n, ")"),
        )
      )
    }

    return issues
  }

  private fun analyzeMarkdown(text: String, lineStarts: IntArray): List<SyntaxIssue> {
    val issues = mutableListOf<SyntaxIssue>()
    val lines = text.split('\n')
    var offset = 0
    var openFenceOffset: Int? = null
    var openFenceLine = 1

    lines.forEachIndexed { idx, line ->
      val trimmed = line.trimStart()
      if (trimmed.startsWith("```")) {
        if (openFenceOffset == null) {
          openFenceOffset = offset
          openFenceLine = idx + 1
        } else {
          openFenceOffset = null
        }
      } else if (openFenceOffset == null) {
        // Broken markdown link [text](url missing ')'
        Regex("\\[[^\\]]+]\\([^)\\s\\n]+$").find(line)?.let { m ->
          val start = offset + m.range.first
          val end = offset + m.range.last + 1
          issues.add(
            SyntaxIssue(
              id = "md_link_$start",
              startOffset = start,
              endOffset = end,
              lineNumber = idx + 1,
              message = "Unclosed Markdown link ')'",
              quickFix = SyntaxQuickFix("Add ')'", end, end, ")"),
            )
          )
        }
      }
      offset += line.length + 1
    }

    val fenceStart = openFenceOffset
    if (fenceStart != null) {
      issues.add(
        SyntaxIssue(
          id = "md_fence_$fenceStart",
          startOffset = fenceStart,
          endOffset = minOf(text.length, fenceStart + 3),
          lineNumber = openFenceLine,
          message = "Unclosed fenced code block '```'",
          quickFix = SyntaxQuickFix("Close with '```'", text.length, text.length, "\n```"),
        )
      )
    }

    return issues
  }
}
