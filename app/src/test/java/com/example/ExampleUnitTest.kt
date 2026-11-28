package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.domain.engine.CodeTransformEngine
import com.example.domain.engine.EditorVisualTransformation
import com.example.domain.engine.MarkdownAndPdfEngine
import com.example.domain.engine.SyntaxDiagnosticsEngine
import com.example.domain.engine.SyntaxHighlighter
import com.example.domain.engine.SyntaxIssue
import com.example.domain.engine.TextCaseMode
import com.example.domain.model.BuiltInThemes
import com.example.domain.model.CodeLanguage
import com.example.domain.model.SearchOptions
import com.example.domain.model.TextEncoding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun `verify package name and test version metadata`() {
    assertEquals("com.hangzai.quickeditor", BuildConfig.APPLICATION_ID)
    assertEquals("test", BuildConfig.VERSION_NAME)
    assertEquals(1, BuildConfig.VERSION_CODE)
  }

  @Test
  fun `language detection maps extensions accurately`() {
    assertEquals(CodeLanguage.KOTLIN, CodeLanguage.detectFromFilename("Main.kt"))
    assertEquals(CodeLanguage.PYTHON, CodeLanguage.detectFromFilename("script.py"))
    assertEquals(CodeLanguage.JSON, CodeLanguage.detectFromFilename("data.json"))
    assertEquals(CodeLanguage.SQL, CodeLanguage.detectFromFilename("query.sql"))
    assertEquals(CodeLanguage.MARKDOWN, CodeLanguage.detectFromFilename("README.md"))
  }

  @Test
  fun `fold visual transformation offset mapping is strictly monotonic and bounded`() {
    val code = "fun demo() {\n    val x = 1\n    val y = 2\n}\nprintln(1)"
    val blocks = CodeTransformEngine.computeFoldBlocks(code, CodeLanguage.KOTLIN)
    assertTrue(blocks.isNotEmpty())
    val vt =
      EditorVisualTransformation(
        language = CodeLanguage.KOTLIN,
        palette = BuiltInThemes.VS_CODE_DARK,
        showInvisibles = false,
        bracketPair = null,
        searchMatches = emptyList(),
        activeMatchIndex = 0,
        foldBlocks = blocks,
        foldedStartLines = setOf(0),
      )
    val transformed = vt.filter(AnnotatedString(code))
    val tLen = transformed.text.length
    var prevOrigToTrans = 0
    for (i in 0..code.length) {
      val mapped = transformed.offsetMapping.originalToTransformed(i)
      assertTrue(mapped in 0..tLen)
      assertTrue(mapped >= prevOrigToTrans)
      prevOrigToTrans = mapped
    }
    var prevTransToOrig = 0
    for (j in 0..tLen) {
      val mapped = transformed.offsetMapping.transformedToOriginal(j)
      assertTrue(mapped in 0..code.length)
      assertTrue(mapped >= prevTransToOrig)
      prevTransToOrig = mapped
    }
  }

  @Test
  fun `regex find and replace works with capture groups`() {
    val input = "user_1 = alpha\nuser_2 = beta"
    val opts =
      SearchOptions(
        isVisible = true,
        query = "user_(\\d+)",
        replacement = "id:$1",
        useRegex = true,
      )
    val matches = CodeTransformEngine.findMatches(input, opts).getOrThrow()
    assertEquals(2, matches.size)
    val (replaced, count) = CodeTransformEngine.replaceAllMatches(input, opts).getOrThrow()
    assertEquals(2, count)
    assertEquals("id:1 = alpha\nid:2 = beta", replaced)
  }

  @Test
  fun `line operations sort dedup trim and case transforms work`() {
    val sample = TextFieldValue("  banana  \napple\nbanana\ncherry", TextRange(0, 30))
    val trimmed = CodeTransformEngine.trimWhitespace(sample)
    val deduped = CodeTransformEngine.removeDuplicateLines(trimmed.copy(selection = TextRange(0, trimmed.text.length)))
    val sorted = CodeTransformEngine.sortLines(deduped.copy(selection = TextRange(0, deduped.text.length)))
    assertEquals("apple\nbanana\ncherry", sorted.text)

    val upper = CodeTransformEngine.transformCase(TextFieldValue("hello world", TextRange(0, 5)), TextCaseMode.UPPER)
    assertEquals("HELLO world", upper.text)
  }

  @Test
  fun `bracket matching and stats calculation work`() {
    val code = "if (a + (b * c)) { return true }"
    val pair = SyntaxHighlighter.findMatchingBracketPair(code, 4)
    assertNotNull(pair)
    assertEquals(3 to 15, pair)

    val stats = CodeTransformEngine.computeStats("one two\n\nthree four five", TextEncoding.UTF_8)
    assertEquals(3, stats.lines)
    assertEquals(1, stats.blankLines)
    assertEquals(2, stats.codeLines)
    assertEquals(5, stats.words)
    assertEquals(2, stats.paragraphs)

    val html = MarkdownAndPdfEngine.markdownToBodyHtml("# Title\n\n- [x] Done")
    assertTrue(html.contains("<h1>Title</h1>"))
    assertTrue(html.contains("checked"))
  }

  private fun applyFix(text: String, issue: SyntaxIssue): String {
    val fix = issue.quickFix ?: return text
    return text.replaceRange(fix.replaceStart, fix.replaceEnd, fix.replacement)
  }

  @Test
  fun `syntax error highlighting marks only broken span in red`() {
    val code = "fucn main() { println(1) }"
    val issues = SyntaxDiagnosticsEngine.analyze(code, CodeLanguage.KOTLIN)
    assertEquals(1, issues.size)
    assertEquals(0, issues[0].startOffset)
    assertEquals(4, issues[0].endOffset)

    val highlighted =
      SyntaxHighlighter.highlight(
        text = code,
        language = CodeLanguage.KOTLIN,
        palette = BuiltInThemes.VS_CODE_DARK,
        showInvisibles = false,
        bracketPair = null,
        searchMatches = emptyList(),
        activeMatchIndex = 0,
        syntaxIssues = issues,
      )
    val errorBgSpans = highlighted.spanStyles.filter { it.item.background == Color(0x36EF4444) }
    assertEquals(1, errorBgSpans.size)
    assertEquals(0, errorBgSpans[0].start)
    assertEquals(4, errorBgSpans[0].end)
  }

  @Test
  fun `diagnostics and quick fixes work across every coding language`() {
    // Kotlin
    val ktBroken = "fucn greet() {\n  pritnln(\"hi\")\n}"
    val ktIssues = SyntaxDiagnosticsEngine.analyze(ktBroken, CodeLanguage.KOTLIN)
    assertEquals(2, ktIssues.size)
    assertEquals("fun", ktIssues[0].quickFix?.replacement)
    assertEquals("println", ktIssues[1].quickFix?.replacement)
    // Valid Kotlin with fn parameter should have 0 errors
    assertTrue(SyntaxDiagnosticsEngine.analyze("fun run(fn: () -> Unit) { fn() }", CodeLanguage.KOTLIN).isEmpty())

    // Java
    val javaBroken = "int x = 5\nint y = 6;"
    val javaIssues = SyntaxDiagnosticsEngine.analyze(javaBroken, CodeLanguage.JAVA)
    assertEquals(1, javaIssues.size)
    assertEquals("int x = 5;\nint y = 6;", applyFix(javaBroken, javaIssues[0]))
    val javaValid = "class A {\n  void run() {\n    list.stream()\n      .toList();\n  }\n}"
    assertTrue(SyntaxDiagnosticsEngine.analyze(javaValid, CodeLanguage.JAVA).isEmpty())

    // JavaScript
    val jsBroken = "cosnt a = 1;"
    val jsIssues = SyntaxDiagnosticsEngine.analyze(jsBroken, CodeLanguage.JAVASCRIPT)
    assertEquals(1, jsIssues.size)
    assertEquals("const a = 1;", applyFix(jsBroken, jsIssues[0]))

    // Python
    val pyBroken = "def add(a, b)\n    retrun a + b"
    val pyIssues = SyntaxDiagnosticsEngine.analyze(pyBroken, CodeLanguage.PYTHON)
    assertTrue(pyIssues.any { it.quickFix?.replacement == ":" })
    assertTrue(pyIssues.any { it.quickFix?.replacement == "return" })
    val pyTypo = SyntaxDiagnosticsEngine.analyze("dfe greet():\n    pass", CodeLanguage.PYTHON)
    assertTrue(pyTypo.any { it.quickFix?.replacement == "def" })
    val pyValidMultiline = "def add(\n  a,\n  b\n):\n    return a + b"
    assertTrue(SyntaxDiagnosticsEngine.analyze(pyValidMultiline, CodeLanguage.PYTHON).isEmpty())

    // JSON
    val jsonBroken = "{ name: 'QuickEditor', }"
    val jsonIssues = SyntaxDiagnosticsEngine.analyze(jsonBroken, CodeLanguage.JSON)
    assertTrue(jsonIssues.size >= 3)
    val jsonValidWithQuotesInside = "{\"msg\": \"it's 'ok', }\", \"arr\": [1, 2]}"
    assertTrue(SyntaxDiagnosticsEngine.analyze(jsonValidWithQuotesInside, CodeLanguage.JSON).isEmpty())

    // HTML & XML
    val htmlBroken = "<div><br><span>hello</p></span></div>"
    val htmlIssues = SyntaxDiagnosticsEngine.analyze(htmlBroken, CodeLanguage.HTML)
    assertTrue(htmlIssues.any { it.quickFix?.replacement == "</span>" })
    val xmlBroken = "<root><item></root>"
    val xmlIssues = SyntaxDiagnosticsEngine.analyze(xmlBroken, CodeLanguage.XML)
    assertTrue(xmlIssues.any { it.quickFix?.replacement == "</item>" })

    // CSS
    val cssBroken = ".btn {\n  color: red\n}"
    val cssIssues = SyntaxDiagnosticsEngine.analyze(cssBroken, CodeLanguage.CSS)
    assertEquals(1, cssIssues.size)
    assertEquals(".btn {\n  color: red;\n}", applyFix(cssBroken, cssIssues[0]))

    // SQL
    val sqlBroken = "SLECT * FRMO users;"
    val sqlIssues = SyntaxDiagnosticsEngine.analyze(sqlBroken, CodeLanguage.SQL)
    assertEquals(2, sqlIssues.size)
    assertEquals("SELECT", sqlIssues[0].quickFix?.replacement)
    assertEquals("FROM", sqlIssues[1].quickFix?.replacement)

    // Markdown
    val mdBroken = "See [docs](https://example.com"
    val mdIssues = SyntaxDiagnosticsEngine.analyze(mdBroken, CodeLanguage.MARKDOWN)
    assertEquals(1, mdIssues.size)
    assertEquals("See [docs](https://example.com)", applyFix(mdBroken, mdIssues[0]))
  }
}
