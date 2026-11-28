package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.AppDatabase
import com.example.data.local.CustomThemeEntity
import com.example.data.local.FileHistoryEntity
import com.example.data.local.OpenTabEntity
import com.example.data.local.SnippetEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.BuiltInThemes
import com.example.domain.model.CodeLanguage
import com.example.domain.model.EditorFont
import com.example.domain.model.EditorSettings
import com.example.domain.model.EditorTab
import com.example.domain.model.EditorThemePalette
import com.example.domain.model.IndentMode
import com.example.domain.model.LineEnding
import com.example.domain.model.TextEncoding
import com.example.domain.model.WorkspaceEntry
import com.example.domain.model.ZipEntryItem
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class EditorRepository(private val context: Context) {

  private val db = AppDatabase.getInstance(context)
  private val openTabDao = db.openTabDao()
  private val fileHistoryDao = db.fileHistoryDao()
  private val snippetDao = db.snippetDao()
  private val customThemeDao = db.customThemeDao()

  private val prefs = context.getSharedPreferences("quick_editor_prefs", Context.MODE_PRIVATE)

  val workspaceDir: File = File(context.filesDir, "workspace").apply { mkdirs() }
  val trashDir: File = File(context.filesDir, "trash").apply { mkdirs() }

  private val _settings = MutableStateFlow(loadSettings())
  val settings: StateFlow<EditorSettings> = _settings.asStateFlow()

  val fileHistory: Flow<List<FileHistoryEntity>> = fileHistoryDao.observeAll()
  val snippets: Flow<List<SnippetEntity>> = snippetDao.observeAll()
  val customThemes: Flow<List<EditorThemePalette>> =
    customThemeDao.observeAll().map { entities -> entities.map { it.toPalette() } }

  private fun loadSettings(): EditorSettings {
    val symbolsJson = prefs.getString("quick_symbols", null)
    val symbols =
      if (symbolsJson != null) {
        try {
          val arr = JSONArray(symbolsJson)
          List(arr.length()) { arr.getString(it) }.ifEmpty { EditorSettings.DEFAULT_QUICK_SYMBOLS }
        } catch (_: Exception) {
          EditorSettings.DEFAULT_QUICK_SYMBOLS
        }
      } else {
        EditorSettings.DEFAULT_QUICK_SYMBOLS
      }

    return EditorSettings(
      font = EditorFont.fromId(prefs.getString("font", EditorFont.JETBRAINS_MONO.id) ?: ""),
      fontSizeSp = prefs.getFloat("font_size_sp", 14f).coerceIn(10f, 32f),
      indentMode = IndentMode.fromId(prefs.getString("indent_mode", IndentMode.SPACES_4.id) ?: ""),
      wordWrap = prefs.getBoolean("word_wrap", false),
      autoClosePairs = prefs.getBoolean("auto_close", true),
      autoIndent = prefs.getBoolean("auto_indent", true),
      showInvisibles = prefs.getBoolean("show_invisibles", false),
      highlightMatchingBrackets = prefs.getBoolean("highlight_brackets", true),
      activeThemeId = prefs.getString("theme_id", BuiltInThemes.VS_CODE_DARK.id)
        ?: BuiltInThemes.VS_CODE_DARK.id,
      quickSymbols = symbols,
      appLanguage =
        if (prefs.getString("app_lang", "en") == "tr") AppLanguage.TURKISH else AppLanguage.ENGLISH,
      isFocusMode = prefs.getBoolean("focus_mode", false),
    )
  }

  fun updateSettings(transform: (EditorSettings) -> EditorSettings) {
    val next = transform(_settings.value)
    _settings.value = next
    val arr = JSONArray()
    next.quickSymbols.forEach { arr.put(it) }
    prefs.edit()
      .putString("font", next.font.id)
      .putFloat("font_size_sp", next.fontSizeSp)
      .putString("indent_mode", next.indentMode.id)
      .putBoolean("word_wrap", next.wordWrap)
      .putBoolean("auto_close", next.autoClosePairs)
      .putBoolean("auto_indent", next.autoIndent)
      .putBoolean("show_invisibles", next.showInvisibles)
      .putBoolean("highlight_brackets", next.highlightMatchingBrackets)
      .putString("theme_id", next.activeThemeId)
      .putString("quick_symbols", arr.toString())
      .putString("app_lang", next.appLanguage.code)
      .putBoolean("focus_mode", next.isFocusMode)
      .apply()
  }

  fun getActiveTabId(): String? = prefs.getString("active_tab_id", null)

  fun setActiveTabId(id: String?) {
    prefs.edit().putString("active_tab_id", id).apply()
  }

  suspend fun seedInitialDataIfNeeded() = withContext(Dispatchers.IO) {
    if (snippetDao.count() == 0) {
      snippetDao.upsertAll(defaultSnippets())
    }
    if (!prefs.getBoolean("workspace_seeded", false)) {
      if ((workspaceDir.listFiles()?.isEmpty() == true)) {
        File(workspaceDir, "Main.kt").writeText(SAMPLE_KOTLIN)
        File(workspaceDir, "index.html").writeText(SAMPLE_HTML)
        File(workspaceDir, "README.md").writeText(SAMPLE_MARKDOWN)
        File(workspaceDir, "config.json").writeText(SAMPLE_JSON)
      }
      prefs.edit().putBoolean("workspace_seeded", true).apply()
    }
  }

  suspend fun loadSavedTabs(): List<EditorTab> = withContext(Dispatchers.IO) {
    openTabDao.getAllTabsOnce().map { entity ->
      EditorTab(
        id = entity.id,
        title = entity.title,
        content = entity.content,
        savedContent = entity.savedContent,
        filePath = entity.filePath,
        safUri = entity.safUri,
        cursorStart = entity.cursorStart,
        cursorEnd = entity.cursorEnd,
        language = CodeLanguage.fromId(entity.languageId),
        encoding = TextEncoding.fromId(entity.encodingId),
        lineEnding = LineEnding.fromId(entity.lineEndingId),
        isReadOnly = entity.isReadOnly,
        tabOrder = entity.tabOrder,
      )
    }
  }

  suspend fun persistOpenTabs(tabs: List<EditorTab>, activeTabId: String?) = withContext(Dispatchers.IO) {
    setActiveTabId(activeTabId)
    val entities =
      tabs.mapIndexed { idx, tab ->
        OpenTabEntity(
          id = tab.id,
          title = tab.title,
          content = tab.content,
          savedContent = tab.savedContent,
          filePath = tab.filePath,
          safUri = tab.safUri,
          cursorStart = tab.cursorStart,
          cursorEnd = tab.cursorEnd,
          languageId = tab.language.id,
          encodingId = tab.encoding.id,
          lineEndingId = tab.lineEnding.id,
          isReadOnly = tab.isReadOnly,
          tabOrder = idx,
        )
      }
    openTabDao.replaceAll(entities)
  }

  suspend fun listWorkspace(relativeFolder: String, starredPaths: Set<String>): List<WorkspaceEntry> =
    withContext(Dispatchers.IO) {
      val dir =
        if (relativeFolder.isBlank()) workspaceDir
        else File(workspaceDir, relativeFolder).canonicalFile
      if (!dir.path.startsWith(workspaceDir.canonicalPath) || !dir.exists() || !dir.isDirectory) {
        return@withContext emptyList()
      }
      val children = dir.listFiles()?.toList().orEmpty()
      children
        .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
        .map { file ->
          val rel = file.relativeTo(workspaceDir).path
          WorkspaceEntry(
            name = file.name,
            relativePath = rel,
            absolutePath = file.absolutePath,
            isDirectory = file.isDirectory,
            sizeBytes = if (file.isDirectory) 0L else file.length(),
            lastModified = file.lastModified(),
            isStarred = file.absolutePath in starredPaths,
          )
        }
    }

  suspend fun listTrash(): List<WorkspaceEntry> = withContext(Dispatchers.IO) {
    trashDir
      .listFiles()
      ?.sortedByDescending { it.lastModified() }
      ?.map { file ->
        WorkspaceEntry(
          name = file.name,
          relativePath = file.name,
          absolutePath = file.absolutePath,
          isDirectory = file.isDirectory,
          sizeBytes = file.length(),
          lastModified = file.lastModified(),
        )
      }
      .orEmpty()
  }

  suspend fun createWorkspaceFile(relativeFolder: String, name: String, content: String = ""): File =
    withContext(Dispatchers.IO) {
      val parent = if (relativeFolder.isBlank()) workspaceDir else File(workspaceDir, relativeFolder)
      parent.mkdirs()
      val target = uniqueFile(parent, name)
      target.writeText(content, Charsets.UTF_8)
      recordRecent(target.absolutePath, target.name, null)
      target
    }

  suspend fun createWorkspaceFolder(relativeFolder: String, name: String): File =
    withContext(Dispatchers.IO) {
      val parent = if (relativeFolder.isBlank()) workspaceDir else File(workspaceDir, relativeFolder)
      val target = uniqueFile(parent, name)
      target.mkdirs()
      target
    }

  suspend fun renameWorkspaceFile(absolutePath: String, newName: String): File? =
    withContext(Dispatchers.IO) {
      val src = File(absolutePath)
      if (!src.exists()) return@withContext null
      val dest = File(src.parentFile, newName)
      if (dest.exists()) return@withContext null
      if (src.renameTo(dest)) {
        fileHistoryDao.renamePath(src.absolutePath, dest.absolutePath, dest.name)
        dest
      } else {
        null
      }
    }

  suspend fun duplicateWorkspaceFile(absolutePath: String): File? = withContext(Dispatchers.IO) {
    val src = File(absolutePath)
    if (!src.exists() || src.isDirectory) return@withContext null
    val base = src.nameWithoutExtension
    val ext = src.extension
    val copyName = if (ext.isNotEmpty()) "${base}_copy.$ext" else "${base}_copy"
    val dest = uniqueFile(src.parentFile ?: workspaceDir, copyName)
    src.copyTo(dest, overwrite = false)
    recordRecent(dest.absolutePath, dest.name, null)
    dest
  }

  suspend fun moveToTrash(absolutePath: String): Boolean = withContext(Dispatchers.IO) {
    val src = File(absolutePath)
    if (!src.exists()) return@withContext false
    val dest = uniqueFile(trashDir, src.name)
    val moved = src.renameTo(dest) || (src.copyRecursively(dest, overwrite = true) && src.deleteRecursively())
    if (moved) {
      fileHistoryDao.deleteByPath(src.absolutePath)
    }
    moved
  }

  suspend fun restoreFromTrash(trashPath: String): File? = withContext(Dispatchers.IO) {
    val src = File(trashPath)
    if (!src.exists()) return@withContext null
    val dest = uniqueFile(workspaceDir, src.name)
    val moved = src.renameTo(dest) || (src.copyRecursively(dest, overwrite = true) && src.deleteRecursively())
    if (moved) dest else null
  }

  suspend fun deletePermanently(path: String): Boolean = withContext(Dispatchers.IO) {
    val file = File(path)
    fileHistoryDao.deleteByPath(path)
    file.deleteRecursively()
  }

  suspend fun emptyTrash(): Unit = withContext(Dispatchers.IO) {
    trashDir.listFiles()?.forEach { it.deleteRecursively() }
  }

  suspend fun readFileWithEncoding(
    absolutePath: String,
    encoding: TextEncoding,
  ): Triple<String, LineEnding, TextEncoding> = withContext(Dispatchers.IO) {
    val bytes = File(absolutePath).readBytes()
    val detectedEncoding = detectEncodingOrFallback(bytes, encoding)
    val raw = String(bytes, detectedEncoding.charset)
    val lineEnding = LineEnding.detect(raw)
    val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
    Triple(normalized, lineEnding, detectedEncoding)
  }

  suspend fun writeFileWithEncoding(
    absolutePath: String,
    content: String,
    encoding: TextEncoding,
    lineEnding: LineEnding,
  ) = withContext(Dispatchers.IO) {
    val encodedText =
      if (lineEnding == LineEnding.CRLF) content.replace("\n", "\r\n") else content
    File(absolutePath).writeBytes(encodedText.toByteArray(encoding.charset))
  }

  suspend fun readSafUri(
    uri: Uri,
    encoding: TextEncoding = TextEncoding.UTF_8,
  ): Triple<String, String, LineEnding> = withContext(Dispatchers.IO) {
    val name = queryDisplayName(uri) ?: "imported.txt"
    val bytes =
      context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: ByteArray(0)
    val raw = String(bytes, encoding.charset)
    val lineEnding = LineEnding.detect(raw)
    val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
    Triple(name, normalized, lineEnding)
  }

  suspend fun writeSafUri(
    uri: Uri,
    content: String,
    encoding: TextEncoding,
    lineEnding: LineEnding,
  ) = withContext(Dispatchers.IO) {
    val encodedText =
      if (lineEnding == LineEnding.CRLF) content.replace("\n", "\r\n") else content
    context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
      out.write(encodedText.toByteArray(encoding.charset))
      out.flush()
    }
  }

  suspend fun writeBytesToSafUri(uri: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
    context.contentResolver.openOutputStream(uri)?.use { out ->
      out.write(bytes)
      out.flush()
    }
  }

  suspend fun listZipEntries(uri: Uri): List<ZipEntryItem> = withContext(Dispatchers.IO) {
    val items = mutableListOf<ZipEntryItem>()
    context.contentResolver.openInputStream(uri)?.use { stream ->
      ZipInputStream(stream).use { zis ->
        var entry: ZipEntry? = zis.nextEntry
        while (entry != null) {
          val ext = entry.name.substringAfterLast('.', "").lowercase()
          val textLike =
            !entry.isDirectory &&
              (ext in TEXT_EXTENSIONS || entry.name.endsWith("README", ignoreCase = true))
          items.add(
            ZipEntryItem(
              entryName = entry.name,
              compressedSize = entry.compressedSize,
              uncompressedSize = entry.size,
              isDirectory = entry.isDirectory,
              isTextLike = textLike,
            )
          )
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
    }
    items
  }

  suspend fun readTextFromZipEntry(
    uri: Uri,
    entryName: String,
    encoding: TextEncoding = TextEncoding.UTF_8,
  ): Pair<String, LineEnding>? = withContext(Dispatchers.IO) {
    context.contentResolver.openInputStream(uri)?.use { stream ->
      ZipInputStream(stream).use { zis ->
        var entry: ZipEntry? = zis.nextEntry
        while (entry != null) {
          if (entry.name == entryName && !entry.isDirectory) {
            val bytes = readEntryBytes(zis)
            val raw = String(bytes, encoding.charset)
            val le = LineEnding.detect(raw)
            return@withContext raw.replace("\r\n", "\n").replace("\r", "\n") to le
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
    }
    null
  }

  suspend fun extractZipToWorkspace(uri: Uri): Int = withContext(Dispatchers.IO) {
    var count = 0
    val destRoot = File(workspaceDir, "extracted_${System.currentTimeMillis() / 1000}")
    destRoot.mkdirs()
    val canonicalRoot = destRoot.canonicalPath
    context.contentResolver.openInputStream(uri)?.use { stream ->
      ZipInputStream(stream).use { zis ->
        var entry: ZipEntry? = zis.nextEntry
        while (entry != null) {
          val outFile = File(destRoot, entry.name)
          // Zip-slip protection
          if (outFile.canonicalPath.startsWith(canonicalRoot)) {
            if (entry.isDirectory) {
              outFile.mkdirs()
            } else {
              outFile.parentFile?.mkdirs()
              outFile.writeBytes(readEntryBytes(zis))
              count++
            }
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
    }
    count
  }

  suspend fun createZipBytesForSingleTab(tab: EditorTab): ByteArray = withContext(Dispatchers.IO) {
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      zos.putNextEntry(ZipEntry(tab.title))
      val payload =
        if (tab.lineEnding == LineEnding.CRLF) tab.content.replace("\n", "\r\n") else tab.content
      zos.write(payload.toByteArray(tab.encoding.charset))
      zos.closeEntry()
    }
    baos.toByteArray()
  }

  suspend fun createZipBytesForWorkspace(): ByteArray = withContext(Dispatchers.IO) {
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      workspaceDir.walkTopDown().forEach { file ->
        if (file.isFile) {
          val relPath = file.relativeTo(workspaceDir).path.replace(File.separatorChar, '/')
          zos.putNextEntry(ZipEntry(relPath))
          zos.write(file.readBytes())
          zos.closeEntry()
        }
      }
    }
    baos.toByteArray()
  }

  suspend fun recordRecent(path: String, name: String, safUri: String?) = withContext(Dispatchers.IO) {
    val existing = fileHistoryDao.getByPath(path)
    fileHistoryDao.upsert(
      FileHistoryEntity(
        path = path,
        name = name,
        safUri = safUri ?: existing?.safUri,
        isStarred = existing?.isStarred ?: false,
        lastOpenedAt = System.currentTimeMillis(),
      )
    )
  }

  suspend fun toggleStar(path: String, name: String, safUri: String?) = withContext(Dispatchers.IO) {
    val existing = fileHistoryDao.getByPath(path)
    if (existing == null) {
      fileHistoryDao.upsert(
        FileHistoryEntity(
          path = path,
          name = name,
          safUri = safUri,
          isStarred = true,
          lastOpenedAt = System.currentTimeMillis(),
        )
      )
    } else {
      fileHistoryDao.setStarred(path, !existing.isStarred)
    }
  }

  suspend fun clearRecentHistory() = withContext(Dispatchers.IO) {
    fileHistoryDao.clearNonStarredHistory()
  }

  suspend fun saveSnippet(snippet: SnippetEntity) = withContext(Dispatchers.IO) {
    snippetDao.upsert(snippet)
  }

  suspend fun deleteSnippet(id: String) = withContext(Dispatchers.IO) {
    snippetDao.deleteById(id)
  }

  suspend fun saveCustomTheme(palette: EditorThemePalette) = withContext(Dispatchers.IO) {
    customThemeDao.upsert(palette.toEntity())
  }

  suspend fun deleteCustomTheme(id: String) = withContext(Dispatchers.IO) {
    customThemeDao.deleteById(id)
  }

  private fun queryDisplayName(uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) return cursor.getString(idx)
      }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
  }

  private fun readEntryBytes(zis: InputStream): ByteArray {
    val buffer = ByteArray(4096)
    val out = ByteArrayOutputStream()
    var read = zis.read(buffer)
    while (read > 0) {
      out.write(buffer, 0, read)
      read = zis.read(buffer)
    }
    return out.toByteArray()
  }

  private fun detectEncodingOrFallback(bytes: ByteArray, fallback: TextEncoding): TextEncoding {
    if (bytes.size >= 2) {
      val b0 = bytes[0].toInt() and 0xFF
      val b1 = bytes[1].toInt() and 0xFF
      if ((b0 == 0xFE && b1 == 0xFF) || (b0 == 0xFF && b1 == 0xFE)) {
        return TextEncoding.UTF_16
      }
    }
    return fallback
  }

  private fun uniqueFile(dir: File, desiredName: String): File {
    var candidate = File(dir, desiredName)
    if (!candidate.exists()) return candidate
    val base = candidate.nameWithoutExtension
    val ext = candidate.extension
    var counter = 1
    while (candidate.exists()) {
      val nextName = if (ext.isNotEmpty()) "${base}_$counter.$ext" else "${base}_$counter"
      candidate = File(dir, nextName)
      counter++
    }
    return candidate
  }

  private fun CustomThemeEntity.toPalette(): EditorThemePalette {
    val bg = Color(backgroundArgb.toInt())
    val surf = Color(surfaceArgb.toInt())
    return EditorThemePalette(
      id = id,
      name = name,
      isDark = isDark,
      isCustom = true,
      background = bg,
      surface = surf,
      surfaceVariant = if (isDark) surf.copy(alpha = 0.85f) else Color(0xFFE2E8F0),
      gutterBackground = bg,
      gutterText = Color(gutterTextArgb.toInt()),
      activeLineBackground = Color(activeLineArgb.toInt()),
      textPrimary = Color(textPrimaryArgb.toInt()),
      textSecondary = Color(gutterTextArgb.toInt()),
      accent = Color(accentArgb.toInt()),
      selectionBackground = Color(accentArgb.toInt()).copy(alpha = 0.30f),
      bracketMatchBackground = Color(accentArgb.toInt()).copy(alpha = 0.25f),
      keywordColor = Color(keywordArgb.toInt()),
      stringColor = Color(stringArgb.toInt()),
      commentColor = Color(commentArgb.toInt()),
      numberColor = Color(numberArgb.toInt()),
      typeColor = Color(typeArgb.toInt()),
      functionColor = Color(functionArgb.toInt()),
      tagColor = Color(keywordArgb.toInt()),
      operatorColor = Color(accentArgb.toInt()),
    )
  }

  private fun EditorThemePalette.toEntity(): CustomThemeEntity {
    return CustomThemeEntity(
      id = id.ifBlank { "custom_${UUID.randomUUID()}" },
      name = name,
      isDark = isDark,
      backgroundArgb = background.toArgb().toLong() and 0xFFFFFFFFL,
      surfaceArgb = surface.toArgb().toLong() and 0xFFFFFFFFL,
      gutterTextArgb = gutterText.toArgb().toLong() and 0xFFFFFFFFL,
      activeLineArgb = activeLineBackground.toArgb().toLong() and 0xFFFFFFFFL,
      textPrimaryArgb = textPrimary.toArgb().toLong() and 0xFFFFFFFFL,
      accentArgb = accent.toArgb().toLong() and 0xFFFFFFFFL,
      keywordArgb = keywordColor.toArgb().toLong() and 0xFFFFFFFFL,
      stringArgb = stringColor.toArgb().toLong() and 0xFFFFFFFFL,
      commentArgb = commentColor.toArgb().toLong() and 0xFFFFFFFFL,
      numberArgb = numberColor.toArgb().toLong() and 0xFFFFFFFFL,
      typeArgb = typeColor.toArgb().toLong() and 0xFFFFFFFFL,
      functionArgb = functionColor.toArgb().toLong() and 0xFFFFFFFFL,
    )
  }

  private fun defaultSnippets(): List<SnippetEntity> = listOf(
    SnippetEntity(
      id = "builtin_kt_main",
      title = "Kotlin main()",
      languageId = CodeLanguage.KOTLIN.id,
      body = "fun main() {\n    \$CURSOR\n}",
      isBuiltIn = true,
    ),
    SnippetEntity(
      id = "builtin_kt_dataclass",
      title = "Kotlin data class",
      languageId = CodeLanguage.KOTLIN.id,
      body = "data class \$CURSOR(\n    val id: String,\n    val name: String,\n)",
      isBuiltIn = true,
    ),
    SnippetEntity(
      id = "builtin_html5",
      title = "HTML5 Boilerplate",
      languageId = CodeLanguage.HTML.id,
      body =
        "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\" />\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />\n  <title>Document</title>\n</head>\n<body>\n  \$CURSOR\n</body>\n</html>",
      isBuiltIn = true,
    ),
    SnippetEntity(
      id = "builtin_py_main",
      title = "Python if __name__",
      languageId = CodeLanguage.PYTHON.id,
      body = "def main():\n    \$CURSOR\n\nif __name__ == \"__main__\":\n    main()",
      isBuiltIn = true,
    ),
    SnippetEntity(
      id = "builtin_js_fetch",
      title = "JS Async Fetch",
      languageId = CodeLanguage.JAVASCRIPT.id,
      body =
        "async function loadData(url) {\n  const res = await fetch(url);\n  const data = await res.json();\n  \$CURSOR\n  return data;\n}",
      isBuiltIn = true,
    ),
    SnippetEntity(
      id = "builtin_sql_select",
      title = "SQL SELECT Query",
      languageId = CodeLanguage.SQL.id,
      body = "SELECT id, name, created_at\nFROM \$CURSOR\nWHERE active = 1\nORDER BY created_at DESC;",
      isBuiltIn = true,
    ),
  )

  companion object {
    private val TEXT_EXTENSIONS =
      setOf(
        "txt", "kt", "kts", "java", "py", "html", "htm", "css", "scss", "js", "ts", "jsx", "tsx",
        "json", "xml", "svg", "sql", "md", "markdown", "yml", "yaml", "toml", "properties",
        "gradle", "sh", "csv", "log", "ini", "env",
      )

    private val SAMPLE_KOTLIN =
      """
      package com.hangzai.quickeditor.sample

      // QuickEditor Sample Kotlin File
      data class TaskItem(
          val id: Int,
          val title: String,
          val accentHex: String = "#38BDF8"
      )

      fun main() {
          val tasks = listOf(
              TaskItem(1, "Try Syntax Highlighting"),
              TaskItem(2, "Fold or Expand Blocks"),
              TaskItem(3, "Test Find & Replace with Regex")
          )
          for (task in tasks) {
              println("Task #${'$'}{task.id}: ${'$'}{task.title}")
          }
      }
      """.trimIndent()

    private val SAMPLE_HTML =
      """
      <!DOCTYPE html>
      <html lang="en">
      <head>
        <meta charset="UTF-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1.0" />
        <title>QuickEditor Preview</title>
        <style>
          body { font-family: system-ui, sans-serif; background: #0F172A; color: #E2E8F0; padding: 24px; }
          .card { background: #1E293B; border: 1px solid #38BDF8; border-radius: 12px; padding: 20px; }
          button { background: #38BDF8; color: #0F172A; border: none; padding: 10px 16px; border-radius: 8px; font-weight: bold; }
        </style>
      </head>
      <body>
        <div class="card">
          <h1>Live HTML &amp; JS Preview</h1>
          <p id="status">Tap the button below to test JavaScript execution.</p>
          <button onclick="runDemo()">Run Demo</button>
        </div>
        <script>
          function runDemo() {
            const msg = "Hello from QuickEditor WebView!";
            document.getElementById("status").textContent = msg;
            console.log(msg);
          }
        </script>
      </body>
      </html>
      """.trimIndent()

    private val SAMPLE_MARKDOWN =
      """
      # Welcome to QuickEditor

      A modular **Android code & text editor** built with Kotlin.

      ## Quick Highlights
      - [x] Multi-tab editing & drag-to-reorder
      - [x] Syntax highlighting for **9+ languages**
      - [x] Live HTML / CSS / JS & Markdown preview
      - [x] Export Markdown directly to **HTML** or **PDF**

      > Tip: Open the **Explorer** drawer to manage files, ZIP archives, Recent, Starred, and Trash.

      ```kotlin
      val version = "test" // Build 1
      ```
      """.trimIndent()

    private val SAMPLE_JSON =
      """
      {
        "app": "QuickEditor",
        "package": "com.hangzai.quickeditor",
        "version": "test",
        "themeColor": "#38BDF8",
        "features": ["tabs", "folding", "regex", "themes", "zip"]
      }
      """.trimIndent()
  }
}
