package com.example

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.domain.engine.CodeTransformEngine
import com.example.domain.engine.EditorVisualTransformation
import com.example.domain.engine.MarkdownAndPdfEngine
import com.example.domain.engine.SyntaxHighlighter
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
}
