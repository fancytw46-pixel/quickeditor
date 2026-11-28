package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface OpenTabDao {
  @Query("SELECT * FROM open_tabs ORDER BY tabOrder ASC")
  suspend fun getAllTabsOnce(): List<OpenTabEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(tabs: List<OpenTabEntity>)

  @Query("DELETE FROM open_tabs")
  suspend fun clearAll()

  @Transaction
  suspend fun replaceAll(tabs: List<OpenTabEntity>) {
    clearAll()
    if (tabs.isNotEmpty()) {
      upsertAll(tabs)
    }
  }
}

@Dao
interface FileHistoryDao {
  @Query("SELECT * FROM file_history ORDER BY lastOpenedAt DESC")
  fun observeAll(): Flow<List<FileHistoryEntity>>

  @Query("SELECT * FROM file_history WHERE path = :path LIMIT 1")
  suspend fun getByPath(path: String): FileHistoryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entry: FileHistoryEntity)

  @Query("UPDATE file_history SET isStarred = :starred WHERE path = :path")
  suspend fun setStarred(path: String, starred: Boolean)

  @Query("UPDATE file_history SET path = :newPath, name = :newName WHERE path = :oldPath")
  suspend fun renamePath(oldPath: String, newPath: String, newName: String)

  @Query("DELETE FROM file_history WHERE path = :path")
  suspend fun deleteByPath(path: String)

  @Query("DELETE FROM file_history WHERE isStarred = 0")
  suspend fun clearNonStarredHistory()
}

@Dao
interface SnippetDao {
  @Query("SELECT * FROM snippets ORDER BY isBuiltIn ASC, title ASC")
  fun observeAll(): Flow<List<SnippetEntity>>

  @Query("SELECT COUNT(*) FROM snippets")
  suspend fun count(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(snippet: SnippetEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(snippets: List<SnippetEntity>)

  @Query("DELETE FROM snippets WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface CustomThemeDao {
  @Query("SELECT * FROM custom_themes ORDER BY name ASC")
  fun observeAll(): Flow<List<CustomThemeEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(theme: CustomThemeEntity)

  @Query("DELETE FROM custom_themes WHERE id = :id")
  suspend fun deleteById(id: String)
}
