package com.example.domain.model

import androidx.compose.ui.graphics.Color
import java.nio.charset.Charset
import java.util.UUID

enum class AppLanguage(val code: String, val displayName: String) {
  ENGLISH("en", "English"),
  TURKISH("tr", "Türkçe"),
}

enum class CodeLanguage(
  val id: String,
  val displayName: String,
  val defaultExtension: String,
  val extensions: Set<String>,
  val lineCommentPrefix: String?,
  val blockCommentStart: String?,
  val blockCommentEnd: String?,
) {
  PLAIN_TEXT("text", "Plain Text", "txt", setOf("txt", "log", "cfg", "ini", "env"), null, null, null),
  KOTLIN("kotlin", "Kotlin", "kt", setOf("kt", "kts"), "//", "/*", "*/"),
  JAVA("java", "Java", "java", setOf("java"), "//", "/*", "*/"),
  PYTHON("python", "Python", "py", setOf("py", "pyw"), "#", null, null),
  HTML("html", "HTML", "html", setOf("html", "htm", "xhtml"), null, "<!--", "-->"),
  CSS("css", "CSS", "css", setOf("css", "scss", "less"), null, "/*", "*/"),
  JAVASCRIPT("javascript", "JavaScript", "js", setOf("js", "mjs", "cjs", "jsx", "ts", "tsx"), "//", "/*", "*/"),
  JSON("json", "JSON", "json", setOf("json", "jsonc"), null, null, null),
  XML("xml", "XML", "xml", setOf("xml", "svg", "gradle", "xsd", "plist"), null, "<!--", "-->"),
  SQL("sql", "SQL", "sql", setOf("sql"), "--", "/*", "*/"),
  MARKDOWN("markdown", "Markdown", "md", setOf("md", "markdown"), null, "<!--", "-->");

  companion object {
    fun fromId(id: String): CodeLanguage = entries.firstOrNull { it.id == id } ?: PLAIN_TEXT

    fun detectFromFilename(filename: String): CodeLanguage {
      val ext = filename.substringAfterLast('.', "").lowercase()
      if (ext.isEmpty()) return PLAIN_TEXT
      return entries.firstOrNull { ext in it.extensions } ?: PLAIN_TEXT
    }
  }
}

enum class EditorFont(val id: String, val displayName: String) {
  JETBRAINS_MONO("jetbrains_mono", "JetBrains Mono"),
  FIRA_CODE("fira_code", "Fira Code"),
  ROBOTO_MONO("roboto_mono", "Roboto Mono");

  companion object {
    fun fromId(id: String): EditorFont = entries.firstOrNull { it.id == id } ?: JETBRAINS_MONO
  }
}

enum class IndentMode(val id: String, val label: String, val unit: String, val width: Int) {
  SPACES_2("spaces_2", "2 Spaces", "  ", 2),
  SPACES_4("spaces_4", "4 Spaces", "    ", 4),
  TAB("tab", "Tab (\\t)", "\t", 4);

  companion object {
    fun fromId(id: String): IndentMode = entries.firstOrNull { it.id == id } ?: SPACES_4
  }
}

enum class TextEncoding(val id: String, val displayName: String, val charsetName: String) {
  UTF_8("utf8", "UTF-8", "UTF-8"),
  UTF_16("utf16", "UTF-16", "UTF-16"),
  ISO_8859_9("iso8859_9", "ISO-8859-9", "ISO-8859-9");

  val charset: Charset
    get() = Charset.forName(charsetName)

  companion object {
    fun fromId(id: String): TextEncoding = entries.firstOrNull { it.id == id } ?: UTF_8
  }
}

enum class LineEnding(val id: String, val label: String, val separator: String) {
  LF("lf", "LF (\\n)", "\n"),
  CRLF("crlf", "CRLF (\\r\\n)", "\r\n");

  companion object {
    fun fromId(id: String): LineEnding = entries.firstOrNull { it.id == id } ?: LF

    fun detect(rawText: String): LineEnding {
      return if (rawText.contains("\r\n")) CRLF else LF
    }
  }
}

data class EditorThemePalette(
  val id: String,
  val name: String,
  val isDark: Boolean,
  val isCustom: Boolean = false,
  val background: Color,
  val surface: Color,
  val surfaceVariant: Color,
  val gutterBackground: Color,
  val gutterText: Color,
  val activeLineBackground: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val accent: Color,
  val selectionBackground: Color,
  val bracketMatchBackground: Color,
  val keywordColor: Color,
  val stringColor: Color,
  val commentColor: Color,
  val numberColor: Color,
  val typeColor: Color,
  val functionColor: Color,
  val tagColor: Color,
  val operatorColor: Color,
)

object BuiltInThemes {
  val VS_CODE_DARK =
    EditorThemePalette(
      id = "vscode_dark",
      name = "VS Code Dark",
      isDark = true,
      background = Color(0xFF1E1E1E),
      surface = Color(0xFF252526),
      surfaceVariant = Color(0xFF2D2D30),
      gutterBackground = Color(0xFF1E1E1E),
      gutterText = Color(0xFF858585),
      activeLineBackground = Color(0xFF2A2D2E),
      textPrimary = Color(0xFFD4D4D4),
      textSecondary = Color(0xFF9DA0A6),
      accent = Color(0xFF38BDF8),
      selectionBackground = Color(0xFF264F78),
      bracketMatchBackground = Color(0xFF3A4D63),
      keywordColor = Color(0xFF569CD6),
      stringColor = Color(0xFFCE9178),
      commentColor = Color(0xFF6A9955),
      numberColor = Color(0xFFB5CEA8),
      typeColor = Color(0xFF4EC9B0),
      functionColor = Color(0xFFDCDCAA),
      tagColor = Color(0xFF569CD6),
      operatorColor = Color(0xFFC586C0),
    )

  val MONOKAI =
    EditorThemePalette(
      id = "monokai",
      name = "Monokai",
      isDark = true,
      background = Color(0xFF272822),
      surface = Color(0xFF2E2F29),
      surfaceVariant = Color(0xFF3E3D32),
      gutterBackground = Color(0xFF272822),
      gutterText = Color(0xFF90908A),
      activeLineBackground = Color(0xFF3E3D32),
      textPrimary = Color(0xFFF8F8F2),
      textSecondary = Color(0xFFA6A69B),
      accent = Color(0xFFA6E22E),
      selectionBackground = Color(0xFF49483E),
      bracketMatchBackground = Color(0xFF5A594B),
      keywordColor = Color(0xFFF92672),
      stringColor = Color(0xFFE6DB74),
      commentColor = Color(0xFF75715E),
      numberColor = Color(0xFFAE81FF),
      typeColor = Color(0xFF66D9EF),
      functionColor = Color(0xFFA6E22E),
      tagColor = Color(0xFFF92672),
      operatorColor = Color(0xFFFD971F),
    )

  val DRACULA =
    EditorThemePalette(
      id = "dracula",
      name = "Dracula",
      isDark = true,
      background = Color(0xFF282A36),
      surface = Color(0xFF21222C),
      surfaceVariant = Color(0xFF343746),
      gutterBackground = Color(0xFF282A36),
      gutterText = Color(0xFF6272A4),
      activeLineBackground = Color(0xFF44475A),
      textPrimary = Color(0xFFF8F8F2),
      textSecondary = Color(0xFFB4B9D4),
      accent = Color(0xFFBD93F9),
      selectionBackground = Color(0xFF44475A),
      bracketMatchBackground = Color(0xFF565A70),
      keywordColor = Color(0xFFFF79C6),
      stringColor = Color(0xFFF1FA8C),
      commentColor = Color(0xFF6272A4),
      numberColor = Color(0xFFBD93F9),
      typeColor = Color(0xFF8BE9FD),
      functionColor = Color(0xFF50FA7B),
      tagColor = Color(0xFFFF79C6),
      operatorColor = Color(0xFFFFB86C),
    )

  val SOLARIZED_LIGHT =
    EditorThemePalette(
      id = "solarized_light",
      name = "Solarized Light",
      isDark = false,
      background = Color(0xFFFDF6E3),
      surface = Color(0xFFEEE8D5),
      surfaceVariant = Color(0xFFE4DEC9),
      gutterBackground = Color(0xFFF6EFDC),
      gutterText = Color(0xFF93A1A1),
      activeLineBackground = Color(0xFFEEE8D5),
      textPrimary = Color(0xFF073642),
      textSecondary = Color(0xFF586E75),
      accent = Color(0xFF268BD2),
      selectionBackground = Color(0xFFD3CCB8),
      bracketMatchBackground = Color(0xFFC8DFEC),
      keywordColor = Color(0xFF859900),
      stringColor = Color(0xFF2AA198),
      commentColor = Color(0xFF93A1A1),
      numberColor = Color(0xFFD33682),
      typeColor = Color(0xFFB58900),
      functionColor = Color(0xFF268BD2),
      tagColor = Color(0xFF268BD2),
      operatorColor = Color(0xFFCB4B16),
    )

  val AMOLED_BLACK =
    EditorThemePalette(
      id = "amoled_black",
      name = "AMOLED Black",
      isDark = true,
      background = Color(0xFF000000),
      surface = Color(0xFF0B0E14),
      surfaceVariant = Color(0xFF161B26),
      gutterBackground = Color(0xFF000000),
      gutterText = Color(0xFF5A657D),
      activeLineBackground = Color(0xFF141923),
      textPrimary = Color(0xFFE6EDF3),
      textSecondary = Color(0xFF8B949E),
      accent = Color(0xFF38BDF8),
      selectionBackground = Color(0xFF1E3A5F),
      bracketMatchBackground = Color(0xFF254872),
      keywordColor = Color(0xFFFF7B72),
      stringColor = Color(0xFFA5D6FF),
      commentColor = Color(0xFF7D8590),
      numberColor = Color(0xFF79C0FF),
      typeColor = Color(0xFFFFA657),
      functionColor = Color(0xFFD2A8FF),
      tagColor = Color(0xFF7EE787),
      operatorColor = Color(0xFF38BDF8),
    )

  val all: List<EditorThemePalette> =
    listOf(VS_CODE_DARK, MONOKAI, DRACULA, SOLARIZED_LIGHT, AMOLED_BLACK)
}

data class EditorTab(
  val id: String = UUID.randomUUID().toString(),
  val title: String,
  val content: String,
  val savedContent: String,
  val filePath: String? = null,
  val safUri: String? = null,
  val cursorStart: Int = 0,
  val cursorEnd: Int = 0,
  val language: CodeLanguage = CodeLanguage.PLAIN_TEXT,
  val encoding: TextEncoding = TextEncoding.UTF_8,
  val lineEnding: LineEnding = LineEnding.LF,
  val isReadOnly: Boolean = false,
  val foldedStartLines: Set<Int> = emptySet(),
  val tabOrder: Int = 0,
) {
  val isDirty: Boolean
    get() = content != savedContent
}

data class SearchOptions(
  val isVisible: Boolean = false,
  val query: String = "",
  val replacement: String = "",
  val caseSensitive: Boolean = false,
  val wholeWord: Boolean = false,
  val useRegex: Boolean = false,
  val activeMatchIndex: Int = 0,
)

data class SearchMatch(
  val start: Int,
  val end: Int,
)

data class FoldBlock(
  val startLine: Int,
  val endLine: Int,
  val previewLabel: String,
)

data class ColorOccurrence(
  val hexText: String,
  val color: Color,
  val startOffset: Int,
  val endOffset: Int,
  val lineNumber: Int,
)

data class EditorStats(
  val lines: Int,
  val blankLines: Int,
  val codeLines: Int,
  val words: Int,
  val charsWithSpaces: Int,
  val charsWithoutSpaces: Int,
  val paragraphs: Int,
  val byteCount: Int,
  val readingTimeText: String,
)

data class WorkspaceEntry(
  val name: String,
  val relativePath: String,
  val absolutePath: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
  val lastModified: Long,
  val isStarred: Boolean = false,
)

data class ZipEntryItem(
  val entryName: String,
  val compressedSize: Long,
  val uncompressedSize: Long,
  val isDirectory: Boolean,
  val isTextLike: Boolean,
)

data class EditorSettings(
  val font: EditorFont = EditorFont.JETBRAINS_MONO,
  val fontSizeSp: Float = 14f,
  val indentMode: IndentMode = IndentMode.SPACES_4,
  val wordWrap: Boolean = false,
  val autoClosePairs: Boolean = true,
  val autoIndent: Boolean = true,
  val showInvisibles: Boolean = false,
  val highlightMatchingBrackets: Boolean = true,
  val activeThemeId: String = BuiltInThemes.VS_CODE_DARK.id,
  val quickSymbols: List<String> = DEFAULT_QUICK_SYMBOLS,
  val appLanguage: AppLanguage = AppLanguage.ENGLISH,
  val isFocusMode: Boolean = false,
) {
  companion object {
    val DEFAULT_QUICK_SYMBOLS =
      listOf("{", "}", "(", ")", "[", "]", ";", "=", "\"", "'", "<", ">", "/", "\\")
  }
}
