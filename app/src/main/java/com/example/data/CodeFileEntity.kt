package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "code_files")
data class CodeFileEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val languageName: String,
  val content: String,
  val updatedAt: Long = System.currentTimeMillis(),
  val folderPath: String = "",
) {
  val fullPath: String
    get() = if (folderPath.isBlank()) name else "$folderPath/$name"
}

@Entity(tableName = "workspace_folders")
data class WorkspaceFolderEntity(
  @PrimaryKey val path: String,
  val createdAt: Long = System.currentTimeMillis(),
)
