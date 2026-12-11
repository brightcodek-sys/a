package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [CodeFileEntity::class, WorkspaceFolderEntity::class],
  version = 4,
  exportSchema = false,
)
abstract class WorkspaceDatabase : RoomDatabase() {
  abstract fun codeFileDao(): CodeFileDao

  companion object {
    @Volatile
    private var INSTANCE: WorkspaceDatabase? = null

    fun getInstance(context: Context): WorkspaceDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          WorkspaceDatabase::class.java,
          "lintcraft_workspace.db"
        )
          .fallbackToDestructiveMigration(true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
