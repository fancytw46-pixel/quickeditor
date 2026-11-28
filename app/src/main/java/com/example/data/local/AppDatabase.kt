package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    OpenTabEntity::class,
    FileHistoryEntity::class,
    SnippetEntity::class,
    CustomThemeEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun openTabDao(): OpenTabDao
  abstract fun fileHistoryDao(): FileHistoryDao
  abstract fun snippetDao(): SnippetDao
  abstract fun customThemeDao(): CustomThemeDao

  companion object {
    @Volatile private var instance: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "quick_editor_db",
              )
              .build()
              .also { instance = it }
        }
    }
  }
}
