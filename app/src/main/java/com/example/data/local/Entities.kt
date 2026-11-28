package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "open_tabs")
data class OpenTabEntity(
  @PrimaryKey val id: String,
  val title: String,
  val content: String,
  val savedContent: String,
  val filePath: String?,
  val safUri: String?,
  val cursorStart: Int,
  val cursorEnd: Int,
  val languageId: String,
  val encodingId: String,
  val lineEndingId: String,
  val isReadOnly: Boolean,
  val tabOrder: Int,
)

@Entity(tableName = "file_history")
data class FileHistoryEntity(
  @PrimaryKey val path: String,
  val name: String,
  val safUri: String?,
  val isStarred: Boolean,
  val lastOpenedAt: Long,
)

@Entity(tableName = "snippets")
data class SnippetEntity(
  @PrimaryKey val id: String,
  val title: String,
  val languageId: String,
  val body: String,
  val isBuiltIn: Boolean,
)

@Entity(tableName = "custom_themes")
data class CustomThemeEntity(
  @PrimaryKey val id: String,
  val name: String,
  val isDark: Boolean,
  val backgroundArgb: Long,
  val surfaceArgb: Long,
  val gutterTextArgb: Long,
  val activeLineArgb: Long,
  val textPrimaryArgb: Long,
  val accentArgb: Long,
  val keywordArgb: Long,
  val stringArgb: Long,
  val commentArgb: Long,
  val numberArgb: Long,
  val typeArgb: Long,
  val functionArgb: Long,
)
