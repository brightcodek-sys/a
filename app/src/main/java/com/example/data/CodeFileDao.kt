package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CodeFileDao {
  @Query("SELECT * FROM code_files ORDER BY updatedAt DESC")
  fun observeAllFiles(): Flow<List<CodeFileEntity>>

  @Query("SELECT * FROM code_files")
  suspend fun getAllFilesOnce(): List<CodeFileEntity>

  @Query("SELECT COUNT(*) FROM code_files")
  suspend fun countFiles(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFile(file: CodeFileEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(files: List<CodeFileEntity>)

  @Query("DELETE FROM code_files WHERE id = :id")
  suspend fun deleteFileById(id: Long)

  @Query("DELETE FROM code_files")
  suspend fun deleteAll()

  @Query("SELECT * FROM workspace_folders ORDER BY path ASC")
  fun observeAllFolders(): Flow<List<WorkspaceFolderEntity>>

  @Query("SELECT * FROM workspace_folders")
  suspend fun getAllFoldersOnce(): List<WorkspaceFolderEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFolder(folder: WorkspaceFolderEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertFolders(folders: List<WorkspaceFolderEntity>)

  @Query("DELETE FROM workspace_folders WHERE path = :path OR path LIKE :prefix")
  suspend fun deleteFolderTree(path: String, prefix: String)

  @Query("DELETE FROM code_files WHERE folderPath = :path OR folderPath LIKE :prefix")
  suspend fun deleteFilesInFolderTree(path: String, prefix: String)

  @Query("DELETE FROM workspace_folders")
  suspend fun deleteAllFolders()
}
